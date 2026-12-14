package com.app;

import com.app.alerta.dto.AlertasDto;
import com.app.alerta.service.AlertaService;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@MicronautTest(transactional = false, propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_alerta_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class AlertaTest {

    @Inject
    AlertaService alertaService;

    @Inject
    ProductoService productoService;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    VentaService ventaService;

    @Inject
    FormaPagoService formaPagoService;

    @Test
    void detectaProductosSinCostoYStockDormido() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Alertas", "Categoría de prueba"));
        crearProducto(categoria, "Sin costo", "SKU-ALERTA-0", new BigDecimal("0"), 10);
        ProductoDto vendido = crearProducto(categoria, "Vendido", "SKU-ALERTA-1",
                new BigDecimal("50"), 10);
        crearProducto(categoria, "Dormido", "SKU-ALERTA-2", new BigDecimal("50"), 2);

        ventaService.registrarVenta(venta(vendido.getId(), 2, LocalDateTime.now().minusDays(1)));

        AlertasDto alertas = alertaService.obtenerAlertas();

        assertEquals(1, alertas.getProductosSinCosto().size());
        assertEquals("Sin costo", alertas.getProductosSinCosto().get(0).getNombre());
        assertEquals(2, alertas.getProductosSinMovimiento().size());
        assertEquals("Dormido", alertas.getProductosSinMovimiento().get(0).getNombre());
        assertEquals(0, new BigDecimal("100").compareTo(alertas.getValorStockDormido()));
        assertEquals(3, alertas.getTotalAlertas());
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
