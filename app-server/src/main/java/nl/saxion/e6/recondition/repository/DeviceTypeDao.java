package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily_;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.DeviceType_;
import nl.saxion.e6.recondition.filter.DeviceTypeFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.Session;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
@Typed(DeviceTypeDao.class)
public class DeviceTypeDao extends AbstractDao<DeviceType, Long> {

  @Inject private EntityManager em;
  @Inject private ConfigurationVersionDao configurationVersionDao;

  public DeviceTypeDao() {
    super(DeviceType.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public Optional<DeviceType> findForUpdate(Long id) {
    return Optional.ofNullable(em.find(DeviceType.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public List<DeviceType> findByFamily(DeviceFamily family) {
    return em.createQuery("select t from DeviceType t where t.deviceFamily = :family order by t.id", DeviceType.class)
        .setParameter("family", family).getResultList();
  }

  public Optional<DeviceType> findByDisplayNameAndFamily(String displayName, Long familyId) {
    return em.createQuery(
            "select t from DeviceType t where t.displayName = :displayName and t.deviceFamily.id = :familyId",
            DeviceType.class)
        .setParameter("displayName", displayName)
        .setParameter("familyId", familyId)
        .getResultStream()
        .findFirst();
  }

  /**
   * Lists device categories according specific criteria.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
  public PagedResult<Long> listCountedDeviceTypes(DeviceTypeFilter filter, Cursor cursor) {
    final var hcb = em.unwrap(Session.class).getCriteriaBuilder();
    var cq = hcb.createQuery(getPrimaryKeyClass());
    var root = cq.from(getPersistentClass());
    var predicates = new ArrayList<Predicate>();
    if (filter.getSearch() != null) {
      predicates.add(hcb.ilike(root.get(DeviceType_.displayName), "%" + filter.getSearch() + "%"));
    }
    if (filter.getDeviceFamily() != null) {
      predicates.add(hcb.equal(root.get(DeviceType_.deviceFamily), filter.getDeviceFamily()));
    }
    if (filter.getAvailableToOrganizationId() != null) {
      var scope = configurationVersionDao.findAvailableDeviceScope(filter.getAvailableToOrganizationId());
      if (scope.availableTypeIds().isEmpty() && scope.availableFamilyIds().isEmpty()) {
        predicates.add(hcb.disjunction());
      } else {
        var orPredicates = new ArrayList<Predicate>();
        if (!scope.availableTypeIds().isEmpty()) {
          orPredicates.add(root.get(DeviceType_.id).in(scope.availableTypeIds()));
        }
        if (!scope.availableFamilyIds().isEmpty()) {
          Predicate familyMatch = root.get(DeviceType_.deviceFamily).get(DeviceFamily_.id).in(scope.availableFamilyIds());
          if (!scope.excludedTypeIds().isEmpty()) {
            familyMatch = hcb.and(familyMatch, hcb.not(root.get(DeviceType_.id).in(scope.excludedTypeIds())));
          }
          orPredicates.add(familyMatch);
        }
        predicates.add(hcb.or(orPredicates.toArray(new Predicate[0])));
      }
    }
    cq.where(hcb.and(predicates.toArray(new Predicate[0])));
    cq.orderBy(hcb.asc(root.get(DeviceType_.displayName)));
    return queryIdList(cq, root.get(DeviceType_.id), filter.getSortDir(), cursor);
  }

}
