package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A device identified within an organization and associated with a device type. */
@Entity
@Table(name = "device")
public class Device {
  /** Generated device identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Identifier of the owning organization. */
  @Column(name = "organization_id", nullable = false, updatable = false) private long organizationId;
  /** Device identifier within the organization. */
  @Column(nullable = false, updatable = false) private String identifier;
  /** Identifier of the device type. */
  @Column(name = "device_type_id", nullable = false, updatable = false) private long deviceTypeId;

  protected Device() {}

  public Device(long organizationId, String identifier, long deviceTypeId) {
    this.organizationId = organizationId;
    this.identifier = identifier;
    this.deviceTypeId = deviceTypeId;
  }

  public Long getId() { return id; }
  public long getOrganizationId() { return organizationId; }
  public String getIdentifier() { return identifier; }
  public long getDeviceTypeId() { return deviceTypeId; }
}