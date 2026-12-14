package com.app;

import com.app.exception.BusinessException;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.dto.ProductoFormDto;
import com.app.producto.repository.ProductoRepository;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest(transactional = false, propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_pos_pagos_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class PosPagosTest {

    @Inject
    ProductoService productoService;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    ProductoRepository productoRepository;

    @Inject
    VentaService ventaService;

    @Inject
    FormaPagoService formaPagoService;

    @Test
    void elCodigoDeBarrasEncuentraSoloProductosActivos() {
        ProductoDto producto = crearProducto("7790001234567");

        assertTrue(productoService.buscarPorCodigoBarras("7790001234567").isPresent());
        assertEquals(producto.getId(),
                productoService.buscarPorCodigoBarras("  7790001234567  ").orElseThrow().getId());
        assertFalse(productoService.buscarPorCodigoBarras("0000000000000").isPresent());

        productoService.delete(producto.getId());
        assertFalse(productoService.buscarPorCodigoBarras("7790001234567").isPresent());
    }

    @Test
    void registraPagosMixtosYCalculaElVueltoDelEfectivo() {
        ProductoDto producto = crearProducto(null);
        FormaPagoDto efectivo = formaPago("EFECTIVO");
        FormaPagoDto transferencia = formaPago("TRANSFERENCIA");

        VentaDto venta = venta(producto.getId(), 2);
        venta.setPagos(List.of(
                pago(efectivo, new BigDecimal("50"), new BigDecimal("100"), null),
                pago(transferencia, new BigDecimal("150"), null, "TX-001")
        ));

        VentaDto guardada = ventaService.registrarVenta(venta);
        VentaDto detalle = ventaService.findById(guardada.getId()).orElseThrow();

        assertEquals(2, detalle.getPagos().size());
        VentaPagoDto pagoEfectivo = detalle.getPagos().stream()
                .filter(VentaPagoDto::isEsEfectivo)
                .findFirst()
                .orElseThrow();
        VentaPagoDto pagoTransferencia = detalle.getPagos().stream()
                .filter(p -> !p.isEsEfectivo())
                .findFirst()
                .orElseThrow();

        assertEquals(0, new BigDecimal("50").compareTo(pagoEfectivo.getVuelto()));
        assertEquals(0, new BigDecimal("100").compareTo(pagoEfectivo.getMontoRecibido()));
        assertEquals("TX-001", pagoTransferencia.getReferencia());
        assertNull(pagoTransferencia.getMontoRecibido());
        assertEquals(8, productoRepository.findById(producto.getId()).orElseThrow().getStock());
    }

    @Test
    void rechazaPagosQueNoCierranContraElTotalYSinPagoEnContado() {
        ProductoDto producto = crearProducto(null);
        FormaPagoDto efectivo = formaPago("EFECTIVO");

        VentaDto sinPago = venta(producto.getId(), 1);
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(sinPago));

        VentaDto pagoIncompleto = venta(producto.getId(), 1);
        pagoIncompleto.setPagos(List.of(pago(efectivo, new BigDecimal("50"),
                new BigDecimal("50"), null)));
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(pagoIncompleto));

        VentaDto efectivoInsuficiente = venta(producto.getId(), 1);
        efectivoInsuficiente.setPagos(List.of(pago(efectivo, new BigDecimal("100"),
                new BigDecimal("90"), null)));
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(efectivoInsuficiente));

        assertEquals(10, productoRepository.findById(producto.getId()).orElseThrow().getStock());
    }

    @Test
    void laVentaACreditoNoAdmitePagos() {
        ProductoDto producto = crearProducto(null);
        FormaPagoDto efectivo = formaPago("EFECTIVO");

        VentaDto credito = venta(producto.getId(), 1);
        credito.setCondicion("Crédito");
        credito.setPagos(List.of(pago(efectivo, new BigDecimal("100"),
                new BigDecimal("100"), null)));

        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(credito));
        assertEquals(10, productoRepository.findById(producto.getId()).orElseThrow().getStock());
    }

    private ProductoDto crearProducto(String codigoBarras) {
        String sufijo = String.valueOf(System.nanoTime());
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("POS " + sufijo, "Categoría de prueba"));
        ProductoFormDto form = new ProductoFormDto("Producto POS " + sufijo, "SKU-POS-" + sufijo,
                new BigDecimal("100"), 10, "POS " + sufijo);
        form.setCategoriaId(categoria.getId());
        form.setCostoActual(new BigDecimal("50"));
        form.setPrecioCompra(new BigDecimal("50"));
        if (codigoBarras != null) {
            form.setCodigoBarras(codigoBarras);
        }
        return productoService.save(form);
    }

    private FormaPagoDto formaPago(String codigo) {
        return formaPagoService.findAllActivas().stream()
                .filter(f -> codigo.equals(f.getCodigo()))
                .findFirst()
                .orElseThrow();
    }

    private VentaDto venta(Long productoId, int cantidad) {
        VentaDto venta = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        venta.setDetalles(List.of(detalle));
        return venta;
    }

    private VentaPagoDto pago(FormaPagoDto forma, BigDecimal monto,
                              BigDecimal recibido, String referencia) {
        VentaPagoDto pago = new VentaPagoDto();
        pago.setFormaPagoId(forma.getId());
        pago.setMonto(monto);
        pago.setMontoRecibido(recibido);
        pago.setReferencia(referencia);
        return pago;
    }
}
