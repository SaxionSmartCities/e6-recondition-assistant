package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SeedSequencePostgresTest {
  @Test
  void seededSequencesAdvancePastIdsWithoutMovingBackwards() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    String schema = "seed_seq_" + UUID.randomUUID().toString().replace("-", "");
    String[][] sequences = {
      {"organization", "organization_id_seq", "1"},
      {"app_user", "user_id_seq", "1"},
      {"rule", "rule_id_seq", "13"},
      {"configuration_set", "configuration_set_id_seq", "2"},
      {"configuration_version", "configuration_version_id_seq", "2"},
      {"configuration_section", "configuration_section_id_seq", "5"}
    };
    String migration;
    try (var input = getClass().getResourceAsStream(
        "/db/migration/V003__seed_global_version_vacuum_cleaners.sql")) {
      migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
    try (var connection = DriverManager.getConnection(
            url, System.getenv("TEST_POSTGRES_USER"), System.getenv("TEST_POSTGRES_PASSWORD"));
        var statement = connection.createStatement()) {
      statement.execute("CREATE SCHEMA " + schema);
      try {
        for (String[] entry : sequences) {
          String table = schema + "." + entry[0];
          String sequence = schema + "." + entry[1];
          statement.execute("CREATE TABLE " + table + " (id bigint PRIMARY KEY)");
          statement.execute("CREATE SEQUENCE " + sequence);
          statement.execute("INSERT INTO " + table + " VALUES (" + entry[2] + ")");
          var matcher = Pattern.compile("(?m)^SELECT setval\\('public\\."
              + entry[1] + "'.*;$").matcher(migration);
          assertTrue(matcher.find(), "Missing reset for " + entry[1]);
          String reset = matcher.group().replace("public.", schema + ".");
          statement.execute(reset);
          try (var result = statement.executeQuery("SELECT nextval('" + sequence + "')")) {
            assertTrue(result.next());
            assertEquals(Long.parseLong(entry[2]) + 1, result.getLong(1));
          }
          statement.execute("SELECT setval('" + sequence + "', 100, true)");
          statement.execute(reset);
          try (var result = statement.executeQuery("SELECT nextval('" + sequence + "')")) {
            assertTrue(result.next());
            assertEquals(101, result.getLong(1));
          }
        }
      } finally {
        statement.execute("DROP SCHEMA " + schema + " CASCADE");
      }
    }
  }
}