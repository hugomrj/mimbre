package com.app.configuracion.controller;

import com.app.AppPaths;
import com.app.BackupDto;
import com.app.BackupService;
import com.app.exception.BusinessException;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Part;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.multipart.CompletedFileUpload;
import io.micronaut.http.server.types.files.SystemFile;
import io.micronaut.views.View;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller("/ui/configuracion")
public class ConfiguracionUiController {

    private final BackupService backupService;

    public ConfiguracionUiController(BackupService backupService) {
        this.backupService = backupService;
    }

    @View("configuracion/index")
    @Get
    public Map<String, Object> index() {
        return model(null, null);
    }

    @View("configuracion/index")
    @Post(uri = "/backup", consumes = MediaType.APPLICATION_FORM_URLENCODED)
    public Map<String, Object> crearBackup() {
        try {
            backupService.respaldar();
            return model("Backup creado correctamente.", null);
        } catch (Exception e) {
            return model(null, "No se pudo crear el backup: " + e.getMessage());
        }
    }

    @View("configuracion/index")
    @Post(uri = "/restaurar", consumes = MediaType.APPLICATION_FORM_URLENCODED)
    public Map<String, Object> restaurar(@Body Map<String, String> body) {
        String archivo = body.get("archivo");
        if (backupService.prepararRestauracion(archivo)) {
            return model("Restauración programada. Cerrá Mimbre por completo y volvé a abrirlo para aplicarla.", null);
        }
        return model(null, "No se pudo preparar la restauración del backup seleccionado.");
    }

    @Get(uri = "/backups/descargar")
    public HttpResponse<?> descargar(@QueryValue("archivo") String archivo) {
        Path backup = backupService.resolverBackup(archivo);
        if (backup == null) {
            return HttpResponse.notFound();
        }
        String nombre = backup.getFileName().toString();
        MediaType tipo = nombre.endsWith(".zip")
                ? MediaType.ZIP_TYPE : MediaType.APPLICATION_OCTET_STREAM_TYPE;
        SystemFile archivoDescarga = new SystemFile(backup.toFile(), tipo).attach(nombre);
        return HttpResponse.ok(archivoDescarga);
    }

    @View("configuracion/index")
    @Post(uri = "/restaurar-archivo", consumes = MediaType.MULTIPART_FORM_DATA)
    public Map<String, Object> restaurarArchivo(
            @Nullable @Part("archivo") CompletedFileUpload archivo) {
        if (archivo == null || archivo.getFilename() == null) {
            return model(null, "Seleccioná un archivo .zip o .mv.db para restaurar.");
        }
        try (InputStream contenido = archivo.getInputStream()) {
            String nombre = backupService.importar(
                    contenido, archivo.getFilename(), archivo.getSize());
            if (backupService.prepararRestauracion(nombre)) {
                return model("Backup importado como " + nombre
                        + ". Restauración programada: cerrá Mimbre por completo y volvé a abrirlo para aplicarla.", null);
            }
            return model(null, "El backup se importó, pero no se pudo programar la restauración.");
        } catch (BusinessException e) {
            return model(null, e.getMessage());
        } catch (IOException e) {
            return model(null, "No se pudo leer el archivo: " + e.getMessage());
        }
    }

    @View("configuracion/index")
    @Post(uri = "/borrar", consumes = MediaType.APPLICATION_FORM_URLENCODED)
    public Map<String, Object> borrar(@Body Map<String, String> body) {
        if (!"ELIMINAR".equals(body.get("confirmacion"))) {
            return model(null, "Escribí ELIMINAR para confirmar el borrado de la base.");
        }
        try {
            backupService.prepararBorrado();
            return model("Borrado programado. Cerrá Mimbre por completo y volvé a abrirlo para crear una base vacía.", null);
        } catch (IOException e) {
            return model(null, "No se pudo programar el borrado: " + e.getMessage());
        }
    }

    private Map<String, Object> model(String mensaje, String error) {
        List<BackupDto> backups = backupService.listar();
        Map<String, Object> model = new HashMap<>();
        model.put("backups", backups);
        model.put("dataPath", AppPaths.dataDir().toAbsolutePath().toString());
        model.put("restauracionPendiente", backupService.hayRestauracionPendiente());
        model.put("borradoPendiente", backupService.hayBorradoPendiente());
        model.put("archivoRestauracionPendiente", backupService.archivoRestauracionPendiente());
        if (mensaje != null) model.put("mensaje", mensaje);
        if (error != null) model.put("error", error);
        return model;
    }
}
