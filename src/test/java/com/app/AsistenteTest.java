package com.app;

import com.app.asistente.dto.RespuestaAsistenteDto;
import com.app.asistente.service.AsistenteService;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest(transactional = false, propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_asistente_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class AsistenteTest {

    @Inject
    AsistenteService asistenteService;

    @Inject
    ProductoService productoService;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    VentaService ventaService;

    @Inject
    FormaPagoService formaPagoService;

    @Test
    void respondeConsultasBasicas() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Asistente", "Categoría de prueba"));
        ProductoDto productoA = crearProducto(categoria, "Producto A", "SKU-ASIST-A",
                new BigDecimal("50"), 100);
        ProductoDto productoB = crearProducto(categoria, "Producto B", "SKU-ASIST-B",
                new BigDecimal("20"), 100);
        crearProducto(categoria, "Producto C", "SKU-ASIST-C", new BigDecimal("50"), 2);

        LocalDateTime hoy = LocalDateTime.now();
        VentaDto ventaA = venta(productoA.getId(), 3, hoy);
        ventaA.setClienteNombre("Cliente A");
        ventaService.registrarVenta(ventaA);
        VentaDto ventaB = venta(productoB.getId(), 1, hoy);
        ventaB.setClienteNombre("Cliente B");
        ventaService.registrarVenta(ventaB);
        VentaDto ventaAyer = venta(productoA.getId(), 2, hoy.minusDays(1));
        ventaAyer.setClienteNombre("Cliente A");
        ventaService.registrarVenta(ventaAyer);

        assertEquals("400", asistenteService.consultar("¿Cuánto vendí hoy?").getMontoTexto());
        assertEquals("200", asistenteService.consultar("¿Cuánto vendí ayer?").getMontoTexto());
        assertEquals("230", asistenteService.consultar(
                "¿Cuánto es mi ganancia estimada de hoy?").getMontoTexto());
        assertEquals("200", asistenteService.consultar(
                "¿Cuál es mi ticket promedio este mes?").getMontoTexto());

        RespuestaAsistenteDto top = asistenteService.consultar(
                "¿Qué productos se venden más este mes?");
        assertTrue(top.isEncontrada());
        assertEquals("Producto A", top.getEtiquetas().get(0));

        RespuestaAsistenteDto clientes = asistenteService.consultar(
                "¿Cuáles son mis mejores clientes este mes?");
        assertTrue(clientes.isEncontrada());
        assertEquals("Cliente A", clientes.getEtiquetas().get(0));

        RespuestaAsistenteDto medios = asistenteService.consultar(
                "¿Cuáles son los medios de pago este mes?");
        assertTrue(medios.getEtiquetas().contains("Efectivo"));

        RespuestaAsistenteDto reposicion = asistenteService.consultar(
                "¿Qué productos tengo que reponer?");
        assertTrue(reposicion.isEncontrada());
        assertTrue(reposicion.getTexto().contains("1 producto"));

        RespuestaAsistenteDto dormidos = asistenteService.consultar(
                "¿Qué productos no se vendieron en los últimos 30 días?");
        assertTrue(dormidos.isEncontrada());
        assertTrue(dormidos.getTexto().contains("1 producto"));
        assertTrue(dormidos.getItems().get(0).startsWith("Producto C"));

        assertFalse(asistenteService.consultar("hola").isEncontrada());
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
