package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class RiskCharacteristicSeedTest {
  @Test
  void seedsCandidatesWithGeneratedIdsAndRejectsDuplicateCodes() throws Exception {
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:risk_seed;MODE=PostgreSQL");
        var statement = connection.createStatement()) {
      statement.execute("create sequence risk_characteristic_id_seq start with 1");
      statement.execute("create table risk_characteristic (id bigint primary key, code varchar(32) not null unique, characteristic varchar(255) not null, potential_hazard text, example text)");
      String seed = Files.readString(Path.of("src/main/resources/db/migration/V001__seed_risk_characteristics.sql"));
      statement.execute(seed);
      try (var rows = statement.executeQuery(
          "select count(*), count(distinct id), count(distinct code) from risk_characteristic")) {
        assertTrue(rows.next());
        assertEquals(18, rows.getInt(1));
        assertEquals(18, rows.getInt(2));
        assertEquals(18, rows.getInt(3));
      }
      try (var rows = statement.executeQuery(
          "select count(*) from risk_characteristic where code in "
              + "('BATTERY_PRESENT', 'HEATING_ELEMENT', 'MAINS_VOLTAGE_EXPOSURE', "
              + "'STORED_CAPACITOR_ENERGY', 'SHARP_PARTS', 'HOT_PARTS', 'FAST_MOVING_PARTS')")) {
        assertTrue(rows.next());
        assertEquals(7, rows.getInt(1));
      }
      try (var rows = statement.executeQuery(
          "select potential_hazard from risk_characteristic where code = 'LIQUID_RESERVOIR_RESIDUAL'")) {
        assertTrue(rows.next());
        assertTrue(rows.getString(1).contains("even without a connected water supply"));
      }
      assertThrows(SQLException.class, () -> statement.execute(seed));
    }
  }
}