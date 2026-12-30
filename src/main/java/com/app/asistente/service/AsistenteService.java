package com.app.asistente.service;

import com.app.alerta.dto.AlertasDto;
import com.app.alerta.dto.ProductoAlertaDto;
import com.app.alerta.service.AlertaService;
import com.app.asistente.dto.RespuestaAsistenteDto;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.service.ProductoService;
import com.app.utils.FormatoNumero;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.model.VentaPago;
import com.app.venta.repository.VentaPagoRepository;
import com.app.venta.service.VentaService;
import jakarta.inject.Singleton;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Singleton
public class AsistenteService {

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final String[] DIAS_SEMANA = {"Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"};
    private static final String[] MESES = {"ene", "feb", "mar", "abr", "may", "jun",
            "jul", "ago", "sep", "oct", "nov", "dic"};

    private static final List<String> SUGERENCIAS = List.of(
            "¿Cuánto vendí hoy?",
            "¿Cuánto vendí ayer?",
            "¿Cuánto vendí esta semana?",
            "¿Cuánto vendí este mes?",
            "¿Cuánto vendí este año?",
            "¿Cuánto es mi ganancia estimada este mes?",
            "¿Qué productos se venden más este mes?",
            "¿Cuáles son mis mejores clientes este mes?",
            "¿Cuáles son los medios de pago este mes?",
            "¿Cuál es mi ticket promedio este mes?",
            "¿Qué productos tengo que reponer?",
            "¿Qué productos no se vendieron en los últimos 30 días?"
    );

    private final VentaService ventaService;
    private final ProductoService productoService;
    private final VentaPagoRepository ventaPagoRepository;
    private final FormaPagoService formaPagoService;
    private final AlertaService alertaService;

    public AsistenteService(VentaService ventaService,
                            ProductoService productoService,
                            VentaPagoRepository ventaPagoRepository,
                            FormaPagoService formaPagoService,
                            AlertaService alertaService) {
        this.ventaService = ventaService;
        this.productoService = productoService;
        this.ventaPagoRepository = ventaPagoRepository;
        this.formaPagoService = formaPagoService;
        this.alertaService = alertaService;
    }

    public List<String> sugerencias() {
        return SUGERENCIAS;
    }

    public RespuestaAsistenteDto consultar(String pregunta) {
        String q = normalizar(pregunta);
        if (q.isEmpty()) {
            return noEncontrada();
        }

        if (q.contains("sin movimiento") || q.contains("no se vendieron") || q.contains("no se vendio")) {
            return stockDormido();
        }
        if ((q.contains("stock") && (q.contains("bajo") || q.contains("minimo")))
                || q.contains("reponer") || q.contains("reposicion")) {
            return stockBajo();
        }
        if (q.contains("ticket")) {
            return ticketPromedio(q);
        }
        if (q.contains("medio") || q.contains("forma de pago") || q.contains("formas de pago")
                || q.contains("como me pagaron")) {
            return mediosPago(q);
        }
        if (q.contains("cliente") && (q.contains("mejor") || q.contains("mas")
                || q.contains("ranking") || q.contains("top") || q.contains("compran"))) {
            return topClientes(q);
        }
        if (q.contains("producto") && (q.contains("mas vendido") || q.contains("mas se venden")
                || q.contains("se venden mas") || q.contains("vendieron") || q.contains("top producto"))) {
            return topProductos(q);
        }
        if (q.contains("ganancia") || q.contains("margen")) {
            return ganancia(q);
        }
        if (q.contains("venta") || q.contains("vendi") || q.contains("factur")
                || q.contains("ingres") || q.contains("gane")) {
            return ventas(q);
        }

        return noEncontrada();
    }

