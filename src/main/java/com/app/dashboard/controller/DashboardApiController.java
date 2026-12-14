package com.app.dashboard.controller;

import com.app.cliente.service.ClienteService;
import com.app.compra.dto.CompraDto;
import com.app.compra.service.CompraService;
import com.app.dashboard.dto.DashboardDto;
import com.app.dashboard.dto.ProductoReposicionDto;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.service.ProductoService;
import com.app.proveedor.ProveedorService;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.model.VentaPago;
import com.app.venta.repository.VentaPagoRepository;
import com.app.venta.service.VentaService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller("/api/dashboard")
public class DashboardApiController {

    private static final Logger LOG = LoggerFactory.getLogger(DashboardApiController.class);
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter MES_ANIO = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final int DIAS_VENTANA_REPOSICION = 30;
    private static final int DIAS_COBERTURA_ALERTA = 7;

    private final VentaService ventaService;
    private final CompraService compraService;
    private final ProductoService productoService;
    private final ClienteService clienteService;
    private final ProveedorService proveedorService;
    private final VentaPagoRepository ventaPagoRepository;
    private final FormaPagoService formaPagoService;

    public DashboardApiController(VentaService ventaService,
                                  CompraService compraService,
                                  ProductoService productoService,
                                  ClienteService clienteService,
                                  ProveedorService proveedorService,
                                  VentaPagoRepository ventaPagoRepository,
                                  FormaPagoService formaPagoService) {
        this.ventaService = ventaService;
        this.compraService = compraService;
        this.productoService = productoService;
        this.clienteService = clienteService;
        this.proveedorService = proveedorService;
        this.ventaPagoRepository = ventaPagoRepository;
        this.formaPagoService = formaPagoService;
    }

    @Get
    public DashboardDto getDashboardData() {
        DashboardDto dto = new DashboardDto();

        LocalDateTime ahora = LocalDateTime.now();
        LocalDate hoy = ahora.toLocalDate();
        YearMonth mesActual = YearMonth.from(ahora);
        YearMonth mesAnterior = mesActual.minusMonths(1);

        List<VentaDto> ventas = ventaService.findAllConDetalles();
        List<CompraDto> compras = compraService.findAll();
        List<ProductoDto> productos = productoService.findAll();

        Map<Long, ProductoDto> productoPorId = productos.stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.toMap(ProductoDto::getId, p -> p, (a, b) -> a));

        Map<Long, Integer> cantidades30DiasPorProducto = new HashMap<>();
        LocalDate inicioVentana30 = hoy.minusDays(DIAS_VENTANA_REPOSICION - 1);
        for (VentaDto venta : ventas) {
            if (!"COMPLETADA".equalsIgnoreCase(venta.getEstado()) || venta.getFecha() == null) {
                continue;
            }
            LocalDate fechaVenta = venta.getFecha().toLocalDate();
            if (fechaVenta.isBefore(inicioVentana30) || fechaVenta.isAfter(hoy)) {
                continue;
            }
            for (VentaDetalleDto detalle : venta.getDetalles()) {
                int cantidad = detalle.getCantidad() != null ? detalle.getCantidad() : 0;
                if (detalle.getProductoId() != null && cantidad > 0) {
                    cantidades30DiasPorProducto.merge(detalle.getProductoId(), cantidad, Integer::sum);
                }
            }
        }

        BigDecimal totalVentasMes = BigDecimal.ZERO;
        BigDecimal totalVentasMesAnterior = BigDecimal.ZERO;
        BigDecimal totalVentasHoy = BigDecimal.ZERO;
        BigDecimal gananciaMes = BigDecimal.ZERO;
        int facturasTodas = 0;
        int facturasMes = 0;
        Set<Long> ventasMesIds = new HashSet<>();

