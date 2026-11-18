package nl.saxion.e6.recondition.filter;

import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.reconditioner.workflow.JobStatus;

public class JobFilter extends PeriodFilter {
    JobExecutionStatus executionStatus;
    JobStatus status;
    Long operatorId;
    Long organizationId;
    Boolean includeClosed;
    Boolean escalated;

    public JobFilter() {
    }

    public JobFilter(String sortDir) {
        super(SortDirection.valueOf(sortDir, SortDirection.ASC));
    }

    public JobFilter(SortDirection sortDir) {
        super(sortDir);
    }

    public JobExecutionStatus getExecutionStatus() {
        return executionStatus;
    }

    public void setExecutionStatus(JobExecutionStatus executionStatus) {
        this.executionStatus = executionStatus;
    }

    public JobStatus getStatus() {
        return status;
    }

    public void setStatus(JobStatus status) {
        this.status = status;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    public Boolean getIncludeClosed() {
        return includeClosed;
    }

    public void setIncludeClosed(Boolean includeClosed) {
        this.includeClosed = includeClosed;
    }

    public Boolean getEscalated() {
        return escalated;
    }

    public void setEscalated(Boolean escalated) {
        this.escalated = escalated;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        if (executionStatus != null) {
            builder.append("es=");
            builder.append(executionStatus);
            builder.append(" ");
        }
        if (status != null) {
            builder.append("js=");
            builder.append(status);
            builder.append(" ");
        }
        if (operatorId != null) {
            builder.append("op=");
            builder.append(operatorId);
            builder.append(" ");
        }
        if (organizationId != null) {
            builder.append("or=");
            builder.append(organizationId);
            builder.append(" ");
        }
        if (includeClosed != null) {
            builder.append("ic=");
            builder.append(includeClosed);
            builder.append(" ");
        }
        if (escalated != null) {
            builder.append("es=");
            builder.append(escalated);
            builder.append(" ");
        }
        builder.append(super.toString());
        return builder.toString();
    }

}
