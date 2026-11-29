package nl.saxion.e6.recondition.domain.support;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import nl.saxion.e6.recondition.domain.User;

@Embeddable
public class AuditCreate {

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
}
