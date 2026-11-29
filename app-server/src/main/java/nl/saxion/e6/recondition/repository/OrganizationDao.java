package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.entity.Organization;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
@Typed(OrganizationDao.class)
public class OrganizationDao extends AbstractDao<Organization, Long> {

  @Inject private EntityManager em;

  public OrganizationDao() {
    super(Organization.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public Optional<Organization> findByManagedId(String managedId) {
    var q = "select org from Organization org where org.managedId = :managedId";
    var tq = em.createQuery(q, Organization.class);
    tq.setParameter("managedId", managedId);
    var results = tq.getResultList();
    if (results.size() > 1) {
      throw new IllegalStateException(
          String.format("Multiple Organizations found for same ManagedId: %s", managedId));
    }
    return Optional.ofNullable(results.isEmpty() ? null : results.getFirst());
  }

  public List<Organization> listAll() {
    return em.createQuery("select org from Organization org order by org.displayName, org.id", Organization.class)
        .getResultList();
  }

}
