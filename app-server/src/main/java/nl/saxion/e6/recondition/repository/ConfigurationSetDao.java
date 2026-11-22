package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.ConfigurationSet;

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
}