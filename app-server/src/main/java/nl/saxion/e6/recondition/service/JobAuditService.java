package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.JobAudit;
import nl.saxion.e6.recondition.repository.JobAuditDao;

@ApplicationScoped
public class JobAuditService {
  @Inject private JobAuthorization authorization;
  @Inject private JobAuditDao auditDao;

  public record EventInput(String eventId, String eventType, String detail) {}

  public record Event(String jobId, String eventId, long organizationId, String eventType,
                      String detail, String actorIssuer, String actorSubject, String recordedAt) {}

  @Transactional
  public void append(String jobId, EventInput input) {
    throw new ForbiddenException("Worker audit writes are disabled");
  }

  @Transactional
  public List<Event> list(String jobId) {
    if (blank(jobId)) {
      throw new BadRequestException("Job id required");
    }
    authorization.authorizeJob(jobId, false);
    long org = authorization.job(jobId, false).getOrganizationId();
    return auditDao.list(jobId, org).stream().map(event -> new Event(
        event.getId().jobId(), event.getId().eventId(), event.getOrganizationId(),
        event.getEventType(), event.getDetail(), event.getActorIssuer(), event.getActorSubject(),
        event.getRecordedAt().toString())).toList();
  }

  void appendHuman(nl.saxion.e6.recondition.domain.entity.Job job, nl.saxion.e6.recondition.domain.entity.User actor,
                   String type, String detail) {
    var event = new JobAudit(job.getId().toString(), java.util.UUID.randomUUID().toString(),
        job.getOrganizationId(), type, detail, actor.getIssuer(), actor.getSubject());
    if (!auditDao.insertIfAbsent(event)) throw new IllegalStateException("Duplicate audit event");
  }


  private boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
