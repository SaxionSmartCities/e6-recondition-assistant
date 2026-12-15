package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;

@ApplicationScoped
@Typed(ConfigurationSectionDao.class)
public class ConfigurationSectionDao extends AbstractDao<ConfigurationSection, Long> {
  @Inject private EntityManager em;

  public ConfigurationSectionDao() {
    super(ConfigurationSection.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public List<ConfigurationSection> findByVersion(Long versionId) {
    return em.createQuery(
            "select s from ConfigurationSection s where s.configurationVersion.id = :version order by s.sortOrder",
            ConfigurationSection.class)
        .setParameter("version", versionId)
        .getResultList();
  }

  public boolean definitionExists(Long versionId, String key, Long exceptId) {
    var query = em.createQuery(
            "select count(s) from ConfigurationSection s where s.configurationVersion.id = :version"
                + " and s.sectionDefinition.sectionKey = :key"
                + (exceptId == null ? "" : " and s.id <> :exceptId"),
            Long.class)
        .setParameter("version", versionId)
        .setParameter("key", key);
    if (exceptId != null) {
      query.setParameter("exceptId", exceptId);
    }
    return query.getSingleResult() > 0;
  }

  public boolean incrementVersion(ConfigurationSection section, int expectedVersion) {
    int updated = em.createQuery(
            "update ConfigurationSection s set s.version = s.version + 1 where s.id = :id and s.version = :version")
        .setParameter("id", section.getId())
        .setParameter("version", expectedVersion)
        .executeUpdate();
    if (updated == 1) {
      em.refresh(section);
    }
    return updated == 1;
  }
}