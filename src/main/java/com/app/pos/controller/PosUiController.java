package com.app.pos.controller;

import com.app.cliente.service.ClienteService;
import com.app.forma_pago.service.FormaPagoService;
import com.app.producto.service.ProductoService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.views.View;

import java.util.HashMap;
import java.util.Map;

@Controller("/ui/pos")
public class PosUiController {

    private final ClienteService clienteService;
    private final ProductoService productoService;
    private final FormaPagoService formaPagoService;

    public PosUiController(ClienteService clienteService,
                           ProductoService productoService,
                           FormaPagoService formaPagoService) {
        this.clienteService = clienteService;
        this.productoService = productoService;
        this.formaPagoService = formaPagoService;
    }

    @View("pos/index")
    @Get
    public Map<String, Object> index() {
        Map<String, Object> model = new HashMap<>();
        model.put("clientes", clienteService.findAll());
        model.put("productos", productoService.findAll());
        model.put("formasPago", formaPagoService.findAllActivas());
        return model;
    }
}
