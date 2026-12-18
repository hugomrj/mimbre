package com.app.asistente.controller;

import com.app.asistente.dto.RespuestaAsistenteDto;
import com.app.asistente.service.AsistenteService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.QueryValue;

@Controller("/api/asistente")
public class AsistenteApiController {

    private final AsistenteService asistenteService;

    public AsistenteApiController(AsistenteService asistenteService) {
        this.asistenteService = asistenteService;
    }

    @Get("/consultar")
    public RespuestaAsistenteDto consultar(@QueryValue("q") String q) {
        return asistenteService.consultar(q);
    }
}
