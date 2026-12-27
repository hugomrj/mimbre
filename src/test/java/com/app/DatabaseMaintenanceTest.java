package com.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMaintenanceTest {

    @TempDir
    Path temp;

    @Test
    void restauraUnBackupZipYGuardaCopiaDeLaBaseAnterior() throws Exception {
        Path data = temp.resolve("data");
        Path backups = temp.resolve("backups");
        Files.createDirectories(data);
        Files.createDirectories(backups);

        String url = "jdbc:h2:file:" + data.resolve("database") + ";DB_CLOSE_DELAY=0";
        Path backup = backups.resolve("database-20260101-120000.zip");
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE prueba (id INT, valor VARCHAR(20))");
            stmt.execute("INSERT INTO prueba VALUES (1, 'original')");
            stmt.execute("BACKUP TO '" + backup.toString().replace('\\', '/').replace("'", "''") + "'");
            stmt.execute("INSERT INTO prueba VALUES (2, 'cambio')");
        }

        Files.writeString(data.resolve(".restore-request"), backup.getFileName().toString(),
                StandardCharsets.UTF_8);
        DatabaseMaintenance.procesar(data, backups);

        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id, valor FROM prueba")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt("id"));
            assertEquals("original", rs.getString("valor"));
            assertFalse(rs.next(), "La restauración debe reemplazar los datos posteriores al backup");
        }

        assertFalse(Files.exists(data.resolve(".restore-request")));
        assertTrue(Files.exists(data.resolve(".initialized")));
        try (Stream<Path> archivos = Files.list(backups)) {
            assertTrue(archivos.anyMatch(p -> p.getFileName().toString()
                    .startsWith("database-pre-restauracion-")));
        }
    }

    @Test
    void restauraUnBackupMvDbAntiguoYGuardaCopiaPrevia() throws Exception {
        Path data = temp.resolve("data-legacy");
        Path backups = temp.resolve("backups-legacy");
        Files.createDirectories(data);
        Files.createDirectories(backups);

        String url = "jdbc:h2:file:" + data.resolve("database") + ";DB_CLOSE_DELAY=0";
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE prueba (id INT, valor VARCHAR(20))");
            stmt.execute("INSERT INTO prueba VALUES (1, 'original')");
        }
        Path backup = backups.resolve("database-20250101-120000.mv.db");
        Files.copy(data.resolve("database.mv.db"), backup);

        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO prueba VALUES (2, 'cambio')");
        }

        Files.writeString(data.resolve(".restore-request"), backup.getFileName().toString(),
                StandardCharsets.UTF_8);
        DatabaseMaintenance.procesar(data, backups);

        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id, valor FROM prueba")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt("id"));
            assertEquals("original", rs.getString("valor"));
            assertFalse(rs.next());
        }
        try (Stream<Path> archivos = Files.list(backups)) {
            assertTrue(archivos.anyMatch(p -> p.getFileName().toString()
                    .startsWith("database-pre-restauracion-")));
        }
        assertTrue(Files.exists(data.resolve(".initialized")));
    }

    @Test
    void borraLaBaseCuandoHayPedidoDeBorrado() throws Exception {
        Path data = temp.resolve("data-borrar");
        Path backups = temp.resolve("backups-borrar");
        Files.createDirectories(data);
        Files.createDirectories(backups);

        String url = "jdbc:h2:file:" + data.resolve("database") + ";DB_CLOSE_DELAY=0";
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE prueba (id INT)");
            stmt.execute("INSERT INTO prueba VALUES (1)");
        }
        assertTrue(Files.exists(data.resolve("database.mv.db")));

        Files.writeString(data.resolve(".delete-request"), "ahora", StandardCharsets.UTF_8);
        DatabaseMaintenance.procesar(data, backups);

        assertFalse(Files.exists(data.resolve("database.mv.db")));
        assertFalse(Files.exists(data.resolve(".delete-request")));
        assertTrue(Files.exists(data.resolve(".initialized")));
    }

    @Test
    void noCreaElMarcadorSiNoHayOperacionPendiente() throws Exception {
        Path data = temp.resolve("data-primera-vez");
        Path backups = temp.resolve("backups-primera-vez");
        Files.createDirectories(data);
        Files.createDirectories(backups);

        DatabaseMaintenance.procesar(data, backups);

        assertFalse(Files.exists(data.resolve(".initialized")),
                "Un arranque normal no debe impedir el seed de una instalación nueva");
    }
}
