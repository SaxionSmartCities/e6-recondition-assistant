package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "approval_rule")
public class ApprovalRule {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "approval_rule_id_seq")
  @SequenceGenerator(
      name = "approval_rule_id_seq",
      sequenceName = "approval_rule_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "organization_id")
  private Organization organization;

  @Column(name = "scope_type", nullable = false)
  private String scopeType;

  @Column(name = "min_approver_role", nullable = false)
  private String minApproverRole;

  @Column(name = "requires_second_approval")
  private Boolean requiresSecondApproval = false;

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
