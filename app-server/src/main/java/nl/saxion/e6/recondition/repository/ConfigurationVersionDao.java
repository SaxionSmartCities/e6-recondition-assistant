package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;

import java.util.List;
import java.util.Optional;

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

  public long countBySet(Long setId) {
    return em.createQuery(
            "select count(v) from ConfigurationVersion v where v.configurationSet.id = :id",
            Long.class)
        .setParameter("id", setId)
        .getSingleResult();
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

  public record AvailableDeviceScope(
      java.util.Set<Long> availableTypeIds,
      java.util.Set<Long> availableFamilyIds,
      java.util.Set<Long> excludedTypeIds
  ) {}

  public List<ConfigurationVersion> findPublishedForOrganization(Long organizationId) {
    if (organizationId == null) {
      return java.util.Collections.emptyList();
    }
    return em.createQuery(
            "select v from ConfigurationVersion v"
                + " join fetch v.configurationSet s"
                + " left join fetch s.deviceType dt"
                + " left join fetch dt.deviceFamily"
                + " left join fetch s.deviceFamily"
                + " where v.status = :status"
                + " and s.scopeType = :scope"
                + " and s.organization.id = :organizationId",
            ConfigurationVersion.class)
        .setParameter("status", ConfigVersionStateType.PUBLISHED)
        .setParameter("scope", ConfigSetScopeType.ORGANIZATION)
        .setParameter("organizationId", organizationId)
        .getResultList();
  }

  public AvailableDeviceScope findAvailableDeviceScope(Long organizationId) {
    List<ConfigurationVersion> published = findPublishedForOrganization(organizationId);
    if (published.isEmpty()) {
      return new AvailableDeviceScope(java.util.Set.of(), java.util.Set.of(), java.util.Set.of());
    }
    java.util.Set<Long> publishedFamilyIds = new java.util.HashSet<>();
    java.util.Set<Long> familyOnlyStartFamilyIds = new java.util.HashSet<>();
    java.util.Map<Long, ConfigurationVersion> publishedTypeVersions = new java.util.HashMap<>();

    for (ConfigurationVersion v : published) {
      var set = v.getConfigurationSet();
      if (set.getDeviceFamily() != null) {
        Long familyId = set.getDeviceFamily().getId();
        publishedFamilyIds.add(familyId);
        if (v.getFamilyOnlyStart()) {
          familyOnlyStartFamilyIds.add(familyId);
        }
      } else if (set.getDeviceType() != null) {
        publishedTypeVersions.put(set.getDeviceType().getId(), v);
      }
    }

    java.util.Set<Long> availableTypeIds = new java.util.HashSet<>();
    java.util.Set<Long> excludedTypeIds = new java.util.HashSet<>();

    for (var entry : publishedTypeVersions.entrySet()) {
      Long typeId = entry.getKey();
      ConfigurationVersion typeVersion = entry.getValue();
      DeviceType dt = typeVersion.getConfigurationSet().getDeviceType();
      Long familyId = dt != null && dt.getDeviceFamily() != null ? dt.getDeviceFamily().getId() : null;

      if (!typeVersion.getTypeUsesFamily()) {
        availableTypeIds.add(typeId);
      } else if (familyId != null && publishedFamilyIds.contains(familyId)) {
        availableTypeIds.add(typeId);
      } else {
        excludedTypeIds.add(typeId);
      }
    }

    return new AvailableDeviceScope(availableTypeIds, familyOnlyStartFamilyIds, excludedTypeIds);
  }

  public List<ConfigurationVersion> publishedBySet(Long setId) {
    return em.createQuery("select v from ConfigurationVersion v where v.configurationSet.id = :id and v.status = :status", ConfigurationVersion.class)
        .setParameter("id", setId).setParameter("status", ConfigVersionStateType.PUBLISHED).getResultList();
  }

  /** Call after lockPublicationGate in the same transaction. */
  public List<ConfigurationVersion> publishedForOrganization(DeviceType type, Organization organization) {
    return em.createQuery(
            "select v from ConfigurationVersion v where v.status = :status"
                + " and v.configurationSet.scopeType = :scope"
                + " and v.configurationSet.organization = :organization"
                + " and (v.configurationSet.deviceType = :type"
                + " or v.configurationSet.deviceFamily = :family)", ConfigurationVersion.class)
        .setParameter("status", ConfigVersionStateType.PUBLISHED)
        .setParameter("scope", ConfigSetScopeType.ORGANIZATION)
        .setParameter("organization", organization)
        .setParameter("type", type)
        .setParameter("family", type.getDeviceFamily())
        .getResultList();
  }

  /** Assignment selection awaits the new configuration model. */
  public List<ConfigurationVersion> publishedForAssignment(DeviceType type, DeviceFamily family) {
    throw selectionUnavailable();
  }

  public boolean hasPublishedHistory(Long setId) {
    return em.createQuery("select count(v) from ConfigurationVersion v where v.configurationSet.id = :id and (v.status = :published or v.status = :retired)", Long.class)
        .setParameter("id", setId).setParameter("published", ConfigVersionStateType.PUBLISHED)
        .setParameter("retired", ConfigVersionStateType.RETIRED).getSingleResult() > 0;
  }

  /** Call after lockPublicationGate in the same transaction. */
  public List<ConfigurationVersion> findPublished(DeviceType type, Organization organization, ConfigSetScopeType scope) {
    throw selectionUnavailable();
  }

  /** Call after lockPublicationGate in the same transaction. */
  public List<ConfigurationVersion> findDrafts(DeviceType type, Organization organization, ConfigSetScopeType scope) {
    if (scope != ConfigSetScopeType.ORGANIZATION || organization == null) {
      throw selectionUnavailable();
    }
    return em.createQuery(
            "select v from ConfigurationVersion v where v.status = :status"
                + " and v.configurationSet.scopeType = :scope"
                + " and v.configurationSet.organization = :organization"
                + " and (v.configurationSet.deviceType = :type"
                + " or v.configurationSet.deviceFamily = :family)", ConfigurationVersion.class)
        .setParameter("status", ConfigVersionStateType.DRAFT)
        .setParameter("scope", ConfigSetScopeType.ORGANIZATION)
        .setParameter("organization", organization)
        .setParameter("type", type)
        .setParameter("family", type.getDeviceFamily())
        .getResultList();
  }

  private static IllegalStateException selectionUnavailable() {
    return new IllegalStateException("Configuration selection is temporarily unavailable");
  }

  public int nextVersionNumber(Long setId) {
    Integer max = em.createQuery(
            "select max(v.versionNumber) from ConfigurationVersion v where v.configurationSet.id = :setId",
            Integer.class)
        .setParameter("setId", setId)
        .getSingleResult();
    return max == null ? 1 : Math.incrementExact(max);
  }

  public void deleteDraftDependencies(Long versionId) {
    em.createQuery("delete from ConfigurationMediaAsset m where m.configurationVersion.id = :version")
        .setParameter("version", versionId)
        .executeUpdate();
    em.createQuery("delete from ConfigurationChangeLog c where c.configurationVersion.id = :version")
        .setParameter("version", versionId)
        .executeUpdate();
  }

  public Optional<ConfigurationVersion> findEffective(
      DeviceType deviceType, Organization organization, ConfigSetScopeType scopeType) {
    throw selectionUnavailable();
  }

  public Optional<ConfigurationVersion> findEffectiveForFamily(
      DeviceFamily family, Organization organization, ConfigSetScopeType scopeType) {
    throw selectionUnavailable();
  }

  /**
   * Lists configuration versions according specific criteria and count the total number of matches
   * as well.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
//  public PagedResult<Long> listCountedConfigurationVersions(
//      ConfigurationVersionFilter filter, Cursor cursor) {
//    final var hcb = em.unwrap(Session.class).getCriteriaBuilder();
//    var cq = hcb.createQuery(getPrimaryKeyClass());
//    var root = cq.from(getPersistentClass());
//    //    var predicates = new ArrayList<Predicate>();
//    //    cq.where(hcb.and(predicates.toArray(new Predicate[0])));
//    return queryIdList(cq, root.get(ConfigurationVersion_.id), filter.getSortDir(), cursor);
//  }
}
