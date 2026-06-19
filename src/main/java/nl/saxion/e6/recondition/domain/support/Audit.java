package nl.saxion.e6.recondition.domain.support;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import nl.saxion.e6.recondition.domain.User;

@Embeddable
public class Audit extends AuditCreate {

  /** Modification time of the record. Set by the AuditingEntityListener. */
  @Column(name = "modified_at")
  private Instant modifiedAt;

  /** Modifier of the record. Will be supplied by the AuditingEntityListener. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "modified_by", foreignKey = @ForeignKey(name = "modified_user_fk"))
  private User modifiedBy;

  public Instant getModifiedAt() {
    return modifiedAt;
  }

  public void setModifiedAt(Instant modifiedAt) {
    this.modifiedAt = modifiedAt;
  }
}
