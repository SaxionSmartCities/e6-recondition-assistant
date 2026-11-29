package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRuleId;

@ApplicationScoped
@Typed(ConfigSectionRuleDao.class)
public class ConfigSectionRuleDao extends AbstractDao<ConfigSectionRule, ConfigSectionRuleId> {
  @Inject private EntityManager em;

  public ConfigSectionRuleDao() {
    super(ConfigSectionRuleId.class, ConfigSectionRule.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public List<ConfigSectionRule> findBySection(Long sectionId) {
    return em.createQuery(
            "select l from ConfigSectionRule l where l.configurationSection.id = :section order by l.sortOrder, l.rule.id",
            ConfigSectionRule.class)
        .setParameter("section", sectionId)
        .getResultList();
  }
}