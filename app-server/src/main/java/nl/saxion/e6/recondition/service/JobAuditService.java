package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;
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
    var token = authorization.worker();
    String issuer = token.getIssuer();
    String subject = token.getSubject();
    if (blank(jobId) || jobId.length() > 255 || input == null || blank(input.eventId())
        || input.eventId().length() > 255 || blank(input.eventType())
        || input.eventType().length() > 100 || input.detail() == null) {
      throw new BadRequestException("Invalid audit event");
    }
    var job = authorization.job(jobId, true);
    authorization.requireLegacyJob(job);
    long organizationId = job.getOrganizationId();
    JobAudit event = new JobAudit(jobId, input.eventId(), organizationId, input.eventType(),
        input.detail(), issuer, subject);
    if (!auditDao.insertIfAbsent(event) && !auditDao.matches(event)) {
      throw new ClientErrorException("Audit event id already used", Response.Status.CONFLICT);
    }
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
