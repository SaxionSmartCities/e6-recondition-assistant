package nl.saxion.e6.recondition.service;

public class JobStartupException extends RuntimeException {
  private final String jobId;
  private final String code;
  private final boolean uncertain;

  public JobStartupException(String jobId, String code, String message, boolean uncertain) {
    super(message);
    this.jobId = jobId;
    this.code = code;
    this.uncertain = uncertain;
  }

  public String getJobId() { return jobId; }
  public String getCode() { return code; }
  public boolean isUncertain() { return uncertain; }
}
