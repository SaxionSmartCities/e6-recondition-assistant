package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.SQLException;
import java.util.Arrays;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class FullMigrationPostgresTest {
  @Test
  void originalChainCreatesSeededAndConstrainedSchema() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var flyway = Flyway.configure().dataSource(database.source()).load();
      flyway.migrate();
      assertEquals(
          java.util.List.of("000", "001", "002", "003", "004"),
          Arrays.stream(flyway.info().applied()).map(info -> info.getVersion().getVersion()).toList());
      try (var connection = database.source().getConnection();
          var statement = connection.createStatement()) {
        try (var result = statement.executeQuery(
            "SELECT (SELECT count(*) FROM device_family),"
                + " (SELECT count(*) FROM device_type),"
                + " (SELECT count(*) FROM device_type d JOIN device_family f ON d.device_family = f.id),"
                + " (SELECT count(*) FROM config_section_rule sr"
                + " JOIN configuration_section s ON s.id = sr.configuration_section_id"
                + " JOIN rule r ON r.id = sr.rule_id),"
                + " nextval('public.device_type_id_seq')")) {
          assertTrue(result.next());
          assertEquals(54, result.getInt(1));
          assertEquals(302, result.getInt(2));
          assertEquals(302, result.getInt(3));
          assertEquals(16, result.getInt(4));
          assertEquals(352, result.getLong(5));
        }
        var error = assertThrows(SQLException.class,
            () -> statement.executeUpdate("INSERT INTO device_type(id, device_family) VALUES (999999, 999999)"));
        assertEquals("23503", error.getSQLState());
        try (var result = statement.executeQuery("SELECT nextval('public.file_descriptor_seq')")) {
          assertTrue(result.next());
          assertEquals(50, result.getLong(1));
        }
        try (var result = statement.executeQuery(
            "SELECT id, version, owned_by, index_key, filename, title, mime_type, file_size, charset, checksum,"
                + " width, height, system_file, temp_file, created_at, modified_at, created_by, modified_by"
                + " FROM public.file_descriptor")) {
          assertEquals(18, result.getMetaData().getColumnCount());
        }
      }
    }
  }
}