package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import jakarta.persistence.TypedQuery;
import nl.saxion.e6.recondition.domain.JobExecutionState;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.projection.WorkflowDashboardRow;

@ApplicationScoped
public class JobDao {
  @Inject private EntityManager em;

  public long allocateId() {
    return ((Number) em.createNativeQuery("select nextval('public.job_id_seq')").getSingleResult()).longValue();
  }

  public Job save(Job job) { em.persist(job); return job; }

  public void flush() { em.flush(); }

  public Optional<Job> find(long id) { return Optional.ofNullable(em.find(Job.class, id)); }

  public Optional<Job> lock(long id) {
    return Optional.ofNullable(em.find(Job.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  public boolean hasWorkflowRuntime(long id) {
    return !em.createQuery("select j.id from Job j where j.id = :job and (j.workflowWriteCount > 0 "
            + "or exists (select s.jobId from JobWorkflowState s where s.jobId = j.id) "
            + "or exists (select e.id from JobWorkflowEvent e where e.job.id = j.id))", Long.class)
        .setParameter("job", id).getResultList().isEmpty();
  }

  public Optional<Job> find(long id, long organizationId) {
    return em.createQuery("select j from Job j where j.id = :id and j.organization.id = :org", Job.class)
        .setParameter("id", id).setParameter("org", organizationId).getResultStream().findFirst();
  }

  public boolean hasPayloadInOrganization(long payloadId, long organizationId) {
    return !em.createQuery("select j.id from Job j where j.configurationPayload.id = :payload and j.organization.id = :org", Long.class)
        .setParameter("payload", payloadId).setParameter("org", organizationId)
        .setMaxResults(1).getResultList().isEmpty();
  }

  public Optional<Job> lock(long id, long organizationId) {
    return em.createQuery("select j from Job j where j.id = :id and j.organization.id = :org", Job.class)
        .setParameter("id", id).setParameter("org", organizationId)
        .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst();
  }

  private static final List<JobStatus> CLOSED = List.of(JobStatus.COMPLETED, JobStatus.SCRAPPED, JobStatus.TERMINATED, JobStatus.FAILED);
  private static final String WORKFLOW = "(j.workflowWriteCount > 0 or exists (select p.id from ConfigurationPayload p"
      + " where p.id = j.configurationPayload.id and p.schemaVersion = 'workflow-snapshot/3')"
      + " or exists (select s.jobId from JobWorkflowState s where s.jobId = j.id)"
      + " or exists (select e.id from JobWorkflowEvent e where e.job.id = j.id))";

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
    sql.append(" where d.id = j.device.id");
    sql.append(" and not ").append(WORKFLOW);
    if (escalations) sql.append(" and e.jobId = j.id and e.eventType = 'ESCALATED'");
    if (filter.getOrganizationId() != null) sql.append(" and j.organization.id = :org");
    if (filter.getOperatorId() != null) sql.append(" and j.operator.id = :operator");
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

  public List<Job> workflowQueue(Long organizationId, int offset, int limit) {
    var query = em.createQuery("select j from Job j where " + WORKFLOW
            + (organizationId == null ? "" : " and j.organization.id = :org")
            + " order by j.createdAt desc, j.id desc", Job.class);
    if (organizationId != null) query.setParameter("org", organizationId);
    return query.setFirstResult(offset).setMaxResults(limit).getResultList();
  }

  private static final List<JobStatus> WORKFLOW_CLOSED = CLOSED;

  private String dashboardWhere(Long organizationId, Long operatorId, String view) {
    return " from Job j, Device d where d.id = j.device.id and " + WORKFLOW
        + (organizationId == null ? "" : " and j.organization.id = :org")
        + (operatorId == null ? "" : " and j.operator.id = :operator")
        + switch (view) {
          case "active" -> " and j.status not in :closed";
          case "completed" -> " and j.status in :closed";
          case "escalated" -> " and j.status = :escalated";
          default -> throw new IllegalArgumentException("Invalid dashboard view");
        };
  }

  private void bindDashboard(TypedQuery<?> query, Long organizationId, Long operatorId, String view) {
    if (organizationId != null) query.setParameter("org", organizationId);
    if (operatorId != null) query.setParameter("operator", operatorId);
    if (view.equals("escalated")) query.setParameter("escalated", JobStatus.ESCALATED);
    else query.setParameter("closed", WORKFLOW_CLOSED);
  }

  public List<WorkflowDashboardRow> dashboardQueue(Long organizationId, Long operatorId, String view, int offset, int limit) {
    var query = em.createQuery("select new " + WorkflowDashboardRow.class.getName() + "(j, d, "
        + "(select t.deviceFamily.id from DeviceType t where t.id = d.deviceTypeId), j.operator.displayName, "
        + "(select max(e.recordedAt) from JobWorkflowEvent e where e.job.id = j.id))"
        + dashboardWhere(organizationId, operatorId, view)
        + " order by j.createdAt desc, j.id desc", WorkflowDashboardRow.class);
    bindDashboard(query, organizationId, operatorId, view);
    return query.setFirstResult(offset).setMaxResults(limit).getResultList();
  }

  public long dashboardCount(Long organizationId, Long operatorId, String view) {
    var query = em.createQuery("select count(j)" + dashboardWhere(organizationId, operatorId, view), Long.class);
    bindDashboard(query, organizationId, operatorId, view);
    return query.getSingleResult();
  }

  private void bind(TypedQuery<?> query, JobFilter filter, boolean escalations) {
    if (filter.getOrganizationId() != null) query.setParameter("org", filter.getOrganizationId());
    if (filter.getOperatorId() != null) query.setParameter("operator", filter.getOperatorId());
    if (filter.getStatus() != null && !filter.getStatus().isEmpty())
      query.setParameter("statuses", filter.getStatus());
    if (!escalations && filter.getExecutionState() != JobExecutionState.ALL) query.setParameter("closed", CLOSED);
  }
}