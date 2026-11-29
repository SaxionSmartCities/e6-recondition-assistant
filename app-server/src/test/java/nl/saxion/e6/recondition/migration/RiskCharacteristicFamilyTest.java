package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.Persistence;
import java.util.Map;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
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

}