package nl.saxion.e6.recondition.domain.projection;

import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.recondition.domain.JobStatus;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.StringJoiner;

/**
 * Domain model representing a summary of a reconditioning job for dashboard queues.
 */
public class JobSummary implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Identifier of the job A jobId is not necessarily unique.
     */
    protected String jobId;

    /**
     * Current workflow execution lifecycle status.
     */
    protected JobExecutionStatus executionStatus;

    /**
     * Timestamp when the job was started (i.e., scheduled).
     */
    protected Instant startTime;

    /**
     * Timestamp when the job was actually executed.
     */
    protected Instant executeTime;

    /**
     * Timestamp when the job was closed.
     */
    protected Instant closeTime;


    /**
     * Current lifecycle status of the job.
     */
    protected JobStatus jobStatus;

    /**
     * Unique device identifier / serial number.
     */
    protected String deviceId;

    /**
     * ID of the device type.
     */
    protected Long deviceTypeId;

    /**
     * ID of the device family. This is the zero-padded UNU key.
     */
    protected String deviceFamily;

    /**
     * ID of the operator.
     */
    protected Long assignedOperatorId;

    /**
     * ID of the organization.
     */
    protected Long organizationId;

    protected String currentSectionKey;
    protected String currentSection;

    public String getCurrentSectionKey() { return currentSectionKey; }
    public void setCurrentSectionKey(String currentSectionKey) { this.currentSectionKey = currentSectionKey; }
    public String getCurrentSection() { return currentSection; }
    public void setCurrentSection(String currentSection) { this.currentSection = currentSection; }

    /**
     * Default constructor.
     */
    public JobSummary() {
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }

    public JobExecutionStatus getExecutionStatus() {
        return executionStatus;
    }

    public void setExecutionStatus(JobExecutionStatus executionStatus) {
        this.executionStatus = executionStatus;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public void setStartTime(Instant startTime) {
        this.startTime = startTime;
    }

    public Instant getExecuteTime() {
        return executeTime;
    }

    public void setExecuteTime(Instant executeTime) {
        this.executeTime = executeTime;
    }

    public Instant getCloseTime() {
        return closeTime;
    }

    public void setCloseTime(Instant closeTime) {
        this.closeTime = closeTime;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public Long getDeviceTypeId() {
        return deviceTypeId;
    }

    public void setDeviceTypeId(Long deviceTypeId) {
        this.deviceTypeId = deviceTypeId;
    }


    public JobStatus getJobStatus() {
        return jobStatus;
    }

    public void setJobStatus(JobStatus status) {
        this.jobStatus = status;
    }

    public String getDeviceFamily() {
        return deviceFamily;
    }

    public void setDeviceFamily(String deviceFamily) {
        this.deviceFamily = deviceFamily;
    }

    public Long getAssignedOperatorId() {
        return assignedOperatorId;
    }

    public void setAssignedOperatorId(Long assignedOperatorId) {
        this.assignedOperatorId = assignedOperatorId;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    @Override
    public final boolean equals(Object o) {
        if (!(o instanceof JobSummary that)) {
            return false;
        }

        return jobId.equals(that.jobId) && startTime.equals(that.startTime);
    }

    @Override
    public int hashCode() {
        int result = jobId.hashCode();
        result = 31 * result + startTime.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return new StringJoiner(", ", JobSummary.class.getSimpleName() + "[", "]")
                .add("jobId='" + jobId + "'")
                .add("executionStatus=" + executionStatus)
                .add("startTime=" + startTime)
                .toString();
    }
}
