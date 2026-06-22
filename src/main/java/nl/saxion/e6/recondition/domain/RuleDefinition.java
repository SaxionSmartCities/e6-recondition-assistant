package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

import java.time.OffsetDateTime;

/**
 * Stores the definition of a business rule (Safety Gate, Inspection Point, or Approved Action).
 * Rules are reusable across different configuration versions and device families.
 */
@Entity
@Table(name = "rule_definition")
public class RuleDefinition extends AbstractIdentifiable<Long> {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "rule_definition_id_seq")
  @SequenceGenerator(
      name = "rule_definition_id_seq",
      sequenceName = "rule_definition_id_seq",
      allocationSize = 1)
  private Long id;

  //  /** Version of the record, maintained to detect concurrent updates. */
  //  @Version
  //  @Column(name = "version", nullable = false)
  //  private int version;

  /** Stable identifier for the rule across versions. */
  @Column(name = "rule_key", nullable = false)
  private String ruleKey;

  /** The type of business rule. */
  @Enumerated(EnumType.STRING)
  @Column(name = "rule_type", nullable = false)
  private RuleType ruleType;

  /** Display name or question text of the rule. */
  @Column(nullable = false)
  private String name;

  /** Detailed description or instructions for the rule. */
  private String description;

  /** Optional JSON metadata for type-specific properties (e.g., risk_action, photo_required). */
  @Column(name = "metadata", columnDefinition = "jsonb")
  private String metadata;

  /** Whether this rule is global and implicitly linked to all device families. */
  @Column(name = "is_global")
  private Boolean isGlobal = false;

  /** The organization that owns this proprietary rule, if not global. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_rule_definition_organization"))
  private Organization organization;

  /** Timestamp when the rule definition was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the rule definition was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getRuleKey() {
    return ruleKey;
  }

  public void setRuleKey(String ruleKey) {
    this.ruleKey = ruleKey;
  }

  public RuleType getRuleType() {
    return ruleType;
  }

  public void setRuleType(RuleType ruleType) {
    this.ruleType = ruleType;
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

  public String getMetadata() {
    return metadata;
  }

  public void setMetadata(String metadata) {
    this.metadata = metadata;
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
