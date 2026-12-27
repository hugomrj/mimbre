package com.app;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Aplica operaciones pendientes de restauración o borrado antes de abrir H2.
 * Se ejecuta al iniciar, cuando todavía no hay conexiones a la base.
 */
public final class DatabaseMaintenance {

    private DatabaseMaintenance() {
    }

    public static void procesar() {
        procesar(AppPaths.dataDir(), AppPaths.backupsDir());
    }

    static void procesar(Path data, Path backups) {
        try {
            Files.createDirectories(data);
            // La restauración manda si por algún motivo quedaron los dos pedidos:
            // nunca borramos la base para después intentar restaurarla.
            Path restaurar = data.resolve(".restore-request");
            Path borrar = data.resolve(".delete-request");
            boolean teniaSolicitud = Files.exists(restaurar) || Files.exists(borrar);
            if (!Files.exists(restaurar) && Files.exists(borrar)) {
                Files.deleteIfExists(data.resolve("database.mv.db"));
                Files.deleteIfExists(data.resolve("database.trace.db"));
                Files.deleteIfExists(data.resolve("database.lock.db"));
                Files.deleteIfExists(borrar);
                System.out.println("Base de datos eliminada. Se creará una base vacía al iniciar.");
            } else if (Files.exists(borrar)) {
                Files.deleteIfExists(borrar);
            }

            if (Files.exists(restaurar)) {
                String archivo = Files.readString(restaurar, StandardCharsets.UTF_8).trim();
                Path origen = backups.resolve(archivo).normalize();
                Path backupsAbs = backups.toAbsolutePath().normalize();
                boolean nombreValido = archivo.startsWith("database-")
                        && (archivo.endsWith(".mv.db") || archivo.endsWith(".zip"));
                if (nombreValido
                        && origen.toAbsolutePath().normalize().startsWith(backupsAbs)
                        && Files.isRegularFile(origen)) {
                    Files.deleteIfExists(data.resolve("database.lock.db"));
                    Files.deleteIfExists(data.resolve("database.trace.db"));

                    Path database = data.resolve("database.mv.db");
                    Path seguridad = respaldarBaseActual(data, backups);
                    try {
                        if (archivo.endsWith(".zip")) {
                            restaurarZip(origen, database, data);
                        } else {
                            Files.copy(origen, database, StandardCopyOption.REPLACE_EXISTING);
                        }
                        System.out.println("Base restaurada desde " + archivo
                                + (seguridad != null
                                ? ". Copia de la base anterior: " + seguridad.getFileName() : ""));
                    } catch (IOException e) {
                        System.err.println("No se pudo restaurar " + archivo + ": " + e.getMessage());
                        if (seguridad != null) {
                            Files.copy(seguridad, database, StandardCopyOption.REPLACE_EXISTING);
                            System.err.println("Se mantuvo la base anterior; copia previa: "
                                    + seguridad.getFileName());
                        } else {
                            throw e;
                        }
                    }
                } else {
                    System.err.println("No se pudo restaurar el backup solicitado: " + archivo);
                }
                Files.deleteIfExists(restaurar);
            }
            // Si se restauró una base de otra instalación o se borró la actual,
            // Mimbre no debe volver a cargar los datos demo encima. En un arranque
            // normal no se toca el marcador: una instalación nueva debe sembrar.
            if (teniaSolicitud) {
                asegurarInicializada(data);
            }
        } catch (IOException e) {
            System.err.println("No se pudieron aplicar las tareas de mantenimiento: " + e.getMessage());
        }
    }

    private static void asegurarInicializada(Path data) throws IOException {
        Path marker = data.resolve(".initialized");
        if (!Files.exists(marker)) {
            Files.createFile(marker);
        }
    }

    /**
     * Antes de reemplazar la base se guarda una copia del archivo actual. La
     * aplicacion todavia no abrio H2 en este punto, asi que copiar el archivo
     * es seguro. El nombre no coincide con el prefijo de los backups diarios,
     * por lo que no lo elimina la depuracion de duplicados.
     */
    private static Path respaldarBaseActual(Path data, Path backups) throws IOException {
        Path actual = data.resolve("database.mv.db");
        if (!Files.isRegularFile(actual)) {
            return null;
        }
        Files.createDirectories(backups);
        Path destino = backups.resolve("database-pre-restauracion-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))
                + ".mv.db");
        Files.copy(actual, destino, StandardCopyOption.REPLACE_EXISTING);
        return destino;
    }

    private static void restaurarZip(Path zip, Path database, Path data) throws IOException {
        Path temporal = data.resolve("database.restore.tmp");
        try (ZipInputStream entrada = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = entrada.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().endsWith(".mv.db")) {
                    Files.copy(entrada, temporal, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temporal, database, StandardCopyOption.REPLACE_EXISTING);
                    return;
                }
            }
            throw new IOException("El backup no contiene un archivo .mv.db");
        } finally {
            Files.deleteIfExists(temporal);
        }
    }
}
