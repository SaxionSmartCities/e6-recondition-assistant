package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;

@ApplicationScoped
@Typed(ConfigSectionDefinitionDao.class)
public class ConfigSectionDefinitionDao extends AbstractDao<ConfigSectionDefinition, String> {
  @Inject private EntityManager em;

  public ConfigSectionDefinitionDao() {
    super(String.class, ConfigSectionDefinition.class);
  }

  public List<ConfigSectionDefinition> listApplicable(Long organizationId) {
    if (organizationId == null) {
      return em.createQuery("select d from ConfigSectionDefinition d where d.organization is null order by d.sectionKey", ConfigSectionDefinition.class)
          .getResultList();
    }
    return em.createQuery("select d from ConfigSectionDefinition d where d.organization is null or d.organization.id = :organizationId order by d.sectionKey", ConfigSectionDefinition.class)
        .setParameter("organizationId", organizationId).getResultList();
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }
}