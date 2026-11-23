package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;

@ApplicationScoped
@Typed(ConfigSectionDefinitionDao.class)
public class ConfigSectionDefinitionDao extends AbstractDao<ConfigSectionDefinition, String> {
  @Inject private EntityManager em;

  public ConfigSectionDefinitionDao() {
    super(String.class, ConfigSectionDefinition.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }
}