package com.app.venta.controller;

import com.app.cliente.service.ClienteService;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.service.ProductoService;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.dto.VentaPagoDto;
import com.app.utils.FormatoNumero;
import com.app.venta.service.VentaService;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.*;
import io.micronaut.views.View;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller("/ui/ventas")
public class VentaUiController {

    private static final Logger LOG = LoggerFactory.getLogger(VentaUiController.class);

    private final VentaService ventaService;
    private final ClienteService clienteService;
    private final ProductoService productoService;
    private final FormaPagoService formaPagoService;

    public VentaUiController(VentaService ventaService,
                             ClienteService clienteService,
                             ProductoService productoService,
                             FormaPagoService formaPagoService) {
        this.ventaService = ventaService;
        this.clienteService = clienteService;
        this.productoService = productoService;
        this.formaPagoService = formaPagoService;
    }

    @View("venta/table")
    @Get("/list{?estado,q}")
    public Map<String, Object> list(@Nullable String estado, @Nullable String q) {
        List<VentaDto> ventas = ventaService.findAll();
        if (estado != null && !estado.trim().isEmpty() && !"TODAS".equalsIgnoreCase(estado)) {
            ventas = ventas.stream()
                    .filter(v -> estado.equalsIgnoreCase(v.getEstado()))
                    .collect(Collectors.toList());
        }
        if (q != null && !q.trim().isEmpty()) {
            String texto = q.trim().toLowerCase();
            ventas = ventas.stream().filter(v ->
                    (v.getNumeroFactura() != null && v.getNumeroFactura().toLowerCase().contains(texto))
                    || (v.getClienteNombre() != null && v.getClienteNombre().toLowerCase().contains(texto))
                    || (v.getEstado() != null && v.getEstado().toLowerCase().contains(texto))
            ).toList();
        }
        return Map.of("ventas", ventas,
                "estadoFiltro", estado != null ? estado.toUpperCase() : "TODAS",
                "q", q != null ? q : "");
    }