        Map<LocalDate, BigDecimal> ventasPorDia = new HashMap<>();
        Map<String, BigDecimal> ventasPorCategoria = new HashMap<>();
        Map<String, Integer> cantidadesPorProducto = new HashMap<>();
        Map<String, BigDecimal> montosPorProducto = new HashMap<>();
        Map<String, BigDecimal> ventasPorCondicion = new LinkedHashMap<>();
        Map<DayOfWeek, BigDecimal> ventasPorDiaSemana = new HashMap<>();
        Map<Integer, BigDecimal> ventasPorHora = new HashMap<>();
        ventasPorCondicion.put("Contado", BigDecimal.ZERO);
        ventasPorCondicion.put("Crédito", BigDecimal.ZERO);

        for (VentaDto venta : ventas) {
            if (!"COMPLETADA".equalsIgnoreCase(venta.getEstado())) {
                continue;
            }

            BigDecimal monto = venta.getMontoTotal() != null ? venta.getMontoTotal() : BigDecimal.ZERO;
            facturasTodas++;
            LocalDate fecha = venta.getFecha() != null ? venta.getFecha().toLocalDate() : null;

            if (fecha != null) {
                ventasPorDia.merge(fecha, monto, BigDecimal::add);
                if (fecha.equals(hoy)) {
                    totalVentasHoy = totalVentasHoy.add(monto);
                }
                if (YearMonth.from(fecha).equals(mesAnterior)) {
                    totalVentasMesAnterior = totalVentasMesAnterior.add(monto);
                }
            }

            if (fecha == null || !YearMonth.from(fecha).equals(mesActual)) {
                continue;
            }

            facturasMes++;
            if (venta.getId() != null) {
                ventasMesIds.add(venta.getId());
            }
            totalVentasMes = totalVentasMes.add(monto);
            ventasPorDiaSemana.merge(venta.getFecha().getDayOfWeek(), monto, BigDecimal::add);
            ventasPorHora.merge(venta.getFecha().getHour(), monto, BigDecimal::add);

            String condicion = venta.getCondicion() != null ? venta.getCondicion() : "Contado";
            ventasPorCondicion.merge(condicion, monto, BigDecimal::add);

            for (VentaDetalleDto detalle : venta.getDetalles()) {
                ProductoDto producto = detalle.getProductoId() != null
                        ? productoPorId.get(detalle.getProductoId()) : null;

                String categoria = producto != null && producto.getCategoria() != null
                        ? producto.getCategoria() : "Sin categoría";
                BigDecimal subtotal = detalle.getSubtotal() != null ? detalle.getSubtotal() : BigDecimal.ZERO;
                ventasPorCategoria.merge(categoria, subtotal, BigDecimal::add);

                String nombre = detalle.getProductoNombre() != null ? detalle.getProductoNombre() : "Producto";
                int cantidad = detalle.getCantidad() != null ? detalle.getCantidad() : 0;
                cantidadesPorProducto.merge(nombre, cantidad, Integer::sum);
                montosPorProducto.merge(nombre, subtotal, BigDecimal::add);

                if (producto != null && cantidad > 0) {
                    BigDecimal costo = producto.getCostoActual() != null ? producto.getCostoActual() : BigDecimal.ZERO;
                    BigDecimal precio = detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : BigDecimal.ZERO;
                    gananciaMes = gananciaMes.add(
                            precio.subtract(costo).multiply(BigDecimal.valueOf(cantidad)));
                }
            }
        }

        // Medios de pago del mes (las ventas viejas sin pago quedan como "Sin detalle").
        Map<Long, BigDecimal> pagosPorFormaId = new HashMap<>();
        BigDecimal pagosMesTotal = BigDecimal.ZERO;
        for (VentaPago pago : ventaPagoRepository.findAll()) {
            if (pago.getVentaId() != null
                    && ventasMesIds.contains(pago.getVentaId())
                    && pago.getMonto() != null) {
                pagosPorFormaId.merge(pago.getFormaPagoId(), pago.getMonto(), BigDecimal::add);
                pagosMesTotal = pagosMesTotal.add(pago.getMonto());
            }
        }
        List<String> mediosPagoLabels = new ArrayList<>();
        List<BigDecimal> mediosPagoMontos = new ArrayList<>();
        for (FormaPagoDto forma : formaPagoService.findAll()) {
            BigDecimal monto = pagosPorFormaId.get(forma.getId());
            if (monto != null && monto.signum() > 0) {
                mediosPagoLabels.add(forma.getNombre());
                mediosPagoMontos.add(monto);
            }
        }
        BigDecimal sinDetallePago = totalVentasMes.subtract(pagosMesTotal);
        if (sinDetallePago.signum() > 0) {
            mediosPagoLabels.add("Sin detalle");
            mediosPagoMontos.add(sinDetallePago);
        }

