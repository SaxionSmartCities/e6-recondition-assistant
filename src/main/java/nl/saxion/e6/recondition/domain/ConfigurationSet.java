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
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;

@Entity
@Table(
    name = "configuration_set",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"device_family_id", "organization_id", "scope_type"})
    })
public class ConfigurationSet {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_set_id_seq")
  @SequenceGenerator(
      name = "configuration_set_id_seq",
      sequenceName = "configuration_set_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "device_family_id", nullable = false)
  private DeviceFamily deviceFamily;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "organization_id")
  private Organization organization;

  @Column(nullable = false)
  private String name;

  @Column(name = "scope_type", nullable = false)
  private String scopeType;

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
