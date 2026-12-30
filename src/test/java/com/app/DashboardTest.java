package com.app;

import com.app.dashboard.controller.DashboardApiController;
import com.app.dashboard.dto.DashboardDto;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.dto.ProductoFormDto;
import com.app.producto.service.ProductoService;
import com.app.producto_categoria.model.ProductoCategoria;
import com.app.producto_categoria.repository.ProductoCategoriaRepository;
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
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@MicronautTest(transactional = false, propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_dashboard_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class DashboardTest {

    @Inject
    DashboardApiController dashboardApiController;

    @Inject
    ProductoService productoService;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    VentaService ventaService;

    @Inject
    FormaPagoService formaPagoService;

    @Test
    void calculaVariacionMensualYAvisaProductosSinCosto() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Dashboard", "Categoría de prueba"));
        ProductoDto sinCosto = crearProducto(categoria, "Dashboard con costo 0", "SKU-DASH-0",
                new BigDecimal("0"), 100);
        crearProducto(categoria, "Dashboard con costo", "SKU-DASH-1", new BigDecimal("50"), 3);

        YearMonth mesActual = YearMonth.now();
        LocalDateTime mesAnterior = mesActual.minusMonths(1).atDay(10).atTime(10, 0);
        LocalDateTime actual = mesActual.atDay(1).atTime(10, 0);

        VentaDto ventaAnterior = venta(sinCosto.getId(), 1, mesAnterior);
        ventaService.registrarVenta(ventaAnterior);
        VentaDto ventaActual = venta(sinCosto.getId(), 2, actual);
        ventaService.registrarVenta(ventaActual);

        DashboardDto dashboard = dashboardApiController.getDashboardData(null);

        assertEquals(1, dashboard.getProductosSinCostoCount());
        assertEquals(1, dashboard.getProductosVendidosSinCosto());
        assertEquals(0, new BigDecimal("200").compareTo(dashboard.getTotalVentasMes()));
        assertEquals(0, new BigDecimal("100").compareTo(dashboard.getTotalVentasMesAnterior()));
        assertEquals(List.of("Efectivo"), dashboard.getMediosPagoLabels());
        assertEquals(1, dashboard.getMediosPagoMontos().size());
        assertEquals(0, new BigDecimal("200").compareTo(dashboard.getMediosPagoMontos().get(0)));
        assertEquals(0, new BigDecimal("200").compareTo(dashboard.getGananciasPorMes().get(5)));
        assertEquals(0, new BigDecimal("100").compareTo(dashboard.getGananciasPorMes().get(4)));
        assertEquals(0, new BigDecimal("200").compareTo(dashboard.getTopProductosMontos().get(0)));
        assertEquals(2, dashboard.getTopProductosCantidades().get(0));
        assertEquals(1, dashboard.getProductosBajoStockCount());
        assertEquals(1, dashboard.getProductosSinMovimientoCount());
        assertEquals(0, new BigDecimal("150").compareTo(dashboard.getValorStockDormido()));
        assertEquals(List.of("Dashboard con costo"), dashboard.getProductosSinMovimientoNombres());
        assertEquals(1, dashboard.getReposicionSugerida().size());
        assertEquals("Dashboard con costo", dashboard.getReposicionSugerida().get(0).getNombre());
        assertEquals("09:00–11:00", dashboard.getMejorFranjaHoraria());
        assertNotNull(dashboard.getMejorDiaSemana());

        DashboardDto noviembre = dashboardApiController.getDashboardData(
                mesActual.minusMonths(1).toString());
        assertEquals(mesActual.minusMonths(1).toString(), noviembre.getMesSeleccionado());
        assertFalse(noviembre.isEsMesActual());
        assertEquals(0, new BigDecimal("100").compareTo(noviembre.getTotalVentasMes()));
        assertEquals(0, BigDecimal.ZERO.compareTo(noviembre.getTotalVentasMesAnterior()));
    }

    @Test
    void usaElCostoDeLaVentaYConservaElHistorialDeUnProductoInactivo() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Historial", "Categoría histórica"));
        ProductoDto producto = crearProducto(categoria, "Producto histórico", "SKU-HIST-1",
                new BigDecimal("50"), 10);
        YearMonth mesViejo = YearMonth.now().minusMonths(2);
        ventaService.registrarVenta(venta(producto.getId(), 2,
                mesViejo.atDay(10).atTime(10, 0)));

        ProductoDto actual = productoService.findById(producto.getId()).orElseThrow();
        ProductoFormDto cambio = new ProductoFormDto(actual.getNombre(), actual.getSku(),
                actual.getPrecioVenta(), actual.getStock(), actual.getCategoria());
        cambio.setCategoriaId(actual.getCategoriaId());
        cambio.setPrecioCompra(new BigDecimal("80"));
        cambio.setCostoActual(new BigDecimal("80"));
        productoService.update(producto.getId(), cambio);

        DashboardDto dashboard = dashboardApiController.getDashboardData(mesViejo.toString());
        assertEquals(0, new BigDecimal("200").compareTo(dashboard.getTotalVentasMes()));
        assertEquals(0, new BigDecimal("100").compareTo(dashboard.getGananciaEstimadaMes()));
        assertEquals(List.of("Historial"), dashboard.getCategoriasLabels());
        assertEquals("Producto histórico", dashboard.getTopProductosLabels().get(0));

        productoService.delete(producto.getId());
        DashboardDto inactivo = dashboardApiController.getDashboardData(mesViejo.toString());
        assertEquals(0, new BigDecimal("100").compareTo(inactivo.getGananciaEstimadaMes()));
        assertEquals(List.of("Historial"), inactivo.getCategoriasLabels());
        assertEquals("Producto histórico", inactivo.getTopProductosLabels().get(0));
    }

    private ProductoDto crearProducto(ProductoCategoria categoria, String nombre,
                                      String sku, BigDecimal costoActual, int stock) {
        ProductoFormDto form = new ProductoFormDto(nombre, sku,
                new BigDecimal("100"), stock, categoria.getNombre());
        form.setCategoriaId(categoria.getId());
        form.setPrecioCompra(costoActual);
        form.setCostoActual(costoActual);
        return productoService.save(form);
    }

    private VentaDto venta(Long productoId, int cantidad, LocalDateTime fecha) {
        VentaDto venta = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        detalle.setPrecioUnitario(new BigDecimal("100"));
        venta.setDetalles(List.of(detalle));
        venta.setFecha(fecha);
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
}
