package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.security.SecurityIdentity;

@ApplicationScoped
@Typed(ConfigurationPayloadDao.class)
public class ConfigurationPayloadDao extends AbstractDao<ConfigurationPayload, Long> {

  @Inject private EntityManager em;
  @Inject private SecurityIdentity identity;

  public ConfigurationPayloadDao() {
    super(ConfigurationPayload.class);
  }

  @Override
  protected EntityManager getEntityManager() {
    return em;
  }

  public Optional<ConfigurationPayload> findByChecksum(String checksum) {
    return em.createQuery("select p from ConfigurationPayload p where p.checksum = :checksum", ConfigurationPayload.class)
        .setParameter("checksum", checksum).getResultStream().findFirst();
  }

  public ConfigurationPayload insertIfAbsent(String json, String schemaVersion, String checksum) {
    em.createNativeQuery("insert into configuration_payload (payload, schema_version, checksum, record_version, created_at, created_by) values (:payload, :schema, :checksum, 0, current_timestamp, :userId) on conflict (checksum) do nothing")
        .setParameter("payload", json)
        .setParameter("schema", schemaVersion)
        .setParameter("checksum", checksum)
        .setParameter("userId", identity.getRealUser().getId())
        .executeUpdate();
    return findByChecksum(checksum).orElseThrow();
  }
}
