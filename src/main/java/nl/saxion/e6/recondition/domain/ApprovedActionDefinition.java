package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/**
 * Stores the definition of an approved corrective action that can be performed during
 * reconditioning. Examples include cleaning, reseating components, or replacing consumables.
 */
@Entity
@Table(name = "approved_action_definition")
public class ApprovedActionDefinition {

  /** Unique identifier for the approved action definition. */
  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "approved_action_definition_id_seq")
  @SequenceGenerator(
      name = "approved_action_definition_id_seq",
      sequenceName = "approved_action_definition_id_seq",
      allocationSize = 1)
  private Long id;

  /** Stable identifier for the action across versions. */
  @Column(name = "action_key", nullable = false)
  private String actionKey;

  /** Display name of the approved action. */
  @Column(nullable = false)
  private String name;

  /** Detailed description or instructions for the action. */
  private String description;

  /** Whether this action is globally available to all device families. */
  @Column(name = "is_global")
  private Boolean isGlobal = false;

  /** The organization that owns this proprietary action, if not global. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_approved_action_organization"))
  private Organization organization;

  /** Timestamp when the action definition was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the action definition was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getActionKey() {
    return actionKey;
  }

  public void setActionKey(String actionKey) {
    this.actionKey = actionKey;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public Boolean getIsGlobal() {
    return isGlobal;
  }

  public void setIsGlobal(Boolean global) {
    isGlobal = global;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
