package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.DeviceType;

@ApplicationScoped
@Typed(DeviceTypeDao.class)
public class DeviceTypeDao extends AbstractDao<DeviceType, Long> {

  @Inject private EntityManager em;

  public DeviceTypeDao() {
    super(DeviceType.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }
}
