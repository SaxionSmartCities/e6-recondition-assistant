package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * PostgreSQL tests: set TEST_POSTGRES_URL, TEST_POSTGRES_USER and TEST_POSTGRES_PASSWORD. The user
 * needs CREATEDB permission; each test creates and drops its own database.
 */
class ConfigurationPayloadPostgresTest {
    private PGSimpleDataSource source;
    private PGSimpleDataSource admin;
    private String database;

    @BeforeEach
    void setUp() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        admin = new PGSimpleDataSource();
        admin.setURL(url);
        admin.setUser(System.getenv("TEST_POSTGRES_USER"));
        admin.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
        database = "payload_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = admin.getConnection();
             var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + database);
        }
        source = new PGSimpleDataSource();
        source.setURL(url);
        source.setUser(System.getenv("TEST_POSTGRES_USER"));
        source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
        source.setDatabaseName(database);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (admin != null && database != null) {
            try (Connection connection = admin.getConnection();
                 var statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS " + database);
            }
        }
    }

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(source)
                .defaultSchema("public")
                .locations("classpath:db/migration")
                .load();
    }

    private void fixtures() throws SQLException {
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status,"
                + " record_version) VALUES (987654, 'test', 'Test', 'test.example', 'test', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, email, issuer, subject, status, organization_id)"
                + " VALUES (987654, 'user@test.example', 'issuer', 'subject', 'ACTIVE', 987654)");
    }

    private void sql(String query) throws SQLException {
        try (Connection connection = source.getConnection();
             var statement = connection.createStatement()) {
            statement.execute(query);
        }
    }

    private long insert(String checksum, boolean ignoreConflict) throws SQLException {
        String query =
                "INSERT INTO configuration_payload(payload, schema_version, checksum, record_version,"
                        + " created_at, created_by) VALUES ('{\"value\":1}', '1', ?, 0, now(), 987654)"
                        + (ignoreConflict ? " ON CONFLICT (checksum) DO NOTHING" : "");
        try (Connection connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement(query)) {
                statement.setString(1, checksum);
                statement.executeUpdate();
            }
            long id;
            try (var statement = connection.prepareStatement(
                    "SELECT id FROM configuration_payload WHERE checksum = ?")) {
                statement.setString(1, checksum);
                try (var result = statement.executeQuery()) {
                    assertTrue(result.next());
                    id = result.getLong(1);
                }
            }
            connection.commit();
            return id;
        }
    }

    @Test
    void freshSchemaMigratesAndGeneratesIndependentIds() throws Exception {
        assertTrue(flyway().migrate().migrationsExecuted > 0);
        assertEquals(0, flyway().migrate().migrationsExecuted);
        fixtures();
        long first = insert("first", false);
        long second = insert("second", false);
        assertNotEquals(first, second);
        try (Connection connection = source.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery(
                     "SELECT payload, schema_version, created_by FROM configuration_payload WHERE id = "
                             + first)) {
            assertTrue(result.next());
            assertEquals("{\"value\":1}", result.getString(1));
            assertEquals("1", result.getString(2));
            assertEquals(987654, result.getLong(3));
        }
    }

    @Test
    void checksumIsUniqueAndRequired() throws Exception {
        flyway().migrate();
        fixtures();
        insert("same", false);
        assertEquals("23505", assertThrows(SQLException.class, () -> insert("same", false)).getSQLState());
        assertEquals("23502", assertThrows(SQLException.class, () -> insert(null, false)).getSQLState());
    }

    @Test
    void concurrentIdenticalInsertsReturnTheSameSnapshot() throws Exception {
        flyway().migrate();
        fixtures();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentInsert(ready, start));
            var second = executor.submit(() -> concurrentInsert(ready, start));
            try {
                assertTrue(ready.await(20, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }
        try (Connection connection = source.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery(
                     "SELECT count(*) FROM configuration_payload WHERE checksum = 'concurrent'")) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }
    }

    private long concurrentInsert(CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(20, TimeUnit.SECONDS));
        return insert("concurrent", true);
    }

    @Test
    void persistedRowsRejectUpdatesAndDeletes() throws Exception {
        flyway().migrate();
        fixtures();
        long id = insert("immutable", false);
        for (String mutation : new String[]{
                "UPDATE configuration_payload SET payload = '{}' WHERE id = ",
                "UPDATE configuration_payload SET checksum = 'changed' WHERE id = ",
                "UPDATE configuration_payload SET schema_version = '2' WHERE id = ",
                "DELETE FROM configuration_payload WHERE id = "}) {
            SQLException error = assertThrows(SQLException.class, () -> sql(mutation + id));
            assertEquals("P0001", error.getSQLState());
        }
        try (Connection connection = source.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery(
                     "SELECT payload, schema_version, checksum FROM configuration_payload WHERE id = " + id)) {
            assertTrue(result.next());
            assertEquals("{\"value\":1}", result.getString(1));
            assertEquals("1", result.getString(2));
            assertEquals("immutable", result.getString(3));
        }
    }
}
