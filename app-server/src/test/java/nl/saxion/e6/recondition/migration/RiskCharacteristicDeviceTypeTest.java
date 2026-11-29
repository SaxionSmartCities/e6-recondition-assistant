package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.persistence.Persistence;
import java.util.Map;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceTypeId;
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

}