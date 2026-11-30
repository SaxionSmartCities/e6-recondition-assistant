package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Persistence;
import java.util.Map;
import java.util.Set;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.UnacceptableOutcomeType;
import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class RuleResponsePersistenceTest {
  @Test
  void roundTripsNullAndExplicitOverrides() {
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
        assertNull(rule.getUnacceptableResponseOverride());
        assertFalse(rule.isLockJobOnUnacceptableOutcome());
        em.getTransaction().begin();
        rule.setLockJobOnUnacceptableOutcome(true);
        rule.setAllowedUnacceptableResponses(Set.of(UnacceptableOutcomeType.HOLD, UnacceptableOutcomeType.REJECT));
        em.getTransaction().commit();
        em.clear();
        rule = em.find(Rule.class, id);
        assertTrue(rule.isLockJobOnUnacceptableOutcome());
        assertEquals(Set.of(UnacceptableOutcomeType.HOLD, UnacceptableOutcomeType.REJECT), rule.getAllowedUnacceptableResponses());
        em.getTransaction().begin();
        rule.setAllowedUnacceptableResponses(null);
        em.getTransaction().commit();
        em.clear();
        assertNull(em.find(Rule.class, id).getUnacceptableResponseOverride());
      } finally {
        if (em.getTransaction().isActive()) em.getTransaction().rollback();
        em.close();
      }
    }
  }
}