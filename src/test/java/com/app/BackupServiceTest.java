package com.app;

import com.app.exception.BusinessException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupServiceTest {

    @TempDir
    Path temp;

    @Test
    void generaUnBackupZipConsistente() throws Exception {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:file:" + temp.resolve("database").toAbsolutePath()
                .toString().replace('\\', '/') + ";DB_CLOSE_DELAY=0");
        config.setUsername("sa");
        config.setPassword("");

        Path backups = temp.resolve("backups");
        try (HikariDataSource dataSource = new HikariDataSource(config)) {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE prueba (id INT)");
                stmt.execute("INSERT INTO prueba VALUES (1)");
            }

            BackupService service = new BackupService(dataSource, true, backups.toString(), 30);
            service.respaldar();

            List<BackupDto> listado = service.listar();
            assertEquals(1, listado.size());
            assertTrue(listado.get(0).getArchivo().endsWith(".zip"));

            Path archivo = backups.resolve(listado.get(0).getArchivo());
            assertTrue(Files.isRegularFile(archivo));
            try (ZipFile zip = new ZipFile(archivo.toFile())) {
                assertTrue(zip.stream().anyMatch(e -> e.getName().endsWith(".mv.db")));
            }
        }
    }

    @Test
    void importaBackupsZipYMvDbYRechazaArchivosInvalidos() throws Exception {
        Path backups = temp.resolve("backups-import");
        Path origen = temp.resolve("origen");
        Files.createDirectories(origen);
        Path zip = temp.resolve("cliente.zip");
        String url = "jdbc:h2:file:" + origen.resolve("database").toAbsolutePath()
                .toString().replace('\\', '/') + ";DB_CLOSE_DELAY=0";
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE producto (id INT)");
            stmt.execute("CREATE TABLE producto_categoria (id INT)");
            stmt.execute("CREATE TABLE cliente (id INT)");
            stmt.execute("CREATE TABLE proveedor (id INT)");
            stmt.execute("CREATE TABLE venta (id INT)");
            stmt.execute("CREATE TABLE venta_detalle (id INT)");
            stmt.execute("CREATE TABLE compra (id INT)");
            stmt.execute("INSERT INTO producto VALUES (1)");
            stmt.execute("BACKUP TO '" + zip.toString().replace('\\', '/')
                    .replace("'", "''") + "'");
        }

        BackupService service = new BackupService(null, true, backups.toString(), 30);

        String importadoZip = service.importar(
                Files.newInputStream(zip), "backup-cliente.zip", Files.size(zip));
        assertTrue(importadoZip.startsWith("database-importada-"));
        assertTrue(importadoZip.endsWith(".zip"));
        assertTrue(Files.isRegularFile(backups.resolve(importadoZip)));

        Path mvdb = origen.resolve("database.mv.db");
        String importadoMvdb = service.importar(
                Files.newInputStream(mvdb), "database.mv.db", Files.size(mvdb));
        assertTrue(importadoMvdb.startsWith("database-importada-"));
        assertTrue(importadoMvdb.endsWith(".mv.db"));
        assertTrue(Files.isRegularFile(backups.resolve(importadoMvdb)));

        Path texto = temp.resolve("nota.txt");
        Files.writeString(texto, "no es un backup");
        assertThrows(BusinessException.class, () -> service.importar(
                Files.newInputStream(texto), "nota.txt", Files.size(texto)));

        Path zipInvalido = temp.resolve("invalido.zip");
        try (ZipOutputStream salida = new ZipOutputStream(Files.newOutputStream(zipInvalido))) {
            salida.putNextEntry(new ZipEntry("leeme.txt"));
            salida.write("no es una base".getBytes());
            salida.closeEntry();
        }
        assertThrows(BusinessException.class, () -> service.importar(
                Files.newInputStream(zipInvalido), "invalido.zip", Files.size(zipInvalido)));

        Path falso = temp.resolve("falso.mv.db");
        Files.writeString(falso, "esto no es H2");
        assertThrows(BusinessException.class, () -> service.importar(
                Files.newInputStream(falso), "falso.mv.db", Files.size(falso)));

        Path parcial = temp.resolve("parcial");
        String urlParcial = "jdbc:h2:file:" + parcial.toAbsolutePath()
                .toString().replace('\\', '/') + ";DB_CLOSE_DELAY=0";
        try (Connection conn = DriverManager.getConnection(urlParcial, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE producto (id INT)");
        }
        Path parcialMvdb = temp.resolve("parcial.mv.db");
        assertThrows(BusinessException.class, () -> service.importar(
                Files.newInputStream(parcialMvdb), "parcial.mv.db", Files.size(parcialMvdb)));
    }

    @Test
    void resuelveSoloBackupsDentroDeLaCarpeta() throws Exception {
        Path backups = temp.resolve("backups-seguro");
        Files.createDirectories(backups);
        Path valido = backups.resolve("database-20260101-120000.zip");
        Files.write(valido, new byte[]{1});
        Path fuera = temp.resolve("database-fuera.zip");
        Files.write(fuera, new byte[]{1});

        BackupService service = new BackupService(null, true, backups.toString(), 30);

        assertNotNull(service.resolverBackup("database-20260101-120000.zip"));
        assertEquals(valido.toAbsolutePath().normalize(),
                service.resolverBackup("database-20260101-120000.zip").toAbsolutePath().normalize());
        assertNull(service.resolverBackup("../database-fuera.zip"));
        assertNull(service.resolverBackup("otro.zip"));
        assertNull(service.resolverBackup("database-noexiste.zip"));
    }
}
