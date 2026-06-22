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
import jakarta.persistence.Version;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

import java.time.OffsetDateTime;

/**
 * Defines approval requirements for configuration changes. Supports configurable approval rules
 * such as the four-eyes principle.
 */
@Entity
@Table(name = "approval_rule")
public class ApprovalRule extends AbstractIdentifiable<Long> {

  /** Unique identifier for the approval rule. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "approval_rule_id_seq")
  @SequenceGenerator(
      name = "approval_rule_id_seq",
      sequenceName = "approval_rule_id_seq",
      allocationSize = 1)
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The organization this rule applies to. If null, it may be a global rule. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_approval_rule_organization"))
  private Organization organization;

  /** The scope type the rule applies to (e.g., 'GLOBAL', 'ORGANIZATION', 'SITE'). */
  @Column(name = "scope_type", nullable = false)
  private String scopeType;

  /** The minimum role required to approve a configuration change under this rule. */
  @Column(name = "min_approver_role", nullable = false)
  private String minApproverRole;

  /** Whether a second approval from a different user is required (four-eyes principle). */
  @Column(name = "requires_second_approval")
  private Boolean requiresSecondApproval = false;

  /** Timestamp when the approval rule was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getScopeType() {
    return scopeType;
  }

  public void setScopeType(String scopeType) {
    this.scopeType = scopeType;
  }

  public String getMinApproverRole() {
    return minApproverRole;
  }

  public void setMinApproverRole(String minApproverRole) {
    this.minApproverRole = minApproverRole;
  }

  public Boolean getRequiresSecondApproval() {
    return requiresSecondApproval;
  }

  public void setRequiresSecondApproval(Boolean requiresSecondApproval) {
    this.requiresSecondApproval = requiresSecondApproval;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
