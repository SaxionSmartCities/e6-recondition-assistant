package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.Rule;

@ApplicationScoped
@Typed(RuleDao.class)
public class RuleDao extends AbstractDao<Rule, Long> {
  @Inject private EntityManager em;

  public RuleDao() {
    super(Rule.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public List<ConfigSectionRule> findLinksInVersion(Long versionId, Long ruleId) {
    return em.createQuery(
            "select l from ConfigSectionRule l join fetch l.configurationSection s"
                + " where s.configurationVersion.id = :version and l.rule.id = :rule order by s.id",
            ConfigSectionRule.class)
        .setParameter("version", versionId)
        .setParameter("rule", ruleId)
        .getResultList();
  }
}