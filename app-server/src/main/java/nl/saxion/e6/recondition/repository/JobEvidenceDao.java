package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.projection.StoredEvidence;

@ApplicationScoped
public class JobEvidenceDao {
  @Inject private EntityManager em;


  public void insertIfAbsent(String id, long jobId, long organizationId, long actorId,
                             String contentType, String sha, byte[] bytes) {
    em.createNativeQuery("insert into job_evidence (evidence_id, job_id, organization_id, created_by, content_type, content_sha256, content_bytes) values (:id, :job, :org, :actor, :type, :sha, :bytes) on conflict (evidence_id) do nothing")
        .setParameter("id", id).setParameter("job", jobId).setParameter("org", organizationId)
        .setParameter("actor", actorId).setParameter("type", contentType)
        .setParameter("sha", sha).setParameter("bytes", bytes).executeUpdate();
  }

  public Optional<StoredEvidence> find(String id) {
    List<?> rows = em.createNativeQuery("select job_id, organization_id, content_type, content_sha256, content_bytes from job_evidence where evidence_id = :id")
        .setParameter("id", id).getResultList();
    if (rows.isEmpty()) return Optional.empty();
    Object[] row = (Object[]) rows.get(0);
    return Optional.of(new StoredEvidence(((Number) row[0]).longValue(), ((Number) row[1]).longValue(),
        (String) row[2], (String) row[3], (byte[]) row[4]));
  }
}