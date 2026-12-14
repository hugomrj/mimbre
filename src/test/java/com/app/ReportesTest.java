package com.app;

import com.app.compra.dto.CompraDetalleDto;
import com.app.compra.dto.CompraDto;
import com.app.compra.service.CompraService;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.dto.ProductoFormDto;
import com.app.producto.service.ProductoService;
import com.app.producto_categoria.model.ProductoCategoria;
import com.app.producto_categoria.repository.ProductoCategoriaRepository;
import com.app.reporte.dto.ReporteDto;
import com.app.reporte.service.ReporteService;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.dto.VentaPagoDto;
import com.app.venta.service.VentaService;
import io.micronaut.context.annotation.Property;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@MicronautTest(propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_reportes_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class ReportesTest {

    @Inject
    ProductoService productoService;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    VentaService ventaService;

    @Inject
    CompraService compraService;

    @Inject
    ReporteService reporteService;

    @Inject
    FormaPagoService formaPagoService;

    @Test
    void losReportesNoSumanAnuladosYUsanElCostoDeProductosInactivos() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Reportes", "Categoría de prueba"));
        ProductoFormDto form = new ProductoFormDto("Producto reporte", "SKU-REP-1",
                new BigDecimal("100"), 100, "Reportes");
        form.setCategoriaId(categoria.getId());
        form.setPrecioCompra(new BigDecimal("50"));
        form.setCostoActual(new BigDecimal("50"));
        ProductoDto producto = productoService.save(form);

        ventaService.registrarVenta(venta(producto.getId(), 2));
        VentaDto ventaAnulada = ventaService.registrarVenta(venta(producto.getId(), 3));
        ventaService.anular(ventaAnulada.getId());
        VentaDto ventaViejaAnulada = venta(producto.getId(), 1);
        ventaViejaAnulada.setFecha(LocalDateTime.now().minusDays(40));
        ventaViejaAnulada = ventaService.registrarVenta(ventaViejaAnulada);
        ventaService.anular(ventaViejaAnulada.getId());

        compraService.registrarCompra(compra(producto.getId(), 5));
        CompraDto compraAnulada = compraService.registrarCompra(compra(producto.getId(), 2));
        compraService.anular(compraAnulada.getId());

        // El producto se desactiva después de vender: los reportes históricos
        // deben seguir encontrando su costo.
        productoService.delete(producto.getId());

        LocalDateTime desde = LocalDateTime.now().minusMinutes(5);
        LocalDateTime hasta = LocalDateTime.now().plusMinutes(5);

        ReporteDto ventas = reporteService.construir("ventas", desde, hasta);
        assertEquals("200", kpi(ventas, "Total vendido"));
        assertEquals("200", kpi(ventas, "Ticket promedio"));
        assertEquals("2", kpi(ventas, "Facturas"));
        assertEquals("1 / 0", kpi(ventas, "Contado / Crédito"));
        assertEquals("1", kpi(ventas, "Anuladas"));
        assertEquals(2, ventas.getFilas().size());

        ReporteDto compras = reporteService.construir("compras", desde, hasta);
        assertEquals("250", kpi(compras, "Total comprado"));
        assertEquals("250", kpi(compras, "Ticket promedio"));
        assertEquals("2", kpi(compras, "Facturas"));
        assertEquals("1", kpi(compras, "Completadas"));
        assertEquals("1", kpi(compras, "Anuladas"));

        ReporteDto margen = reporteService.construir("margen", desde, hasta);
        assertEquals("200", kpi(margen, "Ingresos"));
        assertEquals("100", kpi(margen, "Costo estimado"));
        assertEquals("100", kpi(margen, "Margen"));

        ReporteDto anulaciones = reporteService.construir("anulaciones", desde, hasta);
        assertEquals("3", kpi(anulaciones, "Anulaciones"));
    }

    private VentaDto venta(Long productoId, int cantidad) {
        VentaDto venta = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        detalle.setPrecioUnitario(new BigDecimal("100"));
        venta.setDetalles(List.of(detalle));
        BigDecimal total = new BigDecimal("100").multiply(BigDecimal.valueOf(cantidad));
        FormaPagoDto efectivo = formaPagoService.findAllActivas().stream()
                .filter(FormaPagoDto::isEsEfectivo)
                .findFirst()
                .orElseThrow();
        VentaPagoDto pago = new VentaPagoDto();
        pago.setFormaPagoId(efectivo.getId());
        pago.setMonto(total);
        pago.setMontoRecibido(total);
        venta.setPagos(List.of(pago));
        return venta;
    }

    private CompraDto compra(Long productoId, int cantidad) {
        CompraDto compra = new CompraDto();
        CompraDetalleDto detalle = new CompraDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        detalle.setPrecioCosto(new BigDecimal("50"));
        compra.setDetalles(List.of(detalle));
        return compra;
    }

    private String kpi(ReporteDto reporte, String etiqueta) {
        return reporte.getKpis().stream()
                .filter(k -> etiqueta.equals(k.get("etiqueta")))
                .map(k -> k.get("valor"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("KPI no encontrado: " + etiqueta));
    }
}
