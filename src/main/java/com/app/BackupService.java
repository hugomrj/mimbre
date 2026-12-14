package com.app;

import io.micronaut.context.annotation.Value;
import io.micronaut.data.connection.annotation.Connectable;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Crea respaldos consistentes de la base H2 con el comando BACKUP TO y borra
 * los respaldos vencidos. Los respaldos nuevos son archivos .zip; los .mv.db
 * antiguos se siguen listando y restaurando por compatibilidad.
 */
@Singleton
public class BackupService {

    private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final DataSource dataSource;
    private final boolean enabled;
    private final Path backupDir;
    private final int retentionDays;

    public BackupService(DataSource dataSource,
                         @Value("${app.backup.enabled:true}") boolean enabled,
                         @Value("${app.backup.dir:./backups}") String backupDir,
                         @Value("${app.backup.retention-days:30}") int retentionDays) {
        this.dataSource = dataSource;
        this.enabled = enabled;
        this.backupDir = Paths.get(backupDir);
        this.retentionDays = retentionDays;
    }

    @Connectable
    public void respaldarDiario() {
        if (existeBackupDeHoy()) {
            depurarDuplicadosDeHoy();
            return;
        }
        respaldar();
    }

    @Connectable
    public void respaldar() {
        if (!enabled) {
            return;
        }

        try {
            Files.createDirectories(backupDir);
        } catch (IOException e) {
            LOG.warn("No se pudo preparar la carpeta de backups: {}", e.getMessage());
            return;
        }

        Path destino = backupDir.resolve("database-" + LocalDateTime.now().format(STAMP) + ".zip");
        try {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                // BACKUP TO usa el mecanismo consistente de H2: no copia el
                // archivo abierto a mano, por lo que no se corrompe si hay escrituras.
                stmt.execute("BACKUP TO '" + rutaSql(destino) + "'");
            }
        } catch (SQLException e) {
            LOG.warn("No se pudo crear el backup de la base: {}", e.getMessage());
            try {
                Files.deleteIfExists(destino);
            } catch (IOException ignored) {
                // Deja el archivo parcial para diagnóstico si no se puede borrar.
            }
            return;
        }

        LOG.info("Backup de la base creado en {}", destino.toAbsolutePath());
        depurarDuplicadosDeHoy();
        try {
            borrarAntiguos();
        } catch (IOException e) {
            LOG.warn("No se pudieron depurar los backups vencidos: {}", e.getMessage());
        }
    }

    public List<BackupDto> listar() {
        if (!Files.isDirectory(backupDir)) {
            return List.of();
        }
        try (Stream<Path> archivos = Files.list(backupDir)) {
            return archivos
                    .filter(p -> p.getFileName().toString().startsWith("database-"))
                    .filter(BackupService::esBackup)
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .map(this::toDto)
                    .toList();
        } catch (IOException e) {
            LOG.warn("No se pudieron listar los backups: {}", e.getMessage());
            return List.of();
        }
    }

    public boolean prepararRestauracion(String archivo) {
        if (archivo == null || !archivo.startsWith("database-")
                || !(archivo.endsWith(".mv.db") || archivo.endsWith(".zip"))) {
            return false;
        }
        Path base = backupDir.toAbsolutePath().normalize();
        Path origen = backupDir.resolve(archivo).normalize();
        if (!origen.toAbsolutePath().normalize().startsWith(base) || !Files.isRegularFile(origen)) {
            return false;
        }
        try {
            Files.createDirectories(AppPaths.dataDir());
            Files.writeString(AppPaths.dataDir().resolve(".restore-request"), archivo, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            LOG.warn("No se pudo preparar la restauración: {}", e.getMessage());
            return false;
        }
    }

    public void prepararBorrado() throws IOException {
        Files.createDirectories(AppPaths.dataDir());
        Files.writeString(AppPaths.dataDir().resolve(".delete-request"),
                LocalDateTime.now().toString(), StandardCharsets.UTF_8);
    }

    private BackupDto toDto(Path archivo) {
        String nombre = archivo.getFileName().toString();
        LocalDateTime fecha = LocalDateTime.now();
        try {
            String sello = nombre.replace("database-", "");
            if (sello.endsWith(".mv.db")) {
                sello = sello.substring(0, sello.length() - ".mv.db".length());
            } else if (sello.endsWith(".zip")) {
                sello = sello.substring(0, sello.length() - ".zip".length());
            }
            fecha = LocalDateTime.parse(sello, STAMP);
        } catch (Exception ignored) {
            try {
                fecha = LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(Files.getLastModifiedTime(archivo).toMillis()),
                        ZoneId.systemDefault());
            } catch (IOException ignored2) {
                // deja la fecha actual
            }
        }
        String tamano;
        try {
            long bytes = Files.size(archivo);
            tamano = String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        } catch (IOException e) {
            tamano = "-";
        }
        return new BackupDto(nombre, fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), tamano);
    }

    private boolean existeBackupDeHoy() {
        return !backupsDeHoy().isEmpty();
    }

    private void depurarDuplicadosDeHoy() {
        List<Path> backups = new ArrayList<>(backupsDeHoy());
        if (backups.size() <= 1) {
            return;
        }
        // El nombre incluye la hora: el último es el más reciente.
        backups.sort((a, b) -> b.getFileName().toString().compareTo(a.getFileName().toString()));
        for (int i = 1; i < backups.size(); i++) {
            try {
                Files.deleteIfExists(backups.get(i));
                LOG.info("Backup duplicado del día eliminado: {}", backups.get(i).getFileName());
            } catch (IOException e) {
                LOG.warn("No se pudo eliminar el backup duplicado {}: {}",
                        backups.get(i).getFileName(), e.getMessage());
            }
        }
    }

    private List<Path> backupsDeHoy() {
        if (!Files.isDirectory(backupDir)) {
            return List.of();
        }
        String prefijo = "database-" + LocalDate.now().format(DAY) + "-";
        try (Stream<Path> archivos = Files.list(backupDir)) {
            return archivos
                    .filter(p -> p.getFileName().toString().startsWith(prefijo))
                    .filter(BackupService::esBackup)
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private void borrarAntiguos() throws IOException {
        if (retentionDays <= 0) {
            return;
        }
        long limite = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L;
        List<Path> vencidos;
        try (Stream<Path> archivos = Files.list(backupDir)) {
            vencidos = archivos
                    .filter(p -> p.getFileName().toString().startsWith("database-"))
                    .filter(BackupService::esBackup)
                    .filter(p -> {
                        try {
                            return Files.getLastModifiedTime(p).toMillis() < limite;
                        } catch (IOException e) {
                            return false;
                        }
                    })
                    .toList();
        }
        for (Path p : vencidos) {
            Files.deleteIfExists(p);
            LOG.info("Backup vencido eliminado: {}", p.getFileName());
        }
    }

    private static boolean esBackup(Path p) {
        String nombre = p.getFileName().toString();
        return nombre.endsWith(".mv.db") || nombre.endsWith(".zip");
    }

    private String rutaSql(Path destino) {
        return destino.toAbsolutePath().toString()
                .replace('\\', '/')
                .replace("'", "''");
    }
}