    @Get("/exportar{?estado,q}")
    public HttpResponse<byte[]> exportar(@Nullable String estado, @Nullable String q) {
        List<VentaDto> ventas = ventaService.findAll();
        if (estado != null && !estado.trim().isEmpty() && !"TODAS".equalsIgnoreCase(estado)) {
            ventas = ventas.stream()
                    .filter(v -> estado.equalsIgnoreCase(v.getEstado()))
                    .collect(Collectors.toList());
        }
        if (q != null && !q.trim().isEmpty()) {
            String texto = q.trim().toLowerCase();
            ventas = ventas.stream().filter(v ->
                    (v.getNumeroFactura() != null && v.getNumeroFactura().toLowerCase().contains(texto))
                    || (v.getClienteNombre() != null && v.getClienteNombre().toLowerCase().contains(texto))
                    || (v.getEstado() != null && v.getEstado().toLowerCase().contains(texto))
            ).toList();
        }

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("N° Factura;Fecha;Cliente;Condición;Total;Estado\r\n");
        for (VentaDto v : ventas) {
            csv.append(quote(v.getNumeroFactura())).append(';')
                    .append(v.getFecha() != null ? v.getFecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : "").append(';')
                    .append(quote(v.getClienteNombre())).append(';')
                    .append(quote(v.getCondicion())).append(';')
                    .append(FormatoNumero.miles(v.getMontoTotal())).append(';')
                    .append(quote(v.getEstado())).append("\r\n");
        }

        String nombre = "ventas-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".csv";
        return HttpResponse.ok(csv.toString().getBytes(StandardCharsets.UTF_8))
                .contentType(MediaType.of("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"");
    }

    private String quote(String valor) {
        if (valor == null) return "";
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    @View("venta/form")
    @Get("/form")
    public Map<String, Object> form() {
        Map<String, Object> model = new HashMap<>();
        model.put("clientes", clienteService.findAll());
        model.put("productos", productoService.findAll());
        model.put("formasPago", formaPagoService.findAllActivas());
        return model;
    }

    @View("venta/detalle")
    @Get("/detalle{?id}")
    public Map<String, Object> detalle(@Nullable Long id) {
        if (id != null) {
            return ventaService.findById(id)
                    .map(venta -> Map.<String, Object>of("venta", venta))
                    .orElseGet(Map::of);
        }
        return Map.of();
    }

    @View("venta/reporte")
    @Get("/reporte/{id}")
    public Map<String, Object> reporte(@PathVariable Long id) {
        return ventaService.findById(id)
                .map(venta -> Map.<String, Object>of("venta", venta))
                .orElseGet(Map::of);
    }

    @View("venta/table")
    @Post(uri = "/save", consumes = MediaType.APPLICATION_FORM_URLENCODED)
    public Map<String, Object> save(@Nullable @Body Map<String, Object> body, HttpRequest<?> request) {


        if (body == null || body.isEmpty()) {
            LOG.warn("Cuerpo de la petición recibido es NULO o VACÍO.");
            return Map.of("ventas", ventaService.findAll(), "error", "No se recibieron datos de la venta.");
        }



        VentaDto ventaDto = new VentaDto();
        
        Object clienteIdObj = body.get("clienteId");


        if (clienteIdObj != null && !clienteIdObj.toString().trim().isEmpty()) {
            try {
                ventaDto.setClienteId(Long.parseLong(clienteIdObj.toString().trim()));
            } catch (NumberFormatException e) {
                LOG.error("Error al parsear clienteId: {}", clienteIdObj, e);
                return Map.of("ventas", ventaService.findAll(), "error", "Identificador de cliente no válido.");
            }
        } else {
            LOG.warn("Falta el clienteId en la petición. No se guardará la venta.");
            return Map.of("ventas", ventaService.findAll(), "error", "Debe seleccionar un cliente válido.");
        }
        
        Object condicionObj = body.get("condicion");
        String condicion = condicionObj != null ? condicionObj.toString().trim() : "Contado";
        ventaDto.setCondicion(condicion);


        List<String> prodIds = getAsList(body.get("productoId"));
        List<String> cantidades = getAsList(body.get("cantidad"));
        List<String> precios = getAsList(body.get("precioUnitario"));



        List<VentaDetalleDto> detalles = new ArrayList<>();
        for (int i = 0; i < prodIds.size(); i++) {
            String pIdStr = prodIds.get(i);
            if (pIdStr == null || pIdStr.trim().isEmpty()) continue;
            
            VentaDetalleDto d = new VentaDetalleDto();
            d.setProductoId(Long.parseLong(pIdStr.trim()));
            
            int qty = 1;
            if (i < cantidades.size() && cantidades.get(i) != null && !cantidades.get(i).trim().isEmpty()) {
                qty = Integer.parseInt(cantidades.get(i).trim());
            }
            d.setCantidad(qty);

            if (i < precios.size() && precios.get(i) != null && !precios.get(i).trim().isEmpty()) {
                d.setPrecioUnitario(new BigDecimal(precios.get(i).trim()));
            }

            detalles.add(d);

        }

        ventaDto.setDetalles(detalles);

        try {
            ventaDto.setPagos(parsePagos(body));
        } catch (Exception e) {
            LOG.error("Error al parsear los pagos de la venta: {}", e.getMessage(), e);
            return Map.of("ventas", ventaService.findAll(), "error",
                    "Los datos de pago no son válidos.");
        }

        try {
            VentaDto ventaGuardada = ventaService.registrarVenta(ventaDto);
            return Map.of("ventas", ventaService.findAll(), "mensaje", "Venta Factura " + ventaGuardada.getNumeroFactura() + " registrada con éxito.");
        } catch (Exception e) {
            LOG.error("Error al registrar la venta en el servicio: {}", e.getMessage(), e);
            return Map.of("ventas", ventaService.findAll(), "error", e.getMessage() != null ? e.getMessage() : "Error al registrar la venta.");
        }
    }

    private List<String> getAsList(Object val) {
        if (val == null) {
            return new ArrayList<>();
        }
        if (val instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                if (item != null) result.add(item.toString());
            }
            return result;
        }
        if (val instanceof Object[] arr) {
            List<String> result = new ArrayList<>();
            for (Object item : arr) {
                if (item != null) result.add(item.toString());
            }
            return result;
        }
        return new ArrayList<>(List.of(val.toString()));
    }

    private List<VentaPagoDto> parsePagos(Map<String, Object> body) {
        List<String> formaIds = getAsList(body.get("pagoFormaPagoId"));
        List<String> montos = getAsList(body.get("pagoMonto"));
        List<String> recibidos = getAsList(body.get("pagoMontoRecibido"));
        List<String> referencias = getAsList(body.get("pagoReferencia"));

        List<VentaPagoDto> pagos = new ArrayList<>();
        for (int i = 0; i < formaIds.size(); i++) {
            String formaIdStr = formaIds.get(i);
            if (formaIdStr == null || formaIdStr.trim().isEmpty()) {
                continue;
            }
            VentaPagoDto pago = new VentaPagoDto();
            pago.setFormaPagoId(Long.parseLong(formaIdStr.trim()));

            String monto = i < montos.size() ? montos.get(i) : null;
            if (monto != null && !monto.trim().isEmpty()) {
                pago.setMonto(new BigDecimal(monto.trim()));
            }

            String recibido = i < recibidos.size() ? recibidos.get(i) : null;
            if (recibido != null && !recibido.trim().isEmpty()) {
                pago.setMontoRecibido(new BigDecimal(recibido.trim()));
            }

            String referencia = i < referencias.size() ? referencias.get(i) : null;
            if (referencia != null && !referencia.trim().isEmpty()) {
                pago.setReferencia(referencia.trim());
            }
            pagos.add(pago);
        }
        return pagos;
    }

    @View("venta/table")
    @Post(uri = "/anular/{id}", consumes = MediaType.ALL)
    public Map<String, Object> anular(@PathVariable Long id) {

        boolean anulado = ventaService.anular(id);
        if (anulado) {
            return Map.of("ventas", ventaService.findAll(), "mensaje", "Venta anulada correctamente.");
        } else {
            return Map.of("ventas", ventaService.findAll(), "error", "No se pudo anular la venta.");
        }
    }
}
