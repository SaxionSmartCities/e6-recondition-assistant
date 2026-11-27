package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.Persistence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.RiskCharacteristicDeviceType;
import nl.saxion.e6.recondition.domain.RiskCharacteristicDeviceTypeId;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import org.junit.jupiter.api.Test;

class RiskCharacteristicDeviceTypeTest {
  @Test
  void persistsUpdatesAndDeletesOverrides() {
    var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:risk_type_mapping;DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver",
        "hibernate.hbm2ddl.auto", "create-drop"));
    try {
      var em = factory.createEntityManager();
      try {
        em.getTransaction().begin();
        var family = new DeviceFamily(1);
        family.setDisplayName("Appliance");
        family.setCategoryEu6("category");
        family.setCategoryEu10("category");
        em.persist(family);
        var type = new DeviceType();
        type.setDisplayName("Washer");
        type.setDeviceFamily(family);
        em.persist(type);
        var risk = new RiskCharacteristic();
        risk.setCode("LIQUID");
        risk.setCharacteristic("Residual liquid");
        em.persist(risk);
        var id = new RiskCharacteristicDeviceTypeId(type.getId(), risk.getId());
        var override = new RiskCharacteristicDeviceType();
        override.setId(id);
        override.setDeviceType(type);
        override.setRiskCharacteristic(risk);
        override.setOverrideAction(RiskCharacteristicOverrideAction.INCLUDE);
        em.persist(override);
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        var loadedType = em.find(DeviceType.class, type.getId());
        assertFalse(
            factory.getPersistenceUnitUtil().isLoaded(loadedType, "riskCharacteristicOverrides"));
        assertEquals(1, loadedType.getRiskCharacteristicOverrides().size());
        assertEquals(id, loadedType.getRiskCharacteristicOverrides().iterator().next().getId());
        override = em.find(RiskCharacteristicDeviceType.class, id);
        assertEquals(RiskCharacteristicOverrideAction.INCLUDE, override.getOverrideAction());
        override.setOverrideAction(RiskCharacteristicOverrideAction.EXCLUDE);
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        override = em.find(RiskCharacteristicDeviceType.class, id);
        assertEquals(RiskCharacteristicOverrideAction.EXCLUDE, override.getOverrideAction());
        em.remove(override);
        em.getTransaction().commit();
        em.clear();
        assertNull(em.find(RiskCharacteristicDeviceType.class, id));
        assertEquals("LIQUID", em.find(RiskCharacteristic.class, risk.getId()).getCode());
        assertEquals("Washer", em.find(DeviceType.class, type.getId()).getDisplayName());
      } finally {
        em.close();
      }
    } finally {
      factory.close();
    }
  }

  @Test
  void migrationEnforcesActionsUniquePairsAndForeignKeys() throws Exception {
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:risk_type_migration");
        var statement = connection.createStatement()) {
      statement.execute("create table device_type (id bigint primary key)");
      statement.execute("create table risk_characteristic (id bigint primary key)");
      statement.execute(Files.readString(Path.of(
          "src/main/resources/db/migration/V010__risk_characteristic_device_type.sql")));
      statement.execute("insert into device_type values (1), (2)");
      statement.execute("insert into risk_characteristic values (3), (4)");
      statement.execute("insert into risk_characteristic_device_type values (1, 3, 'INCLUDE')");
      statement.execute("insert into risk_characteristic_device_type values (2, 3, 'EXCLUDE')");
      assertThrows(SQLException.class, () -> statement.execute(
          "insert into risk_characteristic_device_type values (1, 3, 'EXCLUDE')"));
      assertThrows(SQLException.class, () -> statement.execute(
          "insert into risk_characteristic_device_type values (99, 3, 'INCLUDE')"));
      assertThrows(SQLException.class, () -> statement.execute(
          "insert into risk_characteristic_device_type values (1, 99, 'INCLUDE')"));
      assertThrows(SQLException.class, () -> statement.execute(
          "insert into risk_characteristic_device_type values (1, 4, 'OTHER')"));
      assertThrows(SQLException.class, () -> statement.execute(
          "insert into risk_characteristic_device_type values (1, 4, null)"));
    }
  }
}