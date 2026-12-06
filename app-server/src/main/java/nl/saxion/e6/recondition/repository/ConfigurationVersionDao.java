package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion_;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.filter.ConfigurationVersionFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.Session;

@ApplicationScoped
@Typed(ConfigurationVersionDao.class)
public class ConfigurationVersionDao extends AbstractDao<ConfigurationVersion, Long> {

  @Inject private EntityManager em;

  public ConfigurationVersionDao() {
    super(ConfigurationVersion.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public List<ConfigurationVersion> listBySet(Long setId) {
    return em.createQuery("select v from ConfigurationVersion v where v.configurationSet.id = :id order by v.versionNumber", ConfigurationVersion.class)
        .setParameter("id", setId).getResultList();
  }

  public Optional<ConfigurationVersion> findForUpdate(Long id) {
    return Optional.ofNullable(em.find(ConfigurationVersion.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public void incrementRevision(ConfigurationVersion version) {
    em.lock(version, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
  }

  /** Hold until transaction completion before selecting or changing published versions. */
  public void lockPublicationGate() {
    em.createNativeQuery("select id from configuration_publication_gate where id = 1 for update")
        .getSingleResult();
  }

  public List<ConfigurationVersion> publishedBySet(Long setId) {
    return em.createQuery("select v from ConfigurationVersion v where v.configurationSet.id = :id and v.status = :status", ConfigurationVersion.class)
        .setParameter("id", setId).setParameter("status", ConfigVersionStateType.PUBLISHED).getResultList();
  }

  /** Published family candidates and type overrides in all layers, before applicability filtering. */
  public List<ConfigurationVersion> publishedForAssignment(DeviceType type, DeviceFamily family) {
    return em.createQuery("select v from ConfigurationVersion v where v.status = :status and (v.configurationSet.deviceType = :type or (v.configurationSet.deviceType is null and v.configurationSet.deviceFamily = :family)) order by v.configurationSet.id", ConfigurationVersion.class)
        .setParameter("status", ConfigVersionStateType.PUBLISHED)
        .setParameter("type", type).setParameter("family", family).getResultList();
  }

  public boolean hasPublishedHistory(Long setId) {
    return em.createQuery("select count(v) from ConfigurationVersion v where v.configurationSet.id = :id and (v.status = :published or v.status = :retired)", Long.class)
        .setParameter("id", setId).setParameter("published", ConfigVersionStateType.PUBLISHED)
        .setParameter("retired", ConfigVersionStateType.RETIRED).getSingleResult() > 0;
  }

  /** Call after lockPublicationGate in the same transaction. */
  public List<ConfigurationVersion> findPublished(DeviceType type, Organization organization, ConfigSetScopeType scope) {
    return findCandidates(type, organization, scope, ConfigVersionStateType.PUBLISHED);
  }

  /** Call after lockPublicationGate in the same transaction. */
  public List<ConfigurationVersion> findDrafts(DeviceType type, Organization organization, ConfigSetScopeType scope) {
    return em.createQuery("select v from ConfigurationVersion v where v.status = :status and v.configurationSet.scopeType = :scope and ((:organization is null and v.configurationSet.organization is null) or v.configurationSet.organization = :organization) and (v.configurationSet.deviceType = :type or (v.configurationSet.deviceType is null and v.configurationSet.deviceFamily = :family)) order by v.configurationSet.id", ConfigurationVersion.class)
        .setParameter("status", ConfigVersionStateType.DRAFT).setParameter("scope", scope)
        .setParameter("organization", organization).setParameter("type", type)
        .setParameter("family", type.getDeviceFamily()).getResultList();
  }

  private List<ConfigurationVersion> findCandidates(DeviceType type, Organization organization,
      ConfigSetScopeType scope, ConfigVersionStateType status) {
    return em.createQuery("select v from ConfigurationVersion v where v.status = :status and v.configurationSet.scopeType = :scope and ((:organization is null and v.configurationSet.organization is null) or v.configurationSet.organization = :organization) and (v.configurationSet.deviceType = :type or (v.configurationSet.deviceType is null and v.configurationSet.deviceFamily = :family and (((v.applicabilityMode is null or v.applicabilityMode = :allExcept) and :type not member of v.applicabilityDeviceTypes) or (v.applicabilityMode = :onlyIncluded and :type member of v.applicabilityDeviceTypes)))) order by v.configurationSet.id", ConfigurationVersion.class)
        .setParameter("status", status).setParameter("scope", scope)
        .setParameter("organization", organization).setParameter("type", type)
        .setParameter("family", type.getDeviceFamily())
        .setParameter("allExcept", ApplicabilityModeType.ALL_EXCEPT)
        .setParameter("onlyIncluded", ApplicabilityModeType.ONLY_INCLUDED).getResultList();
  }

  public int nextVersionNumber(Long setId) {
    Integer max = em.createQuery(
            "select max(v.versionNumber) from ConfigurationVersion v where v.configurationSet.id = :setId",
            Integer.class)
        .setParameter("setId", setId)
        .getSingleResult();
    return max == null ? 1 : Math.incrementExact(max);
  }

  public Optional<ConfigurationVersion> findEffective(
      DeviceType deviceType, Organization organization, ConfigSetScopeType scopeType) {
    var q =
        "select cv from ConfigurationVersion cv where cv.configurationSet.deviceType = :deviceType and "
            + "((:organization is not null and cv.configurationSet.organization = :organization) or "
            + "(:organization is null and cv.configurationSet.organization is null)) and "
            + "cv.configurationSet.scopeType = :scopeType";
    var tq = em.createQuery(q, ConfigurationVersion.class);
    tq.setParameter("deviceType", deviceType);
    tq.setParameter("organization", organization);
    tq.setParameter("scopeType", scopeType);
    var results = tq.getResultList();
    if (results.size() > 1) {
      throw new IllegalStateException(
          String.format(
              "Multiple ConfigurationVersions found for: type '%s', org '%s', scope '%s'",
              deviceType.getDisplayName(),
              organization != null ? organization.getCode() : "null",
              scopeType));
    }
    return Optional.ofNullable(results.isEmpty() ? null : results.getFirst());
  }

  public Optional<ConfigurationVersion> findEffectiveForFamily(
      DeviceFamily family, Organization organization, ConfigSetScopeType scopeType) {
    var q =
        "select cv from ConfigurationVersion cv where cv.configurationSet.deviceFamily = :family and "
            + "((:organization is not null and cv.configurationSet.organization = :organization) or "
            + "(:organization is null and cv.configurationSet.organization is null)) and "
            + "cv.configurationSet.scopeType = :scopeType";
    var tq = em.createQuery(q, ConfigurationVersion.class);
    tq.setParameter("family", family);
    tq.setParameter("organization", organization);
    tq.setParameter("scopeType", scopeType);
    var results = tq.getResultList();
    if (results.size() > 1) {
      throw new IllegalStateException(
          String.format(
              "Multiple ConfigurationVersions found for: family '%s', org '%s', scope '%s'",
              family.getDisplayName(),
              organization != null ? organization.getCode() : "null",
              scopeType));
    }
    return Optional.ofNullable(results.isEmpty() ? null : results.getFirst());
  }

  /**
   * Lists configuration versions according specific criteria and count the total number of matches
   * as well.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
  public PagedResult<Long> listCountedConfigurationVersions(
      ConfigurationVersionFilter filter, Cursor cursor) {
    final var hcb = em.unwrap(Session.class).getCriteriaBuilder();
    var cq = hcb.createQuery(getPrimaryKeyClass());
    var root = cq.from(getPersistentClass());
    //    var predicates = new ArrayList<Predicate>();
    //    cq.where(hcb.and(predicates.toArray(new Predicate[0])));
    return queryIdList(cq, root.get(ConfigurationVersion_.id), filter.getSortDir(), cursor);
  }
}