    private RespuestaAsistenteDto ventas(String q) {
        Rango r = rango(q, "dia");
        List<VentaDto> ventas = ventasEnRango(r);
        BigDecimal total = ventas.stream()
                .map(v -> nz(v.getMontoTotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        RespuestaAsistenteDto respuesta = base("Ventas de " + r.etiqueta(), "fa-chart-line");
        respuesta.setMontoTexto(FormatoNumero.miles(total));
        respuesta.setDetalle(periodoTexto(r));
        if (ventas.isEmpty()) {
            respuesta.setTexto("No hubo ventas " + r.etiqueta() + ".");
        } else {
            respuesta.setTexto("Vendiste " + FormatoNumero.miles(total) + " en " + facturasTexto(ventas.size()) + ".");
            Serie serie = serie(ventas, r, Map.of(), false);
            respuesta.setTipoGrafico("dia".equals(r.clave()) ? "barras" : "linea");
            respuesta.setFormatoValor("monto");
            respuesta.setEtiquetas(serie.etiquetas);
            respuesta.setValores(serie.valores);
        }
        respuesta.setEnlace(urlReporte("ventas", r));
        respuesta.setEnlaceTexto("Ver reporte de ventas");
        return respuesta;
    }

    private RespuestaAsistenteDto ganancia(String q) {
        Rango r = rango(q, "mes");
        List<VentaDto> ventas = ventasEnRango(r);
        Map<Long, ProductoDto> productos = productosPorId();
        BigDecimal total = ventas.stream()
                .map(v -> gananciaVenta(v, productos))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        RespuestaAsistenteDto respuesta = base("Ganancia estimada de " + r.etiqueta(), "fa-chart-line");
        respuesta.setMontoTexto(FormatoNumero.miles(total));
        respuesta.setDetalle("Calculada con el costo registrado en cada venta. " + periodoTexto(r));
        if (ventas.isEmpty()) {
            respuesta.setTexto("No hubo ventas " + r.etiqueta() + ".");
        } else {
            respuesta.setTexto("La ganancia estimada es " + FormatoNumero.miles(total) + ".");
            Serie serie = serie(ventas, r, productos, true);
            respuesta.setTipoGrafico("dia".equals(r.clave()) ? "barras" : "linea");
            respuesta.setFormatoValor("monto");
            respuesta.setEtiquetas(serie.etiquetas);
            respuesta.setValores(serie.valores);
        }
        respuesta.setEnlace(urlReporte("margen", r));
        respuesta.setEnlaceTexto("Ver reporte de margen");
        return respuesta;
    }

    private RespuestaAsistenteDto topProductos(String q) {
        Rango r = rango(q, "mes");
        List<VentaDto> ventas = ventasEnRango(r);
        Map<String, Integer> cantidades = new LinkedHashMap<>();
        Map<String, BigDecimal> montos = new HashMap<>();

        for (VentaDto venta : ventas) {
            for (VentaDetalleDto detalle : venta.getDetalles()) {
                if (detalle.getCantidad() == null || detalle.getCantidad() <= 0) {
                    continue;
                }
                String nombre = detalle.getProductoNombre() != null ? detalle.getProductoNombre() : "Producto";
                cantidades.merge(nombre, detalle.getCantidad(), Integer::sum);
                montos.merge(nombre, nz(detalle.getSubtotal()), BigDecimal::add);
            }
        }

        List<Map.Entry<String, Integer>> top = cantidades.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .toList();

        RespuestaAsistenteDto respuesta = base("Productos más vendidos de " + r.etiqueta(), "fa-ranking-star");
        respuesta.setDetalle(periodoTexto(r));
        if (top.isEmpty()) {
            respuesta.setTexto("No hubo ventas " + r.etiqueta() + ".");
        } else {
            Map.Entry<String, Integer> primero = top.get(0);
            respuesta.setTexto("El más vendido fue " + primero.getKey() + ", con "
                    + primero.getValue() + " unidades.");
            respuesta.setTipoGrafico("barras_horizontales");
            respuesta.setFormatoValor("unidades");
            respuesta.setEtiquetas(top.stream().map(Map.Entry::getKey).toList());
            respuesta.setValores(top.stream()
                    .map(e -> BigDecimal.valueOf(e.getValue()))
                    .toList());
            for (Map.Entry<String, Integer> e : top) {
                respuesta.getItems().add(e.getKey() + " — "
                        + e.getValue() + " u. — " + FormatoNumero.miles(montos.get(e.getKey())));
            }
        }
        respuesta.setEnlace(urlReporte("ventas-producto", r));
        respuesta.setEnlaceTexto("Ver reporte de productos");
        return respuesta;
    }

    private RespuestaAsistenteDto mediosPago(String q) {
        Rango r = rango(q, "mes");
        List<VentaDto> ventas = ventasEnRango(r);
        Set<Long> ventaIds = new HashSet<>();
        for (VentaDto venta : ventas) {
            if (venta.getId() != null) {
                ventaIds.add(venta.getId());
            }
        }

        Map<Long, BigDecimal> pagosPorForma = new HashMap<>();
        BigDecimal pagosTotal = BigDecimal.ZERO;
        for (VentaPago pago : ventaPagoRepository.findAll()) {
            if (pago.getVentaId() != null && ventaIds.contains(pago.getVentaId())
                    && pago.getMonto() != null) {
                pagosPorForma.merge(pago.getFormaPagoId(), pago.getMonto(), BigDecimal::add);
                pagosTotal = pagosTotal.add(pago.getMonto());
            }
        }

        List<String> etiquetas = new ArrayList<>();
        List<BigDecimal> valores = new ArrayList<>();
        for (FormaPagoDto forma : formaPagoService.findAll()) {
            BigDecimal monto = pagosPorForma.get(forma.getId());
            if (monto != null && monto.signum() > 0) {
                etiquetas.add(forma.getNombre());
                valores.add(monto);
            }
        }
        BigDecimal totalVentas = ventas.stream()
                .map(v -> nz(v.getMontoTotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal sinDetalle = totalVentas.subtract(pagosTotal);
        if (sinDetalle.signum() > 0) {
            etiquetas.add("Sin detalle");
            valores.add(sinDetalle);
        }

        RespuestaAsistenteDto respuesta = base("Medios de pago de " + r.etiqueta(), "fa-credit-card");
        respuesta.setDetalle(periodoTexto(r));
        if (etiquetas.isEmpty()) {
            respuesta.setTexto("No hay pagos registrados " + r.etiqueta() + ".");
        } else {
            int mayor = 0;
            for (int i = 1; i < valores.size(); i++) {
                if (valores.get(i).compareTo(valores.get(mayor)) > 0) {
                    mayor = i;
                }
            }
            BigDecimal total = valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            respuesta.setMontoTexto(FormatoNumero.miles(total));
            respuesta.setTexto("Total cobrado: " + FormatoNumero.miles(total)
                    + ". El medio más usado fue " + etiquetas.get(mayor) + ".");
            respuesta.setTipoGrafico("dona");
            respuesta.setFormatoValor("monto");
            respuesta.setEtiquetas(etiquetas);
            respuesta.setValores(valores);
        }
        return respuesta;
    }

    private RespuestaAsistenteDto topClientes(String q) {
        Rango r = rango(q, "mes");
        List<VentaDto> ventas = ventasEnRango(r);
        Map<String, String> nombres = new HashMap<>();
        Map<String, BigDecimal> totales = new HashMap<>();
        Map<String, Integer> facturas = new HashMap<>();

        for (VentaDto venta : ventas) {
            String nombre = venta.getClienteNombre() != null
                    ? venta.getClienteNombre() : "Cliente Ocasional";
            String clave = venta.getClienteId() != null
                    ? "id:" + venta.getClienteId()
                    : "nombre:" + nombre;
            nombres.putIfAbsent(clave, nombre);
            totales.merge(clave, nz(venta.getMontoTotal()), BigDecimal::add);
            facturas.merge(clave, 1, Integer::sum);
        }

        List<Map.Entry<String, BigDecimal>> top = totales.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .limit(5)
                .toList();

        RespuestaAsistenteDto respuesta = base("Mejores clientes de " + r.etiqueta(), "fa-users");
        respuesta.setDetalle(periodoTexto(r));
        if (top.isEmpty()) {
            respuesta.setTexto("No hubo ventas " + r.etiqueta() + ".");
        } else {
            Map.Entry<String, BigDecimal> primero = top.get(0);
            String nombrePrimero = nombres.get(primero.getKey());
            int facturasPrimero = facturas.getOrDefault(primero.getKey(), 0);
            respuesta.setTexto("El cliente que más compró fue " + nombrePrimero + ", con "
                    + FormatoNumero.miles(primero.getValue()) + " en "
                    + facturasTexto(facturasPrimero) + ".");
            respuesta.setTipoGrafico("barras_horizontales");
            respuesta.setFormatoValor("monto");
            respuesta.setEtiquetas(top.stream().map(e -> nombres.get(e.getKey())).toList());
            respuesta.setValores(top.stream().map(Map.Entry::getValue).toList());
            for (Map.Entry<String, BigDecimal> e : top) {
                respuesta.getItems().add(nombres.get(e.getKey()) + " — "
                        + facturasTexto(facturas.getOrDefault(e.getKey(), 0))
                        + " — " + FormatoNumero.miles(e.getValue()));
            }
        }
        respuesta.setEnlace(urlReporte("ventas-cliente", r));
        respuesta.setEnlaceTexto("Ver reporte de clientes");
        return respuesta;
    }

    private RespuestaAsistenteDto ticketPromedio(String q) {
        Rango r = rango(q, "mes");
        List<VentaDto> ventas = ventasEnRango(r);
        BigDecimal total = ventas.stream()
                .map(v -> nz(v.getMontoTotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal ticket = ventas.isEmpty()
                ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(ventas.size()), 2, RoundingMode.HALF_UP);

        RespuestaAsistenteDto respuesta = base("Ticket promedio de " + r.etiqueta(), "fa-receipt");
        respuesta.setMontoTexto(FormatoNumero.miles(ticket));
        respuesta.setDetalle(periodoTexto(r));
        respuesta.setTexto(ventas.isEmpty()
                ? "No hubo ventas " + r.etiqueta() + "."
                : "El ticket promedio es " + FormatoNumero.miles(ticket)
                + " sobre " + facturasTexto(ventas.size()) + ".");
        respuesta.setEnlace(urlReporte("ventas", r));
        respuesta.setEnlaceTexto("Ver reporte de ventas");
        return respuesta;
    }

    private RespuestaAsistenteDto stockBajo() {
        List<ProductoDto> productos = productoService.findAll().stream()
                .filter(p -> {
                    int stock = p.getStock() != null ? p.getStock() : 0;
                    int minimo = p.getStockMinimo() != null ? p.getStockMinimo() : 5;
                    return stock <= minimo;
                })
                .sorted(Comparator
                        .comparing((ProductoDto p) -> p.getStock() != null ? p.getStock() : 0)
                        .thenComparing(ProductoDto::getNombre, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        RespuestaAsistenteDto respuesta = base("Productos con bajo stock", "fa-triangle-exclamation");
        if (productos.isEmpty()) {
            respuesta.setTexto("No hay productos en stock mínimo o por debajo.");
        } else {
            respuesta.setTexto("Hay " + productos.size()
                    + (productos.size() == 1 ? " producto" : " productos")
                    + " en stock mínimo o por debajo.");
            for (ProductoDto p : productos.stream().limit(8).toList()) {
                int stock = p.getStock() != null ? p.getStock() : 0;
                int minimo = p.getStockMinimo() != null ? p.getStockMinimo() : 5;
                respuesta.getItems().add(p.getNombre() + " — stock " + stock + " (mín. " + minimo + ")");
            }
        }
        respuesta.setEnlace("/ui/reportes/inventario");
        respuesta.setEnlaceTexto("Ver inventario");
        return respuesta;
    }

    private RespuestaAsistenteDto stockDormido() {
        AlertasDto alertas = alertaService.obtenerAlertas();
        List<ProductoAlertaDto> productos = alertas.getProductosSinMovimiento();

        RespuestaAsistenteDto respuesta = base("Productos sin movimiento", "fa-box-open");
        respuesta.setDetalle("Sin ventas en los últimos 30 días.");
        if (productos.isEmpty()) {
            respuesta.setTexto("No hay productos con stock dormido.");
        } else {
            respuesta.setTexto("Hay " + productos.size()
                    + (productos.size() == 1 ? " producto" : " productos")
                    + " con stock y sin ventas en los últimos 30 días. Valor inmovilizado: "
                    + FormatoNumero.miles(alertas.getValorStockDormido()) + ".");
            for (ProductoAlertaDto p : productos.stream().limit(5).toList()) {
                respuesta.getItems().add(p.getNombre() + " — " + p.getStock() + " en stock");
            }
        }
        respuesta.setEnlace("/ui/alertas");
        respuesta.setEnlaceTexto("Ver alertas");
        return respuesta;
    }

    private RespuestaAsistenteDto noEncontrada() {
        RespuestaAsistenteDto respuesta = new RespuestaAsistenteDto();
        respuesta.setEncontrada(false);
        respuesta.setTitulo("No entendí la pregunta");
        respuesta.setTexto("Probá con alguna de las preguntas sugeridas.");
        respuesta.setIcono("fa-circle-info");
        return respuesta;
    }

    private RespuestaAsistenteDto base(String titulo, String icono) {
        RespuestaAsistenteDto respuesta = new RespuestaAsistenteDto();
        respuesta.setEncontrada(true);
        respuesta.setTitulo(titulo);
        respuesta.setIcono(icono);
        return respuesta;
    }

    private String periodoTexto(Rango r) {
        if (r.desde().equals(r.hasta())) {
            return "Fecha: " + r.desde().format(DIA_MES);
        }
        return "Del " + r.desde().format(DIA_MES) + " al " + r.hasta().format(DIA_MES);
    }

    private String facturasTexto(int cantidad) {
        return cantidad + (cantidad == 1 ? " factura" : " facturas");
    }

    private String urlReporte(String tipo, Rango r) {
        return "/ui/reportes/" + tipo + "?desde=" + r.desde() + "&hasta=" + r.hasta();
    }

    private List<VentaDto> ventasEnRango(Rango r) {
        return ventaService.findAllConDetalles().stream()
                .filter(v -> "COMPLETADA".equalsIgnoreCase(v.getEstado()) && v.getFecha() != null)
                .filter(v -> {
                    LocalDate fecha = v.getFecha().toLocalDate();
                    return !fecha.isBefore(r.desde()) && !fecha.isAfter(r.hasta());
                })
                .toList();
    }

    private Map<Long, ProductoDto> productosPorId() {
        Map<Long, ProductoDto> productos = new HashMap<>();
        for (ProductoDto producto : productoService.findAllIncluyendoInactivos()) {
            if (producto.getId() != null) {
                productos.put(producto.getId(), producto);
            }
        }
        return productos;
    }

    private BigDecimal gananciaVenta(VentaDto venta, Map<Long, ProductoDto> productos) {
        BigDecimal total = BigDecimal.ZERO;
        for (VentaDetalleDto detalle : venta.getDetalles()) {
            if (detalle.getProductoId() == null) {
                continue;
            }
            ProductoDto producto = productos.get(detalle.getProductoId());
            int cantidad = detalle.getCantidad() != null ? detalle.getCantidad() : 0;
            if (cantidad <= 0) {
                continue;
            }
            BigDecimal costo = detalle.getCostoUnitario();
            if (costo == null) {
                costo = producto != null ? nz(producto.getCostoActual()) : BigDecimal.ZERO;
            }
            BigDecimal precio = nz(detalle.getPrecioUnitario());
            total = total.add(precio.subtract(costo).multiply(BigDecimal.valueOf(cantidad)));
        }
        return total;
    }

    private Serie serie(List<VentaDto> ventas, Rango r, Map<Long, ProductoDto> productos, boolean ganancia) {
        List<String> etiquetas = new ArrayList<>();
        List<BigDecimal> valores = new ArrayList<>();
        Map<String, BigDecimal> acumulado = new HashMap<>();

        for (VentaDto venta : ventas) {
            BigDecimal valor = ganancia ? gananciaVenta(venta, productos) : nz(venta.getMontoTotal());
            String clave = "dia".equals(r.clave())
                    ? String.format("%02d", venta.getFecha().getHour())
                    : claveSerie(venta.getFecha().toLocalDate(), r);
            acumulado.merge(clave, valor, BigDecimal::add);
        }

        if ("dia".equals(r.clave())) {
            for (int hora = 0; hora < 24; hora++) {
                String clave = String.format("%02d", hora);
                etiquetas.add(clave);
                valores.add(acumulado.getOrDefault(clave, BigDecimal.ZERO));
            }
        } else if ("semana".equals(r.clave()) || "mes".equals(r.clave())) {
            for (LocalDate dia = r.desde(); !dia.isAfter(r.hasta()); dia = dia.plusDays(1)) {
                String clave = claveSerie(dia, r);
                etiquetas.add("semana".equals(r.clave())
                        ? DIAS_SEMANA[dia.getDayOfWeek().getValue() - 1]
                        : String.format("%02d", dia.getDayOfMonth()));
                valores.add(acumulado.getOrDefault(clave, BigDecimal.ZERO));
            }
        } else {
            for (int mes = 1; mes <= r.hasta().getMonthValue(); mes++) {
                String clave = String.format("%04d-%02d", r.hasta().getYear(), mes);
                etiquetas.add(MESES[mes - 1]);
                valores.add(acumulado.getOrDefault(clave, BigDecimal.ZERO));
            }
        }
        return new Serie(etiquetas, valores);
    }

    private String claveSerie(LocalDate fecha, Rango r) {
        if ("semana".equals(r.clave()) || "mes".equals(r.clave())) {
            return fecha.toString();
        }
        return String.format("%04d-%02d", fecha.getYear(), fecha.getMonthValue());
    }

    private Rango rango(String q, String defecto) {
        LocalDate hoy = LocalDate.now();
        String clave = defecto;
        if (q.contains("hoy")) {
            clave = "dia";
        } else if (q.contains("ayer")) {
            clave = "ayer";
        } else if (q.contains("semana")) {
            clave = "semana";
        } else if (q.contains("mes")) {
            clave = "mes";
        } else if (q.matches(".*\\bano\\b.*")) {
            clave = "ano";
        }

        return switch (clave) {
            case "dia" -> new Rango(hoy, hoy, "hoy", "dia");
            case "ayer" -> new Rango(hoy.minusDays(1), hoy.minusDays(1), "ayer", "dia");
            case "semana" -> new Rango(hoy.with(DayOfWeek.MONDAY), hoy, "esta semana", "semana");
            case "mes" -> new Rango(hoy.withDayOfMonth(1), hoy, "este mes", "mes");
            case "ano" -> new Rango(hoy.withDayOfYear(1), hoy, "este año", "ano");
            default -> new Rango(hoy, hoy, "hoy", "dia");
        };
    }

    private String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinAcentos.toLowerCase(Locale.ROOT).trim();
    }

    private BigDecimal nz(BigDecimal valor) {
        return valor != null ? valor : BigDecimal.ZERO;
    }

    private record Rango(LocalDate desde, LocalDate hasta, String etiqueta, String clave) {
    }

    private record Serie(List<String> etiquetas, List<BigDecimal> valores) {
    }
}