        // Día y franja horaria de mayor venta en el mes.
        String mejorDiaSemana = null;
        Map.Entry<DayOfWeek, BigDecimal> mejorDia = ventasPorDiaSemana.entrySet().stream()
                .filter(e -> e.getValue().signum() > 0)
                .max(Map.Entry.comparingByValue())
                .orElse(null);
        if (mejorDia != null) {
            mejorDiaSemana = nombreDia(mejorDia.getKey());
        }

        String mejorFranjaHoraria = null;
        BigDecimal mejorMontoFranja = BigDecimal.ZERO;
        int mejorInicio = -1;
        if (ventasPorHora.values().stream().anyMatch(v -> v.signum() > 0)) {
            for (int hora = 0; hora < 23; hora++) {
                BigDecimal monto = ventasPorHora.getOrDefault(hora, BigDecimal.ZERO)
                        .add(ventasPorHora.getOrDefault(hora + 1, BigDecimal.ZERO));
                if (mejorInicio < 0 || monto.compareTo(mejorMontoFranja) > 0) {
                    mejorInicio = hora;
                    mejorMontoFranja = monto;
                }
            }
        }
        if (mejorInicio >= 0) {
            mejorFranjaHoraria = String.format("%02d:00–%02d:00", mejorInicio, (mejorInicio + 2) % 24);
        }

        // Últimos 14 días, incluyendo días sin ventas.
        List<String> fechasVentas = new ArrayList<>();
        List<BigDecimal> montosVentas = new ArrayList<>();
        for (int i = 13; i >= 0; i--) {
            LocalDate dia = hoy.minusDays(i);
            fechasVentas.add(dia.format(DIA_MES));
            montosVentas.add(ventasPorDia.getOrDefault(dia, BigDecimal.ZERO));
        }

