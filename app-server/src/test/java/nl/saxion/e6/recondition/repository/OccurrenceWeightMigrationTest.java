package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;

class OccurrenceWeightMigrationTest {
  @Test
  void leavesLegacyWeightsUntouchedAndOccurrencesUnconfigured() throws Exception {
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:occurrence_weight;DB_CLOSE_DELAY=-1");
        var statement = connection.createStatement();
        var migration = getClass().getResourceAsStream("/db/migration/V006__occurrence_score_weight.sql")) {
      statement.execute("CREATE TABLE public.rule (id bigint PRIMARY KEY, score_weight numeric)");
      statement.execute("CREATE TABLE public.config_section_rule (rule_id bigint)");
      statement.execute("INSERT INTO public.rule VALUES (1, 7)");
      statement.execute("INSERT INTO public.config_section_rule VALUES (1), (1)");
      statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
      try (var rows = statement.executeQuery("SELECT score_weight FROM public.rule WHERE id = 1")) {
        rows.next();
        assertEquals(0, rows.getBigDecimal(1).compareTo(new java.math.BigDecimal("7")));
      }
      try (var rows = statement.executeQuery("SELECT score_weight FROM public.config_section_rule")) {
        int count = 0;
        while (rows.next()) {
          assertNull(rows.getBigDecimal(1));
          count++;
        }
        assertEquals(2, count);
      }
    }
  }
}