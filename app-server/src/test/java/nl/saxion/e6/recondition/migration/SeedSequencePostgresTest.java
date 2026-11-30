package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class SeedSequencePostgresTest {
  @Test
  void seedUsesAdvancedSequencesAndPreservesRelationships() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      Flyway.configure().dataSource(database.source()).target("2").load().migrate();
      try (var connection = database.source().getConnection();
          var statement = connection.createStatement()) {
        for (String sequence : new String[] {
            "organization_id_seq", "user_id_seq", "rule_id_seq", "configuration_set_id_seq",
            "configuration_version_id_seq", "configuration_section_id_seq"}) {
          statement.execute("SELECT setval('public." + sequence + "', 100, true)");
        }
      }
      Flyway.configure().dataSource(database.source()).target("3").load().migrate();
      try (var connection = database.source().getConnection();
          var statement = connection.createStatement()) {
        try (var result = statement.executeQuery(
            "SELECT (SELECT id FROM organization WHERE code = 'Saxion'),"
                + " (SELECT organization_id FROM app_user WHERE subject = '13'),"
                + " (SELECT count(*) FROM rule WHERE id > 100),"
                + " (SELECT count(*) FROM configuration_set WHERE id > 100),"
                + " (SELECT count(*) FROM configuration_version WHERE id > 100),"
                + " (SELECT count(*) FROM configuration_section WHERE id > 100),"
                + " (SELECT count(*) FROM config_section_rule),"
                + " (SELECT count(*) FROM rule r JOIN device_family f ON r.device_family_id = f.id"
                + " WHERE f.display_name = 'Vacuum Cleaners'),"
                + " (SELECT count(*) FROM config_section_rule sr"
                + " JOIN configuration_section s ON s.id = sr.configuration_section_id"
                + " JOIN rule r ON r.id = sr.rule_id"
                + " JOIN configuration_version v ON v.id = s.configuration_version_id"
                + " JOIN configuration_set cs ON cs.id = v.configuration_set_id"
                + " WHERE cs.scope_type = 'ORGANIZATION' AND s.section_definition = 'visual-inspection'"
                + " AND r.rule_key = 'serial_number' AND sr.sort_order = 5),"
                + " nextval('public.rule_id_seq'),"
                + " (SELECT count(*) FROM rule WHERE rule_type = 'SAFETY_GATE' AND lock_job_on_unacceptable_outcome),"
                + " (SELECT count(*) FROM configuration_version WHERE schema_version = '1.0.0')")) {
          assertTrue(result.next());
          assertEquals(101, result.getLong(1));
          assertEquals(101, result.getLong(2));
          assertEquals(13, result.getInt(3));
          assertEquals(2, result.getInt(4));
          assertEquals(2, result.getInt(5));
          assertEquals(5, result.getInt(6));
          assertEquals(16, result.getInt(7));
          assertEquals(5, result.getInt(8));
          assertEquals(1, result.getInt(9));
          assertEquals(114, result.getLong(10));
          assertEquals(4, result.getInt(11));
          assertEquals(2, result.getInt(12));
        }
      }
    }
  }
}
