package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import jakarta.persistence.Version;
import java.util.Map;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Stores the definition of a business rule for a specific section (e.g., Safety Gate, Inspection
 * Point, or Approved Action). Rules are reusable across different configuration versions and device
 * families.
 */
@Entity
@Table(name = "rule")
@EntityListeners(AuditListener.class)
public class Rule extends AbstractIdentifiable<Long> implements Auditable {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "rule_id_seq")
  @SequenceGenerator(name = "rule_id_seq", sequenceName = "rule_id_seq", allocationSize = 1)
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** Stable identifier for the rule across versions and organizations. */
  @Column(name = "rule_key", nullable = false)
  private String ruleKey;

  /** The type of business rule. */
  @Enumerated(EnumType.STRING)
  @Column(name = "rule_type", nullable = false)
  private RuleType ruleType;

  /** Display name or question text of the rule. */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** Detailed description or instructions for the rule. */
  private String description;

  /** Optional JSON metadata for type-specific properties (e.g., risk_action, photo_required). */
  @Column(name = "metadata", columnDefinition = "jsonb")
  @Convert(converter = JsonNodeConverter.class)
  @JdbcTypeCode(SqlTypes.JSON)
  private Map<String, Object> metadata;

  /** The version of the metadata schema used for this rule. */
  @Column(name = "schema_version")
  private String schemaVersion;

  /** Whether this rule is global and implicitly linked to all device families. */
  @Column(name = "global")
  private boolean global = false;

  /** Audit information for the rule definition. */
  @Embedded private Audit audit;

  /** The organization that owns this proprietary rule, if not global. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "organization_id", foreignKey = @ForeignKey(name = "fk_rule_organization"))
  private Organization organization;

  /** The device family associated with this rule. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "device_family_id", foreignKey = @ForeignKey(name = "fk_rule_device_family"))
  private DeviceFamily deviceFamily;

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

  public String getSchemaVersion() {
    return schemaVersion;
  }

  public void setSchemaVersion(String schemaVersion) {
    this.schemaVersion = schemaVersion;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String name) {
    this.displayName = name;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public Map<String, Object> getMetadata() {
    return metadata;
  }

  public void setMetadata(Map<String, Object> metadata) {
    this.metadata = metadata;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public DeviceFamily getDeviceFamily() {
    return deviceFamily;
  }

  public void setDeviceFamily(DeviceFamily deviceFamily) {
    this.deviceFamily = deviceFamily;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public int getVersion() {
    return version;
  }

  public boolean isGlobal() {
    return global;
  }

  public void setGlobal(boolean global) {
    this.global = global;
  }
}
