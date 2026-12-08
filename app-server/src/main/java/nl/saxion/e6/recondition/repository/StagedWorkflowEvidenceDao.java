package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.NoResultException;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidence;
import nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidenceLock;
import nl.saxion.e6.recondition.domain.entity.User;

@ApplicationScoped
public class StagedWorkflowEvidenceDao {
  @Inject EntityManager em;

  public record Entry(UUID id, long organizationId, long actorId, String startToken, Long jobId,
      EvidenceContext context, String contentType, String sha256, Long fileId, Long expectedRevision,
      Long resultRevision) {}

  public boolean reserve(Entry e) {
    // Serialize even absent IDs, so concurrent retries cannot both reserve the same ID.
    int bucket = Math.floorMod(e.id().hashCode(), 256);
    if (em.find(StagedWorkflowEvidenceLock.class, bucket, LockModeType.PESSIMISTIC_WRITE) == null)
      throw new IllegalStateException("Evidence reservation lock missing");
    if (em.find(StagedWorkflowEvidence.class, e.id()) != null) return false;
    em.persist(new StagedWorkflowEvidence(e.id(), em.getReference(Organization.class, e.organizationId()),
        em.getReference(User.class, e.actorId()), e.startToken(),
        e.jobId() == null ? null : em.getReference(Job.class, e.jobId()), e.context(), e.contentType(),
        e.sha256(), e.fileId() == null ? null : em.getReference(FileDescriptor.class, e.fileId()), e.expectedRevision(),
        e.resultRevision()));
    return true;
  }

  public Entry find(UUID id) {
    var e = em.find(StagedWorkflowEvidence.class, id);
    if (e == null) throw new NoResultException();
    return new Entry(e.getId(), e.getOrganization().getId(), e.getActor().getId(), e.getStartToken(),
        e.getJob() == null ? null : e.getJob().getId(), e.getContext(), e.getContentType(), e.getSha256(),
        e.getFile() == null ? null : e.getFile().getId(), e.getExpectedRevision(),
        e.getResultRevision());
  }

  public void complete(UUID id, long fileId, Long revision) {
    var e = em.find(StagedWorkflowEvidence.class, id);
    if (e == null) throw new NoResultException();
    e.complete(em.getReference(FileDescriptor.class, fileId), revision);
  }
}