package nl.saxion.e6.recondition.filter;

import java.util.List;
import nl.saxion.e6.recondition.domain.JobExecutionState;
import nl.saxion.e6.reconditioner.workflow.JobStatus;

public class JobFilter extends PeriodFilter {
    private JobExecutionState executionState = JobExecutionState.OPEN;
    List<JobStatus> status;
    Long operatorId;
    Long organizationId;

    public JobFilter() {
    }

    public JobFilter(String sortDir) {
        super(SortDirection.valueOf(sortDir, SortDirection.ASC));
    }

    public JobFilter(SortDirection sortDir) {
        super(sortDir);
    }

    public JobExecutionState getExecutionState() {
        return executionState;
    }

    public void setExecutionState(JobExecutionState executionState) {
        this.executionState = executionState == null ? JobExecutionState.OPEN : executionState;
    }


    public List<JobStatus> getStatus() {
        return status;
    }

    public void setStatus(List<JobStatus> status) {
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


    @Override
    public String toString() {
        var builder = new StringBuilder();
        builder.append("state=").append(executionState).append(" ");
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
        builder.append(super.toString());
        return builder.toString();
    }

}