        // Ventas por categoría, de mayor a menor.
        List<Map.Entry<String, BigDecimal>> categorias = ventasPorCategoria.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .toList();
        if (categorias.size() > 4) {
            BigDecimal otros = categorias.subList(4, categorias.size()).stream()
                    .map(Map.Entry::getValue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            categorias = new ArrayList<>(categorias.subList(0, 4));
            categorias.add(Map.entry("Otros", otros));
        }
        dto.setCategoriasLabels(categorias.stream().map(Map.Entry::getKey).toList());
        dto.setCategoriasMontos(categorias.stream().map(Map.Entry::getValue).toList());

        // Top 5 productos por importe vendido en el mes.
        List<Map.Entry<String, BigDecimal>> topProductos = montosPorProducto.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .limit(5)
                .toList();
        dto.setTopProductosLabels(topProductos.stream().map(Map.Entry::getKey).toList());
        dto.setTopProductosCantidades(topProductos.stream()
                .map(e -> cantidadesPorProducto.getOrDefault(e.getKey(), 0))
                .toList());
        dto.setTopProductosMontos(topProductos.stream().map(Map.Entry::getValue).toList());

        dto.setCondicionesLabels(new ArrayList<>(ventasPorCondicion.keySet()));
        dto.setCondicionesMontos(new ArrayList<>(ventasPorCondicion.values()));
        dto.setMediosPagoLabels(mediosPagoLabels);
        dto.setMediosPagoMontos(mediosPagoMontos);

        // Compras del mes.
        BigDecimal totalComprasMes = BigDecimal.ZERO;
        Map<YearMonth, BigDecimal> ventasPorMesMap = new HashMap<>();
        Map<YearMonth, BigDecimal> comprasPorMesMap = new HashMap<>();
        Map<YearMonth, BigDecimal> gananciaPorMesMap = new HashMap<>();

        for (VentaDto venta : ventas) {
            if ("COMPLETADA".equalsIgnoreCase(venta.getEstado()) && venta.getFecha() != null) {
                YearMonth ym = YearMonth.from(venta.getFecha());
                ventasPorMesMap.merge(ym, venta.getMontoTotal() != null
                        ? venta.getMontoTotal() : BigDecimal.ZERO, BigDecimal::add);

                BigDecimal gananciaVenta = BigDecimal.ZERO;
                for (VentaDetalleDto detalle : venta.getDetalles()) {
                    if (detalle.getProductoId() == null) {
                        continue;
                    }
                    ProductoDto producto = productoPorId.get(detalle.getProductoId());
                    int cantidad = detalle.getCantidad() != null ? detalle.getCantidad() : 0;
                    if (producto != null && cantidad > 0) {
                        BigDecimal costo = producto.getCostoActual() != null ? producto.getCostoActual() : BigDecimal.ZERO;
                        BigDecimal precio = detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : BigDecimal.ZERO;
                        gananciaVenta = gananciaVenta.add(
                                precio.subtract(costo).multiply(BigDecimal.valueOf(cantidad)));
                    }
                }
                gananciaPorMesMap.merge(ym, gananciaVenta, BigDecimal::add);
            }
        }
        for (CompraDto compra : compras) {
            if (!"COMPLETADA".equalsIgnoreCase(compra.getEstado()) || compra.getFecha() == null) {
                continue;
            }
            BigDecimal monto = compra.getMontoTotal() != null ? compra.getMontoTotal() : BigDecimal.ZERO;
            YearMonth ym = YearMonth.from(compra.getFecha());
            comprasPorMesMap.merge(ym, monto, BigDecimal::add);
            if (ym.equals(mesActual)) {
                totalComprasMes = totalComprasMes.add(monto);
            }
        }

        // Últimos 6 meses.
        List<String> mesesLabels = new ArrayList<>();
        List<BigDecimal> ventasPorMes = new ArrayList<>();
        List<BigDecimal> comprasPorMes = new ArrayList<>();
        List<BigDecimal> gananciasPorMes = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = mesActual.minusMonths(i);
            mesesLabels.add(ym.format(MES_ANIO));
            ventasPorMes.add(ventasPorMesMap.getOrDefault(ym, BigDecimal.ZERO));
            comprasPorMes.add(comprasPorMesMap.getOrDefault(ym, BigDecimal.ZERO));
            gananciasPorMes.add(gananciaPorMesMap.getOrDefault(ym, BigDecimal.ZERO));
        }

        // Inventario, bajo stock, reposición sugerida y stock dormido.
        BigDecimal valorInventario = BigDecimal.ZERO;
        int productosSinCosto = 0;
        List<ProductoDto> productosBajoStock = new ArrayList<>();
        List<ProductoReposicionDto> reposicionSugerida = new ArrayList<>();
        List<ProductoDto> productosSinMovimientoLista = new ArrayList<>();
        int productosSinMovimiento = 0;
        BigDecimal valorStockDormido = BigDecimal.ZERO;
        for (ProductoDto producto : productos) {
            int stock = producto.getStock() != null ? producto.getStock() : 0;
            BigDecimal costo = producto.getCostoActual() != null ? producto.getCostoActual() : BigDecimal.ZERO;
            if (costo.signum() <= 0) {
                productosSinCosto++;
            }
            valorInventario = valorInventario.add(costo.multiply(BigDecimal.valueOf(stock)));

            int minimo = producto.getStockMinimo() != null ? producto.getStockMinimo() : 5;
            if (stock <= minimo) {
                productosBajoStock.add(producto);
            }

            int vendidos30 = producto.getId() != null
                    ? cantidades30DiasPorProducto.getOrDefault(producto.getId(), 0)
                    : 0;
            BigDecimal promedioDiario = BigDecimal.valueOf(vendidos30)
                    .divide(BigDecimal.valueOf(DIAS_VENTANA_REPOSICION), 2, RoundingMode.HALF_UP);
            BigDecimal diasCobertura = promedioDiario.signum() > 0
                    ? BigDecimal.valueOf(stock).divide(promedioDiario, 1, RoundingMode.HALF_UP)
                    : null;
            boolean porCobertura = diasCobertura != null
                    && diasCobertura.compareTo(BigDecimal.valueOf(DIAS_COBERTURA_ALERTA)) <= 0;
            if (stock <= minimo || porCobertura) {
                ProductoReposicionDto repo = new ProductoReposicionDto();
                repo.setProductoId(producto.getId());
                repo.setNombre(producto.getNombre());
                repo.setSku(producto.getSku());
                repo.setStock(stock);
                repo.setStockMinimo(minimo);
                repo.setPromedioDiario(promedioDiario);
                repo.setDiasCobertura(diasCobertura);
                reposicionSugerida.add(repo);
            }

            if (stock > 0 && vendidos30 == 0) {
                productosSinMovimiento++;
                valorStockDormido = valorStockDormido.add(costo.multiply(BigDecimal.valueOf(stock)));
                productosSinMovimientoLista.add(producto);
            }
        }

