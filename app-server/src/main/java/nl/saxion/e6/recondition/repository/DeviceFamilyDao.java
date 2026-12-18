package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily_;
import nl.saxion.e6.recondition.filter.DeviceFamilyFilter;
import nl.saxion.e6.recondition.filter.SortDirection;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.Session;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
@Typed(DeviceFamilyDao.class)
public class DeviceFamilyDao extends AbstractDao<DeviceFamily, Long> {

  @Inject private EntityManager em;

  public DeviceFamilyDao() {
    super(DeviceFamily.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public Optional<DeviceFamily> findForUpdate(Long id) {
    return Optional.ofNullable(em.find(DeviceFamily.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public Optional<DeviceFamily> findByDisplayName(String displayName) {
    return em.createQuery(
            "select f from DeviceFamily f where f.displayName = :displayName",
            DeviceFamily.class)
        .setParameter("displayName", displayName)
        .getResultStream()
        .findFirst();
  }

  public List<String> listEuCategories(boolean useEu10, boolean standardOnly) {
    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(String.class);
    var root = cq.from(getPersistentClass());
    if (standardOnly) {
      cq.where(cb.isTrue(root.get(DeviceFamily_.standard)));
    }
    var path = root.get(useEu10 ? DeviceFamily_.categoryEu10 : DeviceFamily_.categoryEu6);
    cq.select(path).distinct(true);
    cq.orderBy(cb.asc(path));
    var tq = em.createQuery(cq);
    return tq.getResultList();
  }

  /**
   * Lists device categories according specific criteria.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
  public PagedResult<Long> listCountedCategories(DeviceFamilyFilter filter, Cursor cursor) {
    final var hcb = em.unwrap(Session.class).getCriteriaBuilder();
    var cq = hcb.createQuery(getPrimaryKeyClass());
    var root = cq.from(getPersistentClass());
    var predicates = new ArrayList<Predicate>();
    if (filter.isStandardOnly()) {
      predicates.add(hcb.isTrue(root.get(DeviceFamily_.standard)));
    }
    if (filter.getCategoryEu6() != null) {
      predicates.add(hcb.equal(root.get(DeviceFamily_.categoryEu6), filter.getCategoryEu6()));
    }
    if (filter.getCategoryEu10() != null) {
      predicates.add(hcb.equal(root.get(DeviceFamily_.categoryEu10), filter.getCategoryEu10()));
    }
    cq.where(hcb.and(predicates.toArray(new Predicate[0])));
    cq.orderBy(hcb.asc(root.get(DeviceFamily_.displayName)));
    return queryIdList(cq, root.get(DeviceFamily_.id), filter.getSortDir(), cursor);
  }

  /**
   * Lists device categories according specific criteria. Return either the total count or the list of matches.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
  public PagedResult<Long> listCategories(DeviceFamilyFilter filter, Cursor cursor) {
    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(cursor.isCountingQuery() ? Long.class : getPrimaryKeyClass());
    var root = cq.from(DeviceFamily.class);
    var predicates = new ArrayList<Predicate>();
    if (filter.getCategoryEu6() != null) {
      predicates.add(cb.equal(root.get(DeviceFamily_.categoryEu6), filter.getCategoryEu6()));
    }
    if (filter.getCategoryEu10() != null) {
      predicates.add(cb.equal(root.get(DeviceFamily_.categoryEu10), filter.getCategoryEu10()));
    }
    cq.where(cb.and(predicates.toArray(new Predicate[0])));
    Long totalCount = null;
    var results = Collections.<Long>emptyList();
    var idPath = root.get(DeviceFamily_.id);
    if (cursor.isCountingQuery()) {
      cq.select(cb.count(idPath));
      totalCount = em.createQuery(cq).getSingleResult();
    } else {
      cq.select(idPath);
      cq.orderBy((filter.getSortDir() == SortDirection.ASC) ? cb.asc(idPath) : cb.desc(idPath));
      var tq = em.createQuery(cq);
      tq.setFirstResult(cursor.getOffset());
      tq.setMaxResults(cursor.getMaxResults());
      results = tq.getResultList();
    }
    return new PagedResult<>(results, cursor, totalCount);
  }

}
