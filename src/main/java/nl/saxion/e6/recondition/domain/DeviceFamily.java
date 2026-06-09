package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Table(name = "device_family")
public class DeviceFamily {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "device_family_id_seq")
  @SequenceGenerator(
      name = "device_family_id_seq",
      sequenceName = "device_family_id_seq",
      allocationSize = 1)
  private Long id;

  @Column(name = "family_code", nullable = false, unique = true)
  private String familyCode;

  @Column(nullable = false)
  private String name;

  private String description;

  @Column(name = "is_active")
  private Boolean isActive = true;

  @ManyToMany
  @JoinTable(
      name = "safety_gate_device_family",
      joinColumns = @JoinColumn(name = "device_family_id"),
      inverseJoinColumns = @JoinColumn(name = "safety_gate_definition_id"))
  private Set<SafetyGateDefinition> safetyGateDefinitions = new HashSet<>();

  @ManyToMany
  @JoinTable(
      name = "inspection_point_device_family",
      joinColumns = @JoinColumn(name = "device_family_id"),
      inverseJoinColumns = @JoinColumn(name = "inspection_point_definition_id"))
  private Set<InspectionPointDefinition> inspectionPointDefinitions = new HashSet<>();

  @ManyToMany
  @JoinTable(
      name = "approved_action_device_family",
      joinColumns = @JoinColumn(name = "device_family_id"),
      inverseJoinColumns = @JoinColumn(name = "approved_action_definition_id"))
  private Set<ApprovedActionDefinition> approvedActionDefinitions = new HashSet<>();

  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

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
