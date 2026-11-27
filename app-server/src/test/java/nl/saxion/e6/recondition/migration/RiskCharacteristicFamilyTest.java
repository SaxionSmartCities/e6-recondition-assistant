package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.Persistence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.RiskCharacteristic;
import org.junit.jupiter.api.Test;

class RiskCharacteristicFamilyTest {
  @Test
  void persistsSharedCharacteristicsAndRemovesOnlyTheLink() {
    var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:risk_mapping;DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver",
        "hibernate.hbm2ddl.auto", "create-drop"));
    try {
      var em = factory.createEntityManager();
      try {
        em.getTransaction().begin();
        var risk = new RiskCharacteristic();
        risk.setCode("LIQUID");
        risk.setCharacteristic("Residual liquid");
        em.persist(risk);
        var first = new DeviceFamily(1);
        var second = new DeviceFamily(2);
        for (var family : new DeviceFamily[] {first, second}) {
          family.setDisplayName("Appliance");
          family.setCategoryEu6("category");
          family.setCategoryEu10("category");
          family.getRiskCharacteristics().add(risk);
          em.persist(family);
        }
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        assertEquals(1, em.find(DeviceFamily.class, 1L).getRiskCharacteristics().size());
        em.find(DeviceFamily.class, 1L).getRiskCharacteristics().clear();
        em.getTransaction().commit();
        em.clear();
        assertEquals(0, em.find(DeviceFamily.class, 1L).getRiskCharacteristics().size());
        assertEquals(1, em.find(DeviceFamily.class, 2L).getRiskCharacteristics().size());
        assertEquals("LIQUID", em.find(RiskCharacteristic.class, risk.getId()).getCode());
      } finally {
        em.close();
      }
    } finally {
      factory.close();
    }
  }

  @Test
  void migrationEnforcesUniqueLinksAndForeignKeys() throws Exception {
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:risk_migration")) {
      try (var statement = connection.createStatement()) {
        statement.execute("create table device_family (id bigint primary key)");
        statement.execute("create table risk_characteristic (id bigint primary key)");
        statement.execute(Files.readString(Path.of(
            "src/main/resources/db/migration/V009__risk_characteristic_device_family.sql")));
        statement.execute("insert into device_family values (1)");
        statement.execute("insert into risk_characteristic values (2)");
        statement.execute("insert into risk_characteristic_device_family values (1, 2)");
        assertThrows(SQLException.class, () -> statement.execute(
            "insert into risk_characteristic_device_family values (1, 2)"));
        assertThrows(SQLException.class, () -> statement.execute(
            "insert into risk_characteristic_device_family values (99, 2)"));
        assertThrows(SQLException.class, () -> statement.execute(
            "insert into risk_characteristic_device_family values (1, 99)"));
      }
    }
  }
}