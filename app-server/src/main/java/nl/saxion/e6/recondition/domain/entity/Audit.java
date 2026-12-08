package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;

/** Creation and modification information embedded in an auditable entity. */
@Embeddable
public class Audit {

  /** Creation time of the record. Set by the AuditingEntityListener. */
  @Column(name = "created_at", nullable = false, insertable = true, updatable = false)
  private Instant createdAt;

  /** Creator of the record. Will be supplied by the AuditingEntityListener. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "created_by",
      foreignKey = @ForeignKey(name = "created_user_fk"),
      nullable = false,
      insertable = true,
      updatable = false)
  private User createdBy;

  /** Modification time of the record. Set by the AuditingEntityListener. */
  @Column(name = "modified_at")
  private Instant modifiedAt;

  /** Modifier of the record. Will be supplied by the AuditingEntityListener. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "modified_by", foreignKey = @ForeignKey(name = "modified_user_fk"))
  private User modifiedBy;

  public User getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(User createdBy) {
    this.createdBy = createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getModifiedAt() {
    return modifiedAt;
  }

  public void setModifiedAt(Instant modifiedAt) {
    this.modifiedAt = modifiedAt;
  }

  public User getModifiedBy() {
    return modifiedBy;
  }

  public void setModifiedBy(User modifiedBy) {
    this.modifiedBy = modifiedBy;
  }
}
