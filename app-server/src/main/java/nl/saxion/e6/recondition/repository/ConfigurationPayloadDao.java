package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;

@ApplicationScoped
@Typed(ConfigurationPayloadDao.class)
public class ConfigurationPayloadDao extends AbstractDao<ConfigurationPayload, Long> {

  @Inject private EntityManager em;

  public ConfigurationPayloadDao() {
    super(ConfigurationPayload.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }
}
