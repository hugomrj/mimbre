package com.app;

import io.micronaut.context.ApplicationContext;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cierre ordenado solicitado desde la interfaz. Cierra primero el contexto
 * (Hikari/H2 incluidos) y recién después termina el proceso de la bandeja.
 */
@Controller("/api/app")
public class AppLifecycleController {

    private static final AtomicBoolean CERRANDO = new AtomicBoolean(false);

    private final ApplicationContext context;

    public AppLifecycleController(ApplicationContext context) {
        this.context = context;
    }

    @Post("/cerrar")
    public HttpResponse<Map<String, String>> cerrar() {
        if (CERRANDO.compareAndSet(false, true)) {
            Thread hilo = new Thread(() -> {
                try {
                    Thread.sleep(300);
                    context.close();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    System.exit(0);
                }
            }, "mimbre-cierre-ui");
            hilo.setDaemon(false);
            hilo.start();
        }
        return HttpResponse.ok(Map.of("mensaje", "Mimbre se está cerrando."));
    }
}
