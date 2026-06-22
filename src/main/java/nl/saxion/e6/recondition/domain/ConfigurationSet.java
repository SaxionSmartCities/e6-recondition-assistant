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
import jakarta.persistence.UniqueConstraint;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

import java.time.OffsetDateTime;

/**
 * Represents a logical container for configuration versions related to a specific device family and
 * organization. Supports layered configuration by allowing global base configurations and
 * organization-specific overrides.
 */
@Entity
@Table(
    name = "configuration_set",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"device_family_id", "organization_id", "scope_type"})
    })
public class ConfigurationSet extends AbstractIdentifiable<Long> {

  /** Unique identifier for the configuration set. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_set_id_seq")
  @SequenceGenerator(
      name = "configuration_set_id_seq",
      sequenceName = "configuration_set_id_seq",
      allocationSize = 1)
  private Long id;

  /** The device family this configuration set applies to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "device_family_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_set_device_family"))
  private DeviceFamily deviceFamily;

  /** The organization this configuration set belongs to. Null for global base configurations. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_config_set_organization"))
  private Organization organization;

  /** Display name of the configuration set. */
  @Column(nullable = false)
  private String name;

  /** The scope type of the configuration set (e.g., 'GLOBAL', 'ORGANIZATION', 'SITE'). */
  @Column(name = "scope_type", nullable = false)
  private String scopeType;

  /** Timestamp when the configuration set was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  /** Timestamp when the configuration set was last updated. */
  @Column(name = "updated_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public DeviceFamily getDeviceFamily() {
    return deviceFamily;
  }

  public void setDeviceFamily(DeviceFamily deviceFamily) {
    this.deviceFamily = deviceFamily;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getScopeType() {
    return scopeType;
  }

  public void setScopeType(String scopeType) {
    this.scopeType = scopeType;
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
