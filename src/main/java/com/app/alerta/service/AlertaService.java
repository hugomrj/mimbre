package com.app.alerta.service;

import com.app.alerta.dto.AlertasDto;
import com.app.alerta.dto.ProductoAlertaDto;
import com.app.producto.dto.ProductoDto;
import com.app.producto.service.ProductoService;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.service.VentaService;
import jakarta.inject.Singleton;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Singleton
public class AlertaService {

    private static final int DIAS_VENTANA = 30;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ProductoService productoService;
    private final VentaService ventaService;

    public AlertaService(ProductoService productoService, VentaService ventaService) {
        this.productoService = productoService;
        this.ventaService = ventaService;
    }

    public AlertasDto obtenerAlertas() {
        LocalDate hoy = LocalDate.now();
        LocalDate inicioVentana = hoy.minusDays(DIAS_VENTANA - 1);

        List<ProductoDto> productos = productoService.findAll();
        List<VentaDto> ventas = ventaService.findAllConDetalles();

        Map<Long, Integer> unidadesVentana = new HashMap<>();
        Map<Long, LocalDate> ultimaVenta = new HashMap<>();

        for (VentaDto venta : ventas) {
            if (!"COMPLETADA".equalsIgnoreCase(venta.getEstado()) || venta.getFecha() == null) {
                continue;
            }
            LocalDate fecha = venta.getFecha().toLocalDate();
            if (fecha.isAfter(hoy)) {
                continue;
            }
            for (VentaDetalleDto detalle : venta.getDetalles()) {
                if (detalle.getProductoId() == null || detalle.getCantidad() == null
                        || detalle.getCantidad() <= 0) {
                    continue;
                }
                if (!fecha.isBefore(inicioVentana)) {
                    unidadesVentana.merge(detalle.getProductoId(), detalle.getCantidad(), Integer::sum);
                }
                LocalDate ultima = ultimaVenta.get(detalle.getProductoId());
                if (ultima == null || fecha.isAfter(ultima)) {
                    ultimaVenta.put(detalle.getProductoId(), fecha);
                }
            }
        }

        List<ProductoAlertaDto> sinCosto = new ArrayList<>();
        List<ProductoAlertaDto> sinMovimiento = new ArrayList<>();
        BigDecimal valorStockDormido = BigDecimal.ZERO;

        for (ProductoDto producto : productos) {
            BigDecimal costo = producto.getCostoActual() != null ? producto.getCostoActual() : BigDecimal.ZERO;
            int stock = producto.getStock() != null ? producto.getStock() : 0;
            BigDecimal valorStock = costo.multiply(BigDecimal.valueOf(stock));
            boolean esSinCosto = costo.signum() <= 0;
            int vendidos = producto.getId() != null
                    ? unidadesVentana.getOrDefault(producto.getId(), 0)
                    : 0;
            boolean esDormido = stock > 0 && vendidos == 0;

            if (!esSinCosto && !esDormido) {
                continue;
            }

            ProductoAlertaDto alerta = new ProductoAlertaDto();
            alerta.setProductoId(producto.getId());
            alerta.setNombre(producto.getNombre());
            alerta.setSku(producto.getSku());
            alerta.setStock(stock);
            alerta.setCostoActual(costo);
            alerta.setPrecioVenta(producto.getPrecioVenta());
            alerta.setValorStock(valorStock);
            LocalDate ultima = producto.getId() != null ? ultimaVenta.get(producto.getId()) : null;
            alerta.setUltimaVenta(ultima != null ? ultima.format(FECHA) : "Sin ventas");

            if (esSinCosto) {
                sinCosto.add(alerta);
            }
            if (esDormido) {
                sinMovimiento.add(alerta);
                valorStockDormido = valorStockDormido.add(valorStock);
            }
        }

        sinCosto.sort(Comparator.comparing(ProductoAlertaDto::getNombre,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        sinMovimiento.sort(Comparator
                .comparing(ProductoAlertaDto::getValorStock, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ProductoAlertaDto::getNombre,
                        Comparator.nullsLast(String::compareToIgnoreCase)));

        AlertasDto dto = new AlertasDto();
        dto.setProductosSinCosto(sinCosto);
        dto.setProductosSinMovimiento(sinMovimiento);
        dto.setValorStockDormido(valorStockDormido);
        dto.setTotalAlertas(sinCosto.size() + sinMovimiento.size());
        return dto;
    }
}
