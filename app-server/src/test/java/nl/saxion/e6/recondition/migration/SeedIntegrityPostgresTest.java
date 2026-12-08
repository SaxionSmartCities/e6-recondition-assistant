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
              "SELECT EXISTS (SELECT 1 FROM app_user u"
                  + " JOIN organization o ON o.id = u.organization_id"
                  + " WHERE o.code = 'Recas' AND u.email = 'supervisor1@recas.nl'),"
                  + " EXISTS (SELECT 1 FROM config_section_rule sr"
                  + " JOIN configuration_section s ON s.id = sr.configuration_section_id"
                  + " JOIN rule r ON r.id = sr.rule_id"
                  + " JOIN configuration_version v ON v.id = s.configuration_version_id"
                  + " JOIN configuration_set cs ON cs.id = v.configuration_set_id"
                  + " JOIN organization o ON o.id = cs.organization_id"
                  + " JOIN device_type dt ON dt.id = cs.device_type_id"
                  + " WHERE o.code = 'Recas' AND dt.display_name = 'Water vacuum cleaner'"
                  + " AND v.status = 'PUBLISHED' AND s.section_definition = 'visual-inspection'"
                  + " AND r.rule_key = 'serial_number' AND r.organization_id = o.id)")) {
        assertTrue(result.next());
        assertTrue(result.getBoolean(1), "seeded supervisor belongs to Recas");
        assertTrue(result.getBoolean(2), "seeded water vacuum configuration contains its inspection rule");
      }
    }
  }
}
