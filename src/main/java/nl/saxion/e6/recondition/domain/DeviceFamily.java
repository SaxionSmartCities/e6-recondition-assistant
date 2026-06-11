package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Represents a configurable device family (e.g., 'Vacuum Cleaners', 'Dishwashers'). Acts as the
 * base for defining reconditioning workflows and associated rules.
 */
@Entity
@Table(name = "device_family")
public class DeviceFamily {

  /** Unique identifier for the device family. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "device_family_id_seq")
  @SequenceGenerator(
      name = "device_family_id_seq",
      sequenceName = "device_family_id_seq",
      allocationSize = 1)
  private Long id;

  /** Stable unique code for the device family. */
  @Column(name = "family_code", nullable = false, unique = true)
  private String familyCode;

  /** Display name of the device family. */
  @Column(nullable = false)
  private String name;

  /** Detailed description of the device family. */
  private String description;

  /** Whether the device family is currently active and can be used for new jobs. */
  @Column(name = "is_active")
  private Boolean isActive = true;

  /** Set of safety gate definitions associated with this device family. */
  @ManyToMany
  @JoinTable(
      name = "safety_gate_device_family",
      joinColumns =
          @JoinColumn(
              name = "device_family_id",
              foreignKey = @ForeignKey(name = "fk_safety_gate_family_family")),
      inverseJoinColumns =
          @JoinColumn(
              name = "safety_gate_definition_id",
              foreignKey = @ForeignKey(name = "fk_safety_gate_family_definition")))
  private Set<SafetyGateDefinition> safetyGateDefinitions = new HashSet<>();

  /** Set of inspection point definitions associated with this device family. */
  @ManyToMany
  @JoinTable(
      name = "inspection_point_device_family",
      joinColumns =
          @JoinColumn(
              name = "device_family_id",
              foreignKey = @ForeignKey(name = "fk_inspection_point_family_family")),
      inverseJoinColumns =
          @JoinColumn(
              name = "inspection_point_definition_id",
              foreignKey = @ForeignKey(name = "fk_inspection_point_family_definition")))
  private Set<InspectionPointDefinition> inspectionPointDefinitions = new HashSet<>();

  /** Set of approved action definitions associated with this device family. */
  @ManyToMany
  @JoinTable(
      name = "approved_action_device_family",
      joinColumns =
          @JoinColumn(
              name = "device_family_id",
              foreignKey = @ForeignKey(name = "fk_approved_action_family_family")),
      inverseJoinColumns =
          @JoinColumn(
              name = "approved_action_definition_id",
              foreignKey = @ForeignKey(name = "fk_approved_action_family_definition")))
  private Set<ApprovedActionDefinition> approvedActionDefinitions = new HashSet<>();

  /** Timestamp when the device family was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the device family was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getFamilyCode() {
    return familyCode;
  }

  public void setFamilyCode(String familyCode) {
    this.familyCode = familyCode;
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

  public Boolean getIsActive() {
    return isActive;
  }

  public void setIsActive(Boolean active) {
    isActive = active;
  }

  public Set<SafetyGateDefinition> getSafetyGateDefinitions() {
    return safetyGateDefinitions;
  }

  public void setSafetyGateDefinitions(Set<SafetyGateDefinition> safetyGateDefinitions) {
    this.safetyGateDefinitions = safetyGateDefinitions;
  }

  public Set<InspectionPointDefinition> getInspectionPointDefinitions() {
    return inspectionPointDefinitions;
  }

  public void setInspectionPointDefinitions(
      Set<InspectionPointDefinition> inspectionPointDefinitions) {
    this.inspectionPointDefinitions = inspectionPointDefinitions;
  }

  public Set<ApprovedActionDefinition> getApprovedActionDefinitions() {
    return approvedActionDefinitions;
  }

  public void setApprovedActionDefinitions(
      Set<ApprovedActionDefinition> approvedActionDefinitions) {
    this.approvedActionDefinitions = approvedActionDefinitions;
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
