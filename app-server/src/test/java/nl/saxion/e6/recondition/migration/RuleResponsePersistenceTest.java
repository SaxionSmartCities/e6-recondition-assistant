package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Persistence;
import java.util.Map;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class RuleResponsePersistenceTest {
  @Test
  void roundTripsRuleTypeAndExecutionSettings() {
    try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:rule_response;DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver",
        "hibernate.hbm2ddl.auto", "create-drop"))) {
      var em = factory.createEntityManager();
      try {
        em.getTransaction().begin();
        em.createNativeQuery("alter table rule alter column created_by drop not null").executeUpdate();
        var rule = new Rule();
        rule.setRuleKey("test");
        rule.setDisplayName("Test");
        rule.setRuleType(RuleType.INSPECTION_POINT);
        em.persist(rule);
        em.getTransaction().commit();
        Long id = rule.getId();
        em.clear();
        rule = em.find(Rule.class, id);
        assertEquals(RuleType.INSPECTION_POINT, rule.getRuleType());
        assertNull(rule.getLockedOutcomeMessage());
        assertFalse(rule.isLockJobOnUnacceptableOutcome());
        em.getTransaction().begin();
        rule.setLockJobOnUnacceptableOutcome(true);
        rule.setLockedOutcomeMessage("Contact a technician");
        rule.setRuleType(RuleType.SAFETY_GATE);
        em.getTransaction().commit();
        em.clear();
        rule = em.find(Rule.class, id);
        assertTrue(rule.isLockJobOnUnacceptableOutcome());
        assertEquals("Contact a technician", rule.getLockedOutcomeMessage());
        assertEquals(RuleType.SAFETY_GATE, rule.getRuleType());
        em.getTransaction().begin();
        rule.setLockedOutcomeMessage(null);
        em.getTransaction().commit();
        em.clear();
        assertEquals(RuleType.SAFETY_GATE, em.find(Rule.class, id).getRuleType());
        assertNull(em.find(Rule.class, id).getLockedOutcomeMessage());
      } finally {
        if (em.getTransaction().isActive()) em.getTransaction().rollback();
        em.close();
      }
    }
  }
}