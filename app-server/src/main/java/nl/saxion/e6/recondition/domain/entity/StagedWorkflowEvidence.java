package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;

/**
 * A photo staged for a workflow action, scoped to the uploading organization and actor.
 * Pre-start intake uploads use a start token; uploads for an existing job use the job and its
 * expected revision. The intended context identifies the type of action the photo can support.
 * The file reference is absent while the upload is being reserved and is set on completion.
 */
@Entity
@Table(name = "staged_workflow_evidence")
public class StagedWorkflowEvidence {
  /** Client-supplied identifier used to identify and retry the upload. */
  @Id @Column(name = "evidence_id") private UUID id;
  /** Organization that owns the upload scope. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "organization_id", nullable = false) private Organization organization;
  /** User who staged the photo. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false) private User actor;
  /** Start token identifying the pre-start intake scope, or null for a job-scoped upload. */
  @Column(name = "start_token") private String startToken;
  /** Existing job for a job-scoped upload, or null for a pre-start upload. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "job_id") private Job job;
  /** Intended workflow action context: intake, defect, or final disposition. */
  @Enumerated(EnumType.STRING)
  @Column(name = "context", nullable = false) private EvidenceContext context;
  /** Validated media type of the photo. */
  @Column(name = "content_type", nullable = false) private String contentType;
  /** SHA-256 digest of the photo bytes, used to identify matching retries. */
  @Column(name = "sha256", nullable = false) private String sha256;
  /** Stored photo descriptor, null until the upload reservation is completed. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "file_id") private FileDescriptor file;
  /** Job revision supplied with the upload, or null for a pre-start upload. */
  @Column(name = "expected_revision") private Long expectedRevision;
  /** Job revision after the upload, or null before completion or for a pre-start upload. */
  @Column(name = "result_revision") private Long resultRevision;

  protected StagedWorkflowEvidence() {}

  public StagedWorkflowEvidence(UUID id, Organization organization, User actor, String startToken,
      Job job, EvidenceContext context, String contentType, String sha256, FileDescriptor file,
      Long expectedRevision, Long resultRevision) {
    this.id = id;
    this.organization = organization;
    this.actor = actor;
    this.startToken = startToken;
    this.job = job;
    this.context = context;
    this.contentType = contentType;
    this.sha256 = sha256;
    this.file = file;
    this.expectedRevision = expectedRevision;
    this.resultRevision = resultRevision;
  }

  public UUID getId() { return id; }
  public Organization getOrganization() { return organization; }
  public User getActor() { return actor; }
  public String getStartToken() { return startToken; }
  public Job getJob() { return job; }
  public EvidenceContext getContext() { return context; }
  public String getContentType() { return contentType; }
  public String getSha256() { return sha256; }
  public FileDescriptor getFile() { return file; }
  public Long getExpectedRevision() { return expectedRevision; }
  public Long getResultRevision() { return resultRevision; }

  /**
   * Completes the reservation with its stored file and, for job-scoped uploads, the resulting
   * job revision.
   *
   * @param file stored photo descriptor
   * @param resultRevision revision after the upload, or null for a pre-start upload
   */
  public void complete(FileDescriptor file, Long resultRevision) {
    this.file = file;
    this.resultRevision = resultRevision;
  }
}