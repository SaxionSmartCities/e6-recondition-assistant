package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class OccurrenceWeightMigrationTest {
  @Test
  void baselineDefinesNullableLegacyAndOccurrenceWeights() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).target("0").load().migrate();
      try (var connection = source.getConnection();
          var statement = connection.createStatement();
          var rows = statement.executeQuery(
              "SELECT table_name, data_type, is_nullable, column_default FROM information_schema.columns "
                  + "WHERE table_schema = 'public' AND column_name = 'score_weight' "
                  + "AND table_name IN ('rule', 'config_section_rule') ORDER BY table_name")) {
        for (String table : new String[] {"config_section_rule", "rule"}) {
          assertTrue(rows.next());
          assertEquals(table, rows.getString(1));
          assertEquals("numeric", rows.getString(2));
          assertEquals("YES", rows.getString(3));
          assertNull(rows.getString(4));
        }
        assertTrue(!rows.next());
      }
    }
  }
}
