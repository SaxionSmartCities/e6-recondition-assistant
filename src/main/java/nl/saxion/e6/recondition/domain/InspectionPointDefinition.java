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
 * Stores the definition of an inspection point. Inspection points guide the operator through
 * checking specific parts of a device.
 */
@Entity
@Table(name = "inspection_point_definition")
public class InspectionPointDefinition {

  /** Unique identifier for the inspection point definition. */
  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "inspection_point_definition_id_seq")
  @SequenceGenerator(
      name = "inspection_point_definition_id_seq",
      sequenceName = "inspection_point_definition_id_seq",
      allocationSize = 1)
  private Long id;

  /** Stable unique identifier for the inspection point across versions. */
  @Column(name = "point_key", nullable = false)
  private String pointKey;

  /** Display name of the inspection point. */
  @Column(nullable = false)
  private String name;

  /** Instructions for the operator on how to perform the inspection. */
  private String instructions;

  /** Whether a photo is mandatory when reporting defects at this point. */
  @Column(name = "photo_required")
  private Boolean photoRequired = false;

  /** Whether this definition is global and can be reused across all families. */
  @Column(name = "is_global")
  private Boolean isGlobal = false;

  /** The organization that owns this proprietary definition, if not global. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_inspection_point_organization"))
  private Organization organization;

  /** Timestamp when the definition was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the definition was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getPointKey() {
    return pointKey;
  }

  public void setPointKey(String pointKey) {
    this.pointKey = pointKey;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getInstructions() {
    return instructions;
  }

  public void setInstructions(String instructions) {
    this.instructions = instructions;
  }

  public Boolean getPhotoRequired() {
    return photoRequired;
  }

  public void setPhotoRequired(Boolean photoRequired) {
    this.photoRequired = photoRequired;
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
