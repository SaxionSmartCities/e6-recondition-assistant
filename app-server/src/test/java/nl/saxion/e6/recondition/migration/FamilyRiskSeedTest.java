package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class FamilyRiskSeedTest {
  @Test
  void seedsPlausibleFamilyRisksWithoutTypeOverrides() throws Exception {
    var directory = Path.of("src/main/resources/db/migration");
    String devices = Files.readString(directory.resolve("V002__seed_devices.sql"));
    String familyRows = devices.split(Pattern.quote("$data$"))[1].trim();
    String seed = Files.readString(directory.resolve("V003__seed_family_risk_characteristics.sql"));
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:family_risk_seed;MODE=PostgreSQL");
        var statement = connection.createStatement()) {
      statement.execute("create table device_family (id bigint primary key)");
      statement.execute("create table device_type (id bigint primary key)");
      try (var insert = connection.prepareStatement("insert into device_family values (?)")) {
        for (String row : familyRows.split("\\R")) {
          insert.setLong(1, Long.parseLong(row.split("\\t")[1]));
          insert.executeUpdate();
        }
      }
      statement.execute("create sequence risk_characteristic_id_seq start with 1");
      statement.execute("create table risk_characteristic (id bigint primary key, code varchar(32) not null unique, characteristic varchar(255) not null, potential_hazard text, example text)");
      statement.execute("create table risk_characteristic_device_family (device_family_id bigint references device_family(id), risk_characteristic_id bigint references risk_characteristic(id), primary key (device_family_id, risk_characteristic_id))");
      statement.execute("create table risk_characteristic_device_type (device_type_id bigint references device_type(id), risk_characteristic_id bigint references risk_characteristic(id), override_action varchar(7), primary key (device_type_id, risk_characteristic_id))");
      statement.execute(Files.readString(directory.resolve("V001__seed_risk_characteristics.sql")));
      statement.execute(seed);
      try (var rows = statement.executeQuery(
          "select count(distinct risk_characteristic_id) from risk_characteristic_device_family")) {
        assertTrue(rows.next());
        assertEquals(18, rows.getInt(1));
      }
      try (var rows = statement.executeQuery(
          "select f.device_family_id, r.code from risk_characteristic_device_family f "
              + "join risk_characteristic r on r.id = f.risk_characteristic_id")) {
        var pairs = new java.util.HashSet<String>();
        while (rows.next()) {
          pairs.add(rows.getLong(1) + ":" + rows.getString(2));
        }
        assertTrue(pairs.contains("102:PRESSURIZED_WATER"));
        assertTrue(pairs.contains("104:LIQUID_RESERVOIR_RESIDUAL"));
        assertTrue(pairs.contains("108:REFRIGERANT_CIRCUIT"));
        assertTrue(pairs.contains("114:RADIATION_SOURCE"));
        assertTrue(pairs.contains("502:HAZARDOUS_CONTAMINATION"));
        assertTrue(pairs.contains("602:HIGH_NOISE_VIBRATION"));
        assertTrue(pairs.contains("303:BATTERY_PRESENT"));
        assertTrue(pairs.contains("102:HEATING_ELEMENT"));
        assertTrue(pairs.contains("104:MAINS_VOLTAGE_EXPOSURE"));
        assertTrue(pairs.contains("114:STORED_CAPACITOR_ENERGY"));
        assertTrue(pairs.contains("202:SHARP_PARTS"));
        assertTrue(pairs.contains("203:HOT_PARTS"));
        assertTrue(pairs.contains("104:FAST_MOVING_PARTS"));
        assertFalse(pairs.contains("306:REFRIGERANT_CIRCUIT"));
        assertFalse(pairs.contains("306:HEATING_ELEMENT"));
        assertFalse(pairs.contains("503:FAST_MOVING_PARTS"));
      }
      try (var rows = statement.executeQuery("select count(*) from risk_characteristic_device_type")) {
        assertTrue(rows.next());
        assertEquals(0, rows.getInt(1));
      }
    }
  }
}