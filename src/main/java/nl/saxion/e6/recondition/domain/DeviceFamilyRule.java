package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/**
 * First-class entity representing the many-to-many relationship between DeviceFamily and
 * RuleDefinition.
 */
@Entity
@Table(name = "rule_device_family")
@EntityListeners(AuditListener.class)
public class DeviceFamilyRule extends AbstractIdentifiable<DeviceFamilyRuleId>
    implements Auditable {

  @EmbeddedId private DeviceFamilyRuleId id;

  /** Audit information for the relationship. */
  @Embedded private Audit audit;

  @MapsId("deviceFamilyId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "device_family_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_family_family"))
  private DeviceFamily deviceFamily;

  @MapsId("ruleDefinitionId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rule_definition_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_family_definition"))
  private RuleDefinition ruleDefinition;

  @Override
  public DeviceFamilyRuleId getId() {
    return id;
  }

  @Override
  public void setId(DeviceFamilyRuleId id) {
    this.id = id;
  }

  public DeviceFamily getDeviceFamily() {
    return deviceFamily;
  }

  public void setDeviceFamily(DeviceFamily deviceFamily) {
    this.deviceFamily = deviceFamily;
  }

  public RuleDefinition getRuleDefinition() {
    return ruleDefinition;
  }

  public void setRuleDefinition(RuleDefinition ruleDefinition) {
    this.ruleDefinition = ruleDefinition;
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
