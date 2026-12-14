package com.app.alerta.controller;

import com.app.alerta.service.AlertaService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.views.View;

import java.util.Map;

@Controller("/ui/alertas")
public class AlertaUiController {

    private final AlertaService alertaService;

    public AlertaUiController(AlertaService alertaService) {
        this.alertaService = alertaService;
    }

    @View("alertas/index")
    @Get
    public Map<String, Object> index() {
        return Map.of("alertas", alertaService.obtenerAlertas());
    }
}
