package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class SeedIntegrityPostgresTest {
  @Test
  void migrationsPreserveSeededRelationships() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      Flyway.configure().dataSource(database.source()).load().migrate();
      try (var connection = database.source().getConnection();
          var statement = connection.createStatement();
          var result = statement.executeQuery(
              "SELECT EXISTS (SELECT 1 FROM device_type dt"
                  + " JOIN device_family df ON df.id = dt.device_family"
                  + " WHERE df.display_name = 'Vacuum Cleaners' AND dt.display_name = 'Water vacuum cleaner'),"
                  + " EXISTS (SELECT 1 FROM risk_characteristic_device_family rcf"
                  + " JOIN risk_characteristic rc ON rc.id = rcf.risk_characteristic_id"
                  + " JOIN device_family df ON df.id = rcf.device_family_id"
                  + " WHERE df.display_name = 'Vacuum Cleaners' AND rc.code = 'MAINS_VOLTAGE_EXPOSURE')")) {
        assertTrue(result.next());
        assertTrue(result.getBoolean(1), "seeded water vacuum cleaner belongs to Vacuum Cleaners");
        assertTrue(result.getBoolean(2), "seeded family risk characteristic links Vacuum Cleaners to mains voltage");
      }
    }
  }
}
