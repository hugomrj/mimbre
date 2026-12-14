package com.app;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