        reposicionSugerida.sort(Comparator
                .comparing(ProductoReposicionDto::getDiasCobertura, Comparator.nullsLast(BigDecimal::compareTo))
                .thenComparing(ProductoReposicionDto::getStock, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(ProductoReposicionDto::getNombre, Comparator.nullsLast(String::compareToIgnoreCase)));
        if (reposicionSugerida.size() > 6) {
            reposicionSugerida = new ArrayList<>(reposicionSugerida.subList(0, 6));
        }

        Comparator<ProductoDto> porValorDormido = Comparator.comparing(
                (ProductoDto p) -> (p.getCostoActual() != null ? p.getCostoActual() : BigDecimal.ZERO)
                        .multiply(BigDecimal.valueOf(p.getStock() != null ? p.getStock() : 0)),
                Comparator.reverseOrder());
        productosSinMovimientoLista.sort(porValorDormido);
        List<String> productosSinMovimientoNombres = productosSinMovimientoLista.stream()
                .limit(4)
                .map(ProductoDto::getNombre)
                .toList();

        dto.setTotalVentasMes(totalVentasMes);
        dto.setTotalVentasMesAnterior(totalVentasMesAnterior);
        dto.setTotalVentasHoy(totalVentasHoy);
        dto.setTicketPromedio(facturasMes > 0
                ? totalVentasMes.divide(BigDecimal.valueOf(facturasMes), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO);
        dto.setTotalComprasMes(totalComprasMes);
        dto.setGananciaEstimadaMes(gananciaMes);
        dto.setValorInventario(valorInventario);
        dto.setFacturasEmitidasCount(facturasTodas);
        dto.setFacturasMesCount(facturasMes);
        dto.setTotalProductosCount(productos.size());
        dto.setTotalClientesCount(clienteService.findAll().size());
        dto.setTotalProveedoresCount(proveedorService.findAll().size());
        dto.setProductosBajoStockCount(productosBajoStock.size());
        dto.setProductosSinCostoCount(productosSinCosto);
        dto.setFechasVentas(fechasVentas);
        dto.setMontosVentas(montosVentas);
        dto.setMesesLabels(mesesLabels);
        dto.setVentasPorMes(ventasPorMes);
        dto.setComprasPorMes(comprasPorMes);
        dto.setGananciasPorMes(gananciasPorMes);
        dto.setProductosBajoStockList(productosBajoStock);
        dto.setReposicionSugerida(reposicionSugerida);
        dto.setUltimasVentas(ventas.stream().limit(5).collect(Collectors.toList()));
        dto.setProductosSinMovimientoCount(productosSinMovimiento);
        dto.setValorStockDormido(valorStockDormido);
        dto.setProductosSinMovimientoNombres(productosSinMovimientoNombres);
        dto.setMejorDiaSemana(mejorDiaSemana);
        dto.setMejorFranjaHoraria(mejorFranjaHoraria);

        LOG.info("Dashboard: ventas mes {}, hoy {}, compras mes {}, facturas {}, bajo stock {}",
                totalVentasMes, totalVentasHoy, totalComprasMes, facturasMes, productosBajoStock.size());

        return dto;
    }

    private String nombreDia(DayOfWeek dia) {
        return switch (dia) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }
}
