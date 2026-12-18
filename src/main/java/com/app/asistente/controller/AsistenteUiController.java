package com.app.asistente.controller;

import com.app.asistente.service.AsistenteService;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.views.View;

import java.util.Map;

@Controller("/ui/asistente")
public class AsistenteUiController {

    private final AsistenteService asistenteService;

    public AsistenteUiController(AsistenteService asistenteService) {
        this.asistenteService = asistenteService;
    }

    @View("asistente/index")
    @Get
    public Map<String, Object> index() {
        return Map.of("sugerencias", asistenteService.sugerencias());
    }
}
