package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.JobAudit;

@ApplicationScoped
public class JobAuditDao {
  @Inject private EntityManager em;

  public boolean insertIfAbsent(JobAudit event) {
    return parameters(em.createNativeQuery("insert into job_audit_event (job_id, event_id, organization_id, event_type, detail, actor_issuer, actor_subject) values (:job, :event, :org, :type, :detail, :issuer, :subject) on conflict (job_id, event_id) do nothing"), event)
        .executeUpdate() == 1;
  }

  public boolean matches(JobAudit event) {
    Number count = (Number) parameters(em.createNativeQuery("select count(*) from job_audit_event where job_id = :job and event_id = :event and organization_id = :org and event_type = :type and detail = :detail and actor_issuer = :issuer and actor_subject = :subject"), event).getSingleResult();
    return count.longValue() == 1;
  }

  public List<JobAudit> list(String jobId, long organizationId) {
    return em.createQuery("select a from JobAudit a where a.id.jobId = :job and a.organizationId = :org order by a.recordedAt, a.id.eventId", JobAudit.class)
        .setParameter("job", jobId).setParameter("org", organizationId).getResultList();
  }

  private jakarta.persistence.Query parameters(jakarta.persistence.Query query, JobAudit event) {
    return query.setParameter("job", event.getId().jobId()).setParameter("event", event.getId().eventId())
        .setParameter("org", event.getOrganizationId()).setParameter("type", event.getEventType())
        .setParameter("detail", event.getDetail()).setParameter("issuer", event.getActorIssuer())
        .setParameter("subject", event.getActorSubject());
  }
}