package com.app.alerta.controller;

import com.app.alerta.dto.AlertasDto;
import com.app.alerta.service.AlertaService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;

@Controller("/api/alertas")
public class AlertaApiController {

    private final AlertaService alertaService;

    public AlertaApiController(AlertaService alertaService) {
        this.alertaService = alertaService;
    }

    @Get
    public AlertasDto getAlertas() {
        return alertaService.obtenerAlertas();
    }
}
