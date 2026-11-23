package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class DeviceSeedPostgresTest {
    @Test
    void insertsCatalogAndAdvancesSequence() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        String schema = "device_seed_" + UUID.randomUUID().toString().replace("-", "");
        String migration;
        try (var input = getClass().getResourceAsStream("/db/migration/V002__seed_devices.sql")) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (var connection = DriverManager.getConnection(
                url, System.getenv("TEST_POSTGRES_USER"), System.getenv("TEST_POSTGRES_PASSWORD"));
             var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            try {
                statement.execute("SET search_path TO " + schema);
                statement.execute("CREATE TABLE device_family (standard boolean, id bigint PRIMARY KEY,"
                        + " display_name text, weee_10 text, weee_6 text, explanation text)");
                statement.execute("CREATE TABLE device_type (device_family bigint REFERENCES device_family(id),"
                        + " id bigint PRIMARY KEY, display_name text, service_hub_urn text)");
                statement.execute("CREATE SEQUENCE device_type_id_seq START 50");
                statement.execute(migration.replace("public.", schema + "."));
                try (var result = statement.executeQuery(
                        "SELECT (SELECT count(*) FROM device_family), (SELECT count(*) FROM device_type),"
                                + " (SELECT count(*) FROM device_family WHERE explanation IS NULL),"
                                + " (SELECT display_name FROM device_type WHERE id = 164),"
                                + " nextval('device_type_id_seq')")) {
                    assertTrue(result.next());
                    assertEquals(54, result.getInt(1));
                    assertEquals(302, result.getInt(2));
                    assertEquals(7, result.getInt(3));
                    assertEquals("Vacuum cleaner", result.getString(4));
                    assertEquals(352, result.getLong(5));
                }
            } finally {
                statement.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}