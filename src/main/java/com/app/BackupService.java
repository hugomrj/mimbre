package com.app;

import com.app.exception.BusinessException;
import io.micronaut.context.annotation.Value;
import io.micronaut.data.connection.annotation.Connectable;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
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
    private static final Pattern SELLO_BACKUP = Pattern.compile("(\\d{8}-\\d{6})");
    private static final long MAX_IMPORT_BYTES = 200L * 1024L * 1024L;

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
                    .sorted((a, b) -> {
                        int porFecha = fechaBackup(b).compareTo(fechaBackup(a));
                        if (porFecha != 0) return porFecha;
                        return b.getFileName().toString().compareTo(a.getFileName().toString());
                    })
                    .map(this::toDto)
                    .toList();
        } catch (IOException e) {
            LOG.warn("No se pudieron listar los backups: {}", e.getMessage());
            return List.of();
        }
    }

    public boolean prepararRestauracion(String archivo) {
        Path origen = resolverBackup(archivo);
        if (origen == null) return false;
        try {
            Path data = AppPaths.dataDir();
            Files.createDirectories(data);
            asegurarInicializada(data);
            Files.deleteIfExists(data.resolve(".delete-request"));
            Files.writeString(data.resolve(".restore-request"),
                    origen.getFileName().toString(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            LOG.warn("No se pudo preparar la restauración: {}", e.getMessage());
            return false;
        }
    }

    public void prepararBorrado() throws IOException {
        Path data = AppPaths.dataDir();
        Files.createDirectories(data);
        asegurarInicializada(data);
        Files.deleteIfExists(data.resolve(".restore-request"));
        Files.writeString(data.resolve(".delete-request"),
                LocalDateTime.now().toString(), StandardCharsets.UTF_8);
    }

    /**
     * Resuelve un nombre de backup sólo si vive dentro de la carpeta de backups.
     * Se usa tanto para restaurar como para descargar.
     */
    public Path resolverBackup(String archivo) {
        if (archivo == null) return null;
        String nombre = archivo.trim();
        if (!esNombreBackupValido(nombre)) return null;

        Path base = backupDir.toAbsolutePath().normalize();
        Path origen = backupDir.resolve(nombre).normalize();
        if (!origen.toAbsolutePath().normalize().startsWith(base)) return null;
        if (!Files.isRegularFile(origen)) return null;
        return origen;
    }

    /**
     * Importa una base enviada desde otra instalación. Acepta un .zip con un
     * .mv.db dentro o un .mv.db directo, valida que sea una base H2 de Mimbre y
     * la guarda en la carpeta de backups para restaurarla en el próximo inicio.
     */
    public String importar(InputStream contenido, String nombreOriginal, long tamano) throws IOException {
        if (contenido == null) {
            throw new BusinessException("Seleccioná un archivo de backup.");
        }
        String extension = extensionImportable(nombreOriginal);
        if (extension == null) {
            throw new BusinessException("El archivo debe ser un backup .zip o una base .mv.db.");
        }
        if (tamano > MAX_IMPORT_BYTES) {
            throw new BusinessException("El archivo supera el tamaño máximo permitido (200 MB).");
        }

        Files.createDirectories(backupDir);
        Path temporal = null;
        Path extraido = null;
        try {
            temporal = Files.createTempFile(backupDir, "import-", extension);
            copiarConLimite(contenido, temporal, MAX_IMPORT_BYTES);
            if (Files.size(temporal) == 0) {
                throw new BusinessException("El archivo está vacío.");
            }

            Path baseAValidar = temporal;
            if (".zip".equals(extension)) {
                extraido = Files.createTempFile(backupDir, "import-db-", ".mv.db");
                extraerMvDb(temporal, extraido);
                baseAValidar = extraido;
            }

            if (!esBaseMimbre(baseAValidar)) {
                throw new BusinessException(
                        "El archivo no parece una base de datos de Mimbre. Elegí un backup .zip o un database.mv.db válido.");
            }

            String sello = LocalDateTime.now().format(STAMP);
            String nombre = "database-importada-" + sello + extension;
            Path destino = backupDir.resolve(nombre);
            int sufijo = 1;
            while (Files.exists(destino)) {
                nombre = "database-importada-" + sello + "-" + sufijo + extension;
                destino = backupDir.resolve(nombre);
                sufijo++;
            }
            Files.move(temporal, destino);
            temporal = null;
            LOG.info("Base importada desde {} como {}", nombreOriginal, nombre);
            return nombre;
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException("No se pudo importar el archivo: " + e.getMessage(), e);
        } finally {
            try {
                if (temporal != null) Files.deleteIfExists(temporal);
                if (extraido != null) Files.deleteIfExists(extraido);
            } catch (IOException ignored) {
                // El archivo temporal no debe tapar el error original.
            }
        }
    }

    public boolean hayRestauracionPendiente() {
        return Files.isRegularFile(AppPaths.dataDir().resolve(".restore-request"));
    }

    public boolean hayBorradoPendiente() {
        return Files.isRegularFile(AppPaths.dataDir().resolve(".delete-request"));
    }

    public String archivoRestauracionPendiente() {
        Path marker = AppPaths.dataDir().resolve(".restore-request");
        if (!Files.isRegularFile(marker)) return null;
        try {
            return Files.readString(marker, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return null;
        }
    }

    private static String extensionImportable(String nombreOriginal) {
        if (nombreOriginal == null) return null;
        String nombre = nombreOriginal.replace('\\', '/');
        nombre = nombre.substring(nombre.lastIndexOf('/') + 1).trim().toLowerCase(Locale.ROOT);
        if (nombre.endsWith(".mv.db")) return ".mv.db";
        if (nombre.endsWith(".zip")) return ".zip";
        return null;
    }

    private static void copiarConLimite(InputStream entrada, Path destino, long maximo)
            throws IOException {
        try (OutputStream salida = Files.newOutputStream(destino)) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int leidos;
            while ((leidos = entrada.read(buffer)) != -1) {
                total += leidos;
                if (total > maximo) {
                    throw new BusinessException("El archivo supera el tamaño máximo permitido (200 MB).");
                }
                salida.write(buffer, 0, leidos);
            }
        }
    }

    private static void extraerMvDb(Path zip, Path destino) throws IOException {
        try (ZipFile archivoZip = new ZipFile(zip.toFile())) {
            Enumeration<? extends ZipEntry> entradas = archivoZip.entries();
            while (entradas.hasMoreElements()) {
                ZipEntry entrada = entradas.nextElement();
                if (!entrada.isDirectory()
                        && entrada.getName().toLowerCase(Locale.ROOT).endsWith(".mv.db")) {
                    try (InputStream contenido = archivoZip.getInputStream(entrada)) {
                        copiarConLimite(contenido, destino, MAX_IMPORT_BYTES);
                    }
                    return;
                }
            }
        } catch (ZipException e) {
            throw new BusinessException("El .zip no es válido o está dañado.");
        }
        throw new BusinessException("El .zip no contiene un archivo .mv.db.");
    }

    private static boolean esBaseMimbre(Path archivo) {
        String ruta = archivo.toAbsolutePath().toString();
        if (ruta.toLowerCase(Locale.ROOT).endsWith(".mv.db")) {
            ruta = ruta.substring(0, ruta.length() - ".mv.db".length());
        }
        String url = "jdbc:h2:file:" + ruta.replace('\\', '/')
                + ";IFEXISTS=TRUE;ACCESS_MODE_DATA=r";
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT COUNT(DISTINCT LOWER(TABLE_NAME)) FROM INFORMATION_SCHEMA.TABLES "
                             + "WHERE LOWER(TABLE_NAME) IN ('producto', 'producto_categoria', "
                             + "'cliente', 'proveedor', 'venta', 'venta_detalle', 'compra')")) {
            return rs.next() && rs.getInt(1) == 7;
        } catch (SQLException e) {
            return false;
        }
    }

    private static void asegurarInicializada(Path data) throws IOException {
        Path marker = data.resolve(".initialized");
        if (!Files.exists(marker)) {
            Files.createFile(marker);
        }
    }

    private static boolean esNombreBackupValido(String nombre) {
        return nombre.startsWith("database-")
                && (nombre.endsWith(".mv.db") || nombre.endsWith(".zip"))
                && nombre.indexOf('/') < 0
                && nombre.indexOf('\\') < 0
                && !nombre.contains("..");
    }

    private BackupDto toDto(Path archivo) {
        String nombre = archivo.getFileName().toString();
        LocalDateTime fecha = fechaBackup(archivo);
        String tamano;
        try {
            long bytes = Files.size(archivo);
            tamano = String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        } catch (IOException e) {
            tamano = "-";
        }
        return new BackupDto(nombre, fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), tamano);
    }

    private LocalDateTime fechaBackup(Path archivo) {
        Matcher matcher = SELLO_BACKUP.matcher(archivo.getFileName().toString());
        if (matcher.find()) {
            try {
                return LocalDateTime.parse(matcher.group(1), STAMP);
            } catch (Exception ignored) {
                // Si el nombre no trae una fecha válida, se usa la fecha del archivo.
            }
        }
        try {
            return LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(Files.getLastModifiedTime(archivo).toMillis()),
                    ZoneId.systemDefault());
        } catch (IOException e) {
            return LocalDateTime.now();
        }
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
