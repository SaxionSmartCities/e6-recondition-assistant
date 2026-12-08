package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.SQLException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class FullMigrationPostgresTest {
  @Test
  void migrationsCreateConstrainedSchema() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      Flyway.configure().dataSource(database.source()).load().migrate();
      try (var connection = database.source().getConnection();
          var statement = connection.createStatement()) {
        var error = assertThrows(SQLException.class,
            () -> statement.executeUpdate("INSERT INTO device_type(id, device_family) VALUES (999999, 999999)"));
        assertEquals("23503", error.getSQLState());
      }
    }
  }
}