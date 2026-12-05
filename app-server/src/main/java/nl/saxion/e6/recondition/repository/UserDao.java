package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.RoleType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.User_;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.Session;
import org.hibernate.graph.GraphSemantic;

@ApplicationScoped
@Typed(UserDao.class)
public class UserDao extends AbstractDao<User, Long> {

  @Inject private EntityManager em;

  public UserDao() {
    super(User.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public void flush() {
    em.flush();
  }

  public Optional<User> findByIssuerSubject(String graphName, String issuer, String subject) {
    var q = "select u from User u where u.issuer = :issuer and u.subject = :subject";
    var tq = em.createQuery(q, User.class);
    tq.setParameter("issuer", issuer);
    tq.setParameter("subject", subject);
    tq.setHint(GraphSemantic.LOAD.getJakartaHintName(), em.getEntityGraph(graphName));
    var results = tq.getResultList();
    if (results.size() > 1) {
      throw new IllegalStateException(
          String.format("Multiple users found for single user: %s %s", issuer, subject));
    }
    return Optional.ofNullable(results.isEmpty() ? null : results.getFirst());
  }

  public Optional<User> findByIssuerSubjectForUpdate(String issuer, String subject) {
    var results = em.createQuery(
            "select u from User u where u.issuer = :issuer and u.subject = :subject", User.class)
        .setParameter("issuer", issuer)
        .setParameter("subject", subject)
        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
        .getResultList();
    if (results.size() > 1) {
      throw new IllegalStateException(
          String.format("Multiple users found for single user: %s %s", issuer, subject));
    }
    return Optional.ofNullable(results.isEmpty() ? null : results.getFirst());
  }

  /** Returns active users with technician permissions in the given organization, ordered by name and ID. */
  public List<User> findActiveTechnicians(long organizationId) {
    return em.createQuery("select distinct u from User u join u.roles r where u.organization.id = :organizationId "
            + "and u.status = :status and lower(r) in :roles order by u.displayName, u.id", User.class)
        .setParameter("organizationId", organizationId)
        .setParameter("status", UserStatusType.ACTIVE)
        .setParameter("roles", List.of(RoleType.TECHNICIAN.getRolename(),
            RoleType.SUPERVISOR.getRolename(), RoleType.ADMINISTRATOR.getRolename()))
        .getResultList();
  }

  /**
   * Lists device categories according specific criteria and count the total numbe rof matches as
   * well.
   *
   * @param filter The filter criteria
   * @param cursor The position and size of the result set.
   * @return A list of device category IDs.
   */
  public PagedResult<Long> listCountedUsers(UserFilter filter, Cursor cursor) {
    final var hcb = em.unwrap(Session.class).getCriteriaBuilder();
    var cq = hcb.createQuery(getPrimaryKeyClass());
    var root = cq.from(getPersistentClass());
    //    var predicates = new ArrayList<Predicate>();
    //    cq.where(hcb.and(predicates.toArray(new Predicate[0])));
    return queryIdList(cq, root.get(User_.id), filter.getSortDir(), cursor);
  }
}
