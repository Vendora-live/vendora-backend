package com.vendora.integration;

import com.vendora.VendoraBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.Map;

import static com.vendora.integration.BaseIntegrationTest.POSTGRES;
import static com.vendora.integration.BaseIntegrationTest.REDIS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Flyway on a fresh database, and on an existing database that already has the baseline
 * schema but no flyway_schema_history (the local dev / production situation).
 * Each scenario gets its own database inside the shared Postgres container and boots the
 * full application with ddl-auto=validate, so a migration/entity mismatch fails here.
 */
class FlywayMigrationIntegrationTest {

    @Test
    void freshDatabase_runsBaselineMigration() {
        String db = createDatabase("flyway_fresh");

        bootAndClose(db);

        List<Map<String, Object>> history = history(db);
        assertEquals("1", history.get(0).get("version"));
        assertEquals("SQL", history.get(0).get("type"));
        assertEquals(true, history.get(0).get("success"));
        assertEquals("2", history.get(1).get("version"));
        assertEquals(true, history.get(1).get("success"));
        assertEquals("3", history.get(2).get("version"));
        assertEquals(true, history.get(2).get("success"));
        assertEquals("4", history.get(3).get("version"));
        assertEquals(true, history.get(3).get("success"));
        assertUserNameColumns(db);
        assertRecoveryCodesTable(db);
        assertEventPublicationTable(db);
    }

    @Test
    void existingDatabaseWithoutHistory_isBaselinedAtV1() {
        String db = createDatabase("flyway_existing");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__baseline.sql"))
                .execute(dataSource(db));

        bootAndClose(db);

        List<Map<String, Object>> history = history(db);
        Map<String, Object> v1 = history.stream()
                .filter(r -> "1".equals(r.get("version"))).findFirst().orElseThrow();
        assertEquals("BASELINE", v1.get("type"));
        assertTrue((Boolean) v1.get("success"));
        Map<String, Object> v2 = history.stream()
                .filter(r -> "2".equals(r.get("version"))).findFirst().orElseThrow();
        assertEquals("SQL", v2.get("type"));
        Map<String, Object> v3 = history.stream()
                .filter(r -> "3".equals(r.get("version"))).findFirst().orElseThrow();
        assertEquals("SQL", v3.get("type"));
        Map<String, Object> v4 = history.stream()
                .filter(r -> "4".equals(r.get("version"))).findFirst().orElseThrow();
        assertEquals("SQL", v4.get("type"));
        assertUserNameColumns(db);
        assertRecoveryCodesTable(db);
        assertEventPublicationTable(db);
    }

    @Test
    void stockMigration_fixesNegativeStockAndRejectsNewNegatives() {
        String db = createDatabase("flyway_stock");
        DriverManagerDataSource ds = dataSource(db);
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__baseline.sql")).execute(ds);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.update("INSERT INTO users (id, email, is_active) VALUES (1, 's@t.com', true)");
        jdbc.update("INSERT INTO stores (id, owner_id, name) VALUES (1, 1, 's')");
        jdbc.update("INSERT INTO products (id, store_id, name, sku, stock_quantity) VALUES (1, 1, 'neg', 'A', -5)");
        jdbc.update("INSERT INTO products (id, store_id, name, sku, stock_quantity) VALUES (2, 1, 'ok', 'B', 7)");
        jdbc.update("INSERT INTO products (id, store_id, name, sku, stock_quantity) VALUES (3, 1, 'null', 'C', NULL)");

        bootAndClose(db);

        assertEquals(0, jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = 1", Integer.class));
        assertEquals(7, jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = 2", Integer.class));
        assertNull(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = 3", Integer.class));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("UPDATE products SET stock_quantity = -1 WHERE id = 2"));
    }

    private static void assertRecoveryCodesTable(String db) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource(db));
        List<String> columns = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'recovery_codes'", String.class);
        assertTrue(columns.containsAll(List.of("id", "user_id", "code_hash", "used_at", "created_at")), columns.toString());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE tablename = 'recovery_codes' AND indexname = 'idx_recovery_codes_user_id'",
                Integer.class));
    }

    /** The outbox table Spring Modulith reads and writes; Flyway owns it, the library must not create it. */
    private static void assertEventPublicationTable(String db) {
        List<String> columns = new JdbcTemplate(dataSource(db)).queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'event_publication'", String.class);
        assertEquals(java.util.Set.of("id", "listener_id", "event_type", "serialized_event", "publication_date",
                "completion_date"), java.util.Set.copyOf(columns));
        assertTrue(history(db).stream().anyMatch(r -> "6".equals(r.get("version")) && Boolean.TRUE.equals(r.get("success"))));
    }

    private static void assertUserNameColumns(String db) {
        List<String> columns = new JdbcTemplate(dataSource(db)).queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'users' "
                        + "AND column_name IN ('first_name', 'last_name')", String.class);
        assertEquals(2, columns.size());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static String createDatabase(String prefix) {
        String name = prefix + "_" + BaseIntegrationTest.uid();
        new JdbcTemplate(dataSource("postgres")).execute("CREATE DATABASE " + name);
        return name;
    }

    private static DriverManagerDataSource dataSource(String db) {
        return new DriverManagerDataSource(jdbcUrl(db), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String jdbcUrl(String db) {
        return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + db;
    }

    private static List<Map<String, Object>> history(String db) {
        return new JdbcTemplate(dataSource(db)).queryForList(
                "SELECT version, type, success FROM flyway_schema_history ORDER BY installed_rank");
    }

    private static void bootAndClose(String db) {
        SpringApplication app = new SpringApplication(VendoraBackendApplication.class);
        app.setAdditionalProfiles("integration-test");
        String[] args = {
                "--server.port=0",
                "--spring.datasource.url=" + jdbcUrl(db),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.data.redis.host=" + REDIS.getHost(),
                "--spring.data.redis.port=" + REDIS.getMappedPort(6379)};
        try (ConfigurableApplicationContext ctx = app.run(args)) {
            assertTrue(ctx.isRunning());
        }
    }
}
