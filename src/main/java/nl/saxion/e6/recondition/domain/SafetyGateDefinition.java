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
 * Stores the definition of a safety gate rule. Safety gates are mandatory observation-only checks
 * performed at the beginning of a workflow.
 */
@Entity
@Table(name = "safety_gate_definition")
public class SafetyGateDefinition {

  /** Unique identifier for the safety gate definition. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "safety_gate_definition_id_seq")
  @SequenceGenerator(
      name = "safety_gate_definition_id_seq",
      sequenceName = "safety_gate_definition_id_seq",
      allocationSize = 1)
  private Long id;

  /** Stable identifier for the safety gate across versions. */
  @Column(name = "gate_key", nullable = false)
  private String gateKey;

  /** The text of the question presented to the operator. */
  @Column(name = "question_text", nullable = false)
  private String questionText;

  /** The action to be taken if the safety gate is not passed (e.g., 'LOCK_JOB'). */
  @Column(name = "risk_action", nullable = false)
  private String riskAction;

  /** Detailed description or physical handling instructions if the gate fails. */
  private String description;

  /** Whether this safety gate is global and implicitly linked to all device families. */
  @Column(name = "is_global")
  private Boolean isGlobal = false;

  /** The organization that owns this proprietary safety gate, if not global. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_safety_gate_organization"))
  private Organization organization;

  /** Timestamp when the safety gate definition was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the safety gate definition was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getGateKey() {
    return gateKey;
  }

  public void setGateKey(String gateKey) {
    this.gateKey = gateKey;
  }

  public String getQuestionText() {
    return questionText;
  }

  public void setQuestionText(String questionText) {
    this.questionText = questionText;
  }

  public String getRiskAction() {
    return riskAction;
  }

  public void setRiskAction(String riskAction) {
    this.riskAction = riskAction;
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
