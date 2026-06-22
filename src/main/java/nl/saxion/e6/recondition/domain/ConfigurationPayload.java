package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;
import nl.saxion.e6.recondition.domain.support.Audit;
import nl.saxion.e6.recondition.domain.support.AuditListener;
import nl.saxion.e6.recondition.domain.support.Auditable;

/** Stores the actual content of a configuration version as a JSON payload. */
@Entity
@Table(name = "configuration_payload")
@EntityListeners(AuditListener.class)
public class ConfigurationPayload extends AbstractIdentifiable<Long> implements Auditable {

  /** Unique identifier, sharing the same ID as the associated configuration version. */
  @Id
  @Column(name = "configuration_version_id")
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The configuration version this payload belongs to. */
  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_version_id",
      foreignKey = @ForeignKey(name = "fk_config_payload_version"))
  private ConfigurationVersion configurationVersion;

  /** The actual configuration data stored in JSON format. */
  @Column(name = "payload_json", nullable = false, columnDefinition = "jsonb")
  private String payloadJson;

  /** The version of the JSON schema used for the payload. */
  @Column(name = "schema_version", nullable = false)
  private String schemaVersion;

  /** Checksum of the payload to ensure data integrity. */
  private String checksum;

  /** Audit information for the payload. */
  @Embedded private Audit audit;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public ConfigurationVersion getConfigurationVersion() {
    return configurationVersion;
  }

  public void setConfigurationVersion(ConfigurationVersion configurationVersion) {
    this.configurationVersion = configurationVersion;
    this.id = configurationVersion.getId();
  }

  public String getPayloadJson() {
    return payloadJson;
  }

  public void setPayloadJson(String payloadJson) {
    this.payloadJson = payloadJson;
  }

  public String getSchemaVersion() {
    return schemaVersion;
  }

  public void setSchemaVersion(String schemaVersion) {
    this.schemaVersion = schemaVersion;
  }

  public String getChecksum() {
    return checksum;
  }

  public void setChecksum(String checksum) {
    this.checksum = checksum;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }
}
