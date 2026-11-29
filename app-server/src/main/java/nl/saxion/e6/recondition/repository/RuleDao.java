package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.RuleType;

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

  public List<Rule> listVisible(boolean admin, Long accessOrganizationId, String scope,
      Long organizationId, Long deviceFamilyId, RuleType ruleType) {
    var predicates = new ArrayList<String>();
    if (!admin) {
      predicates.add(accessOrganizationId == null ? "r.organization is null"
          : "(r.organization is null or owner.id = :accessOrganizationId)");
    }
    if ("GLOBAL".equals(scope)) predicates.add("r.organization is null");
    if ("ORGANIZATION".equals(scope)) predicates.add("r.organization is not null");
    if (organizationId != null) predicates.add("owner.id = :organizationId");
    if (deviceFamilyId != null) predicates.add("r.deviceFamily.id = :deviceFamilyId");
    if (ruleType != null) predicates.add("r.ruleType = :ruleType");
    String jpql = "select r from Rule r";
    if ((!admin && accessOrganizationId != null) || organizationId != null) {
      jpql += " left join r.organization owner";
    }
    if (!predicates.isEmpty()) jpql += " where " + String.join(" and ", predicates);
    var query = em.createQuery(jpql + " order by r.id", Rule.class);
    if (!admin && accessOrganizationId != null) query.setParameter("accessOrganizationId", accessOrganizationId);
    if (organizationId != null) query.setParameter("organizationId", organizationId);
    if (deviceFamilyId != null) query.setParameter("deviceFamilyId", deviceFamilyId);
    if (ruleType != null) query.setParameter("ruleType", ruleType);
    return query.getResultList();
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