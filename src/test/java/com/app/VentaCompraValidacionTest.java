package com.app;

import com.app.cliente.dto.ClienteDto;
import com.app.cliente.service.ClienteService;
import com.app.compra.dto.CompraDetalleDto;
import com.app.compra.dto.CompraDto;
import com.app.compra.service.CompraService;
import com.app.exception.BusinessException;
import com.app.exception.ResourceNotFoundException;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.dto.ProductoDto;
import com.app.producto.dto.ProductoFormDto;
import com.app.producto.model.Producto;
import com.app.producto.repository.ProductoRepository;
import com.app.producto.service.ProductoService;
import com.app.producto_categoria.model.ProductoCategoria;
import com.app.producto_categoria.repository.ProductoCategoriaRepository;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.dto.VentaPagoDto;
import com.app.venta.controller.VentaUiController;
import com.app.venta.service.VentaService;
import io.micronaut.context.annotation.Property;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest(propertySources = "classpath:application-test.properties")
@Property(name = "datasources.default.url",
        value = "jdbc:h2:mem:mimbre_validacion_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class VentaCompraValidacionTest {

    @Inject
    VentaService ventaService;

    @Inject
    CompraService compraService;

    @Inject
    ProductoService productoService;

    @Inject
    ProductoRepository productoRepository;

    @Inject
    ProductoCategoriaRepository productoCategoriaRepository;

    @Inject
    Validator validator;

    @Inject
    FormaPagoService formaPagoService;

    @Inject
    ClienteService clienteService;

    @Inject
    VentaUiController ventaUiController;

    private Long crearProducto() {
        ProductoCategoria categoria = productoCategoriaRepository.save(
                new ProductoCategoria("Validación", "Categoría de prueba"));
        ProductoFormDto form = new ProductoFormDto("Producto validación", "SKU-VAL-" + System.nanoTime(),
                new BigDecimal("100"), 20, "Validación");
        form.setCategoriaId(categoria.getId());
        form.setPrecioCompra(new BigDecimal("50"));
        form.setCostoActual(new BigDecimal("50"));
        ProductoDto producto = productoService.save(form);
        return producto.getId();
    }

    @Test
    void ventaRechazaCantidadNoPositivaYNoModificaStock() {
        Long productoId = crearProducto();
        VentaDto venta = venta(productoId, 0);

        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(venta));
        assertEquals(20, stock(productoId));
    }

    @Test
    void ventaRechazaProductoNuloYCondicionInvalida() {
        Long productoId = crearProducto();
        VentaDto productoSinId = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setCantidad(1);
        productoSinId.setDetalles(List.of(detalle));
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(productoSinId));

        VentaDto condicionInvalida = venta(productoId, 1);
        condicionInvalida.setCondicion("Cheque");
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(condicionInvalida));
        assertEquals(20, stock(productoId));

        VentaDto numeroInvalido = venta(productoId, 1);
        numeroInvalido.setNumeroFactura("F-1");
        assertThrows(BusinessException.class, () -> ventaService.registrarVenta(numeroInvalido));
        assertEquals(20, stock(productoId));
    }

    @Test
    void ventaRechazaClienteInexistente() {
        Long productoId = crearProducto();
        VentaDto venta = venta(productoId, 1);
        venta.setClienteId(999_999L);
        assertThrows(ResourceNotFoundException.class, () -> ventaService.registrarVenta(venta));
        assertEquals(20, stock(productoId));
    }

    @Test
    void compraRechazaCantidadNoPositivaYProductoNulo() {
        Long productoId = crearProducto();
        CompraDto compra = compra(productoId, 0);
        assertThrows(BusinessException.class, () -> compraService.registrarCompra(compra));
        assertEquals(20, stock(productoId));

        CompraDto sinProducto = new CompraDto();
        CompraDetalleDto detalle = new CompraDetalleDto();
        detalle.setCantidad(1);
        sinProducto.setDetalles(List.of(detalle));
        assertThrows(BusinessException.class, () -> compraService.registrarCompra(sinProducto));
        assertEquals(20, stock(productoId));
    }

    @Test
    void losDtosValidanSusDetalles() {
        VentaDto venta = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setCantidad(0);
        venta.setDetalles(List.of(detalle));

        Set<ConstraintViolation<VentaDto>> violaciones = validator.validate(venta);
        assertFalse(violaciones.isEmpty());
    }

    @Test
    void elNumeroManualSincronizaLaSecuencia() {
        Long productoId = crearProducto();
        VentaDto manual = venta(productoId, 1);
        manual.setNumeroFactura("001-001-0000005");
        assertEquals("001-001-0000005",
                ventaService.registrarVenta(manual).getNumeroFactura());

        VentaDto automatica = venta(productoId, 1);
        assertEquals("001-001-0000006",
                ventaService.registrarVenta(automatica).getNumeroFactura());
    }

    @Test
    void elFormularioDeVentaGuardaLosPagos() {
        Long productoId = crearProducto();
        String sufijo = String.valueOf(System.nanoTime());
        ClienteDto cliente = new ClienteDto();
        cliente.setNombre("Cliente POS " + sufijo);
        cliente.setRucDocumento("RUC-" + sufijo);
        cliente.setTelefono("0981-000000");
        cliente.setEmail("pos" + sufijo + "@email.com");
        Long clienteId = clienteService.save(cliente).getId();

        FormaPagoDto efectivo = formaPagoService.findAllActivas().stream()
                .filter(FormaPagoDto::isEsEfectivo)
                .findFirst()
                .orElseThrow();

        Map<String, Object> body = new HashMap<>();
        body.put("clienteId", String.valueOf(clienteId));
        body.put("condicion", "Contado");
        body.put("productoId", List.of(String.valueOf(productoId)));
        body.put("cantidad", List.of("1"));
        body.put("precioUnitario", List.of("100"));
        body.put("pagoFormaPagoId", List.of(String.valueOf(efectivo.getId())));
        body.put("pagoMonto", List.of("100"));
        body.put("pagoMontoRecibido", List.of("150"));
        body.put("pagoReferencia", List.of(""));

        Map<String, Object> resultado = ventaUiController.save(body, null);
        assertFalse(resultado.containsKey("error"));
        assertTrue(resultado.containsKey("mensaje"));

        VentaDto venta = ventaService.findAll().stream()
                .filter(v -> ("Cliente POS " + sufijo).equals(v.getClienteNombre()))
                .findFirst()
                .orElseThrow();
        VentaDto detalle = ventaService.findById(venta.getId()).orElseThrow();
        assertEquals(1, detalle.getPagos().size());
        assertEquals(0, new BigDecimal("50").compareTo(detalle.getPagos().get(0).getVuelto()));
    }

    private VentaDto venta(Long productoId, int cantidad) {
        VentaDto venta = new VentaDto();
        VentaDetalleDto detalle = new VentaDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        venta.setDetalles(List.of(detalle));
        FormaPagoDto efectivo = formaPagoService.findAllActivas().stream()
                .filter(FormaPagoDto::isEsEfectivo)
                .findFirst()
                .orElseThrow();
        VentaPagoDto pago = new VentaPagoDto();
        pago.setFormaPagoId(efectivo.getId());
        pago.setMonto(new BigDecimal("100").multiply(BigDecimal.valueOf(cantidad)));
        pago.setMontoRecibido(new BigDecimal("100").multiply(BigDecimal.valueOf(cantidad)));
        venta.setPagos(List.of(pago));
        return venta;
    }

    private CompraDto compra(Long productoId, int cantidad) {
        CompraDto compra = new CompraDto();
        CompraDetalleDto detalle = new CompraDetalleDto();
        detalle.setProductoId(productoId);
        detalle.setCantidad(cantidad);
        compra.setDetalles(List.of(detalle));
        return compra;
    }

    private int stock(Long productoId) {
        Producto producto = productoRepository.findById(productoId).orElseThrow();
        return producto.getStock();
    }
}
