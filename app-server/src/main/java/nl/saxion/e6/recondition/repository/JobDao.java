package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.TypedQuery;
import nl.saxion.e6.recondition.domain.JobExecutionState;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Job;

@ApplicationScoped
public class JobDao {
  @Inject private EntityManager em;

  public Job save(Job job) { em.persist(job); return job; }

  public void flush() { em.flush(); }

  public Optional<Job> find(UUID id) { return Optional.ofNullable(em.find(Job.class, id)); }

  public Optional<Job> lock(UUID id) {
    return Optional.ofNullable(em.find(Job.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public boolean hasWorkflowRuntime(UUID id) {
    return !em.createNativeQuery("select 1 from job j where j.id = :job and (j.workflow_write_count > 0 "
            + "or exists (select 1 from workflow_runtime_state s where s.job_id = j.id) "
            + "or exists (select 1 from workflow_runtime_event e where e.job_id = j.id))")
        .setParameter("job", id).getResultList().isEmpty();
  }

  public Optional<Job> find(UUID id, long organizationId) {
    return em.createQuery("select j from Job j where j.id = :id and j.organizationId = :org", Job.class)
        .setParameter("id", id).setParameter("org", organizationId).getResultStream().findFirst();
  }

  public Optional<Job> lock(UUID id, long organizationId) {
    return em.createQuery("select j from Job j where j.id = :id and j.organizationId = :org", Job.class)
        .setParameter("id", id).setParameter("org", organizationId)
        .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst();
  }

  private static final List<String> CLOSED = List.of("COMPLETED", "SCRAPPED", "REJECTED", "FAILED");
  private static final String WORKFLOW = "(j.workflowWriteCount > 0 or exists (select p.id from ConfigurationPayload p"
      + " where p.id = j.configurationPayloadId and p.schemaVersion = 'workflow-snapshot/1')"
      + " or cast(sql('exists (select 1 from workflow_runtime_state s where s.job_id = ?)', j.id) as Boolean) = true"
      + " or cast(sql('exists (select 1 from workflow_runtime_event e where e.job_id = ?)', j.id) as Boolean) = true)";

  public long countQueue(JobFilter filter, boolean escalations) {
    var query = em.createQuery("select count(" + (escalations ? "e" : "j") + ")" + fromWhere(filter, escalations), Long.class);
    bind(query, filter, escalations);
    return query.getSingleResult();
  }

  public List<Object[]> queue(JobFilter filter, Cursor cursor, boolean escalations) {
    if (cursor.isCountingQuery()) return List.of();
    String selection = escalations ? "select j, d, e" : "select j, d";
    String order = escalations ? " order by e.recordedAt desc, e.id desc" : " order by j.createdAt desc, j.id desc";
    var query = em.createQuery(selection + fromWhere(filter, escalations) + order, Object[].class);
    bind(query, filter, escalations);
    long first = (long) cursor.getOffset() * cursor.getMaxResults();
    if (first > Integer.MAX_VALUE) return List.of();
    return query.setFirstResult((int) first).setMaxResults(cursor.getMaxResults()).getResultList();
  }

  private String fromWhere(JobFilter filter, boolean escalations) {
    StringBuilder sql = new StringBuilder(" from Job j, Device d");
    if (escalations) sql.append(", JobEscalationHistory e");
    sql.append(" where d.id = j.deviceId");
    sql.append(" and not ").append(WORKFLOW);
    if (escalations) sql.append(" and e.jobId = j.id and e.eventType = 'ESCALATED'");
    if (filter.getOrganizationId() != null) sql.append(" and j.organizationId = :org");
    if (filter.getOperatorId() != null) sql.append(" and j.operatorId = :operator");
    if (filter.getStatus() != null && !filter.getStatus().isEmpty()) sql.append(" and j.status in :statuses");
    JobExecutionState state = filter.getExecutionState();
    if (state != JobExecutionState.ALL) {
      if (escalations) {
        sql.append(state == JobExecutionState.CLOSED ? " and exists" : " and not exists");
        sql.append(" (select r.id from JobEscalationHistory r where r.jobId = e.jobId and r.eventType = 'RESOLVED' and r.id > e.id"
            + " and not exists (select n.id from JobEscalationHistory n where n.jobId = e.jobId and n.eventType = 'ESCALATED' and n.id > e.id and n.id < r.id))");
      } else {
        sql.append(state == JobExecutionState.CLOSED ? " and j.status in :closed" : " and j.status not in :closed");
      }
    }
    return sql.toString();
  }

  public List<Job> workflowQueue(long organizationId, long operatorId, int offset, int limit) {
    return em.createQuery("select j from Job j where j.organizationId = :org and j.operatorId = :operator"
            + " and " + WORKFLOW
            + " order by j.createdAt desc, j.id desc", Job.class)
        .setParameter("org", organizationId).setParameter("operator", operatorId)
        .setFirstResult(offset).setMaxResults(limit).getResultList();
  }

  private void bind(TypedQuery<?> query, JobFilter filter, boolean escalations) {
    if (filter.getOrganizationId() != null) query.setParameter("org", filter.getOrganizationId());
    if (filter.getOperatorId() != null) query.setParameter("operator", filter.getOperatorId());
    if (filter.getStatus() != null && !filter.getStatus().isEmpty())
      query.setParameter("statuses", filter.getStatus().stream().map(JobStatus::name).toList());
    if (!escalations && filter.getExecutionState() != JobExecutionState.ALL) query.setParameter("closed", CLOSED);
  }
}