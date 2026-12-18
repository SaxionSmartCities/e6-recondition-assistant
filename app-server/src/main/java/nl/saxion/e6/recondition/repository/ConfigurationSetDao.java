package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;

@ApplicationScoped
@Typed(ConfigurationSetDao.class)
public class ConfigurationSetDao extends AbstractDao<ConfigurationSet, Long> {
  @Inject private EntityManager em;

  public ConfigurationSetDao() {
    super(ConfigurationSet.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public List<ConfigurationSet> listVisible(boolean admin, Long organizationId) {
    String jpql = "select s from ConfigurationSet s";
    if (!admin && organizationId != null) jpql += " left join s.organization owner";
    if (!admin) {
      jpql += " where (s.scopeType = :globalScope and s.organization is null)";
      if (organizationId != null) {
        jpql += " or (s.scopeType = :organizationScope and owner.id = :accessOrganizationId)";
      }
    }
    var query = em.createQuery(jpql + " order by s.id", ConfigurationSet.class);
    if (!admin) {
      query.setParameter("globalScope", ConfigSetScopeType.GLOBAL);
      if (organizationId != null) {
        query.setParameter("organizationScope", ConfigSetScopeType.ORGANIZATION);
        query.setParameter("accessOrganizationId", organizationId);
      }
    }
    return query.getResultList();
  }

  public Optional<ConfigurationSet> findForUpdate(Long id) {
    return Optional.ofNullable(em.find(ConfigurationSet.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public boolean exists(Long deviceTypeId, Long organizationId, ConfigSetScopeType scope) {
    String organizationCondition = organizationId == null
        ? "s.organization is null" : "s.organization.id = :organization";
    var query = em.createQuery("select count(s) from ConfigurationSet s where s.deviceType.id = :device and s.scopeType = :scope and " + organizationCondition, Long.class)
        .setParameter("device", deviceTypeId).setParameter("scope", scope);
    if (organizationId != null) {
      query.setParameter("organization", organizationId);
    }
    return query.getSingleResult() > 0;
  }

  public boolean familyExists(Long familyId, Long organizationId, ConfigSetScopeType scope) {
    String organizationCondition = organizationId == null
        ? "s.organization is null" : "s.organization.id = :organization";
    var query = em.createQuery("select count(s) from ConfigurationSet s where s.deviceFamily.id = :family and s.scopeType = :scope and " + organizationCondition, Long.class)
        .setParameter("family", familyId).setParameter("scope", scope);
    if (organizationId != null) {
      query.setParameter("organization", organizationId);
    }
    return query.getSingleResult() > 0;
  }

  public boolean hasConfigurationsForOrganization(Long organizationId) {
    if (organizationId == null) {
      return false;
    }
    return em.createQuery(
            "select count(s) from ConfigurationSet s where s.organization.id = :organizationId",
            Long.class)
        .setParameter("organizationId", organizationId)
        .getSingleResult() > 0;
  }

  public int cleanupEmptySets() {
    return em.createQuery(
            "delete from ConfigurationSet s where s.id not in (select distinct v.configurationSet.id from ConfigurationVersion v)")
        .executeUpdate();
  }

}