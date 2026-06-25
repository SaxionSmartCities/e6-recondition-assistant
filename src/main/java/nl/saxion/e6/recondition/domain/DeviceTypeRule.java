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
@Table(name = "rule_device_type")
@EntityListeners(AuditListener.class)
public class DeviceTypeRule extends AbstractIdentifiable<DeviceTypeRuleId> implements Auditable {

  @EmbeddedId private DeviceTypeRuleId id;

  /** Audit information for the relationship. */
  @Embedded private Audit audit;

  @MapsId("deviceTypeId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "device_type_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rdt_device_type"))
  private DeviceType deviceType;

  @MapsId("ruleDefinitionId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rule_definition_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rdt_rule_definition"))
  private RuleDefinition ruleDefinition;

  @Override
  public DeviceTypeRuleId getId() {
    return id;
  }

  @Override
  public void setId(DeviceTypeRuleId id) {
    this.id = id;
  }

  public DeviceType getDeviceType() {
    return deviceType;
  }

  public void setDeviceType(DeviceType deviceType) {
    this.deviceType = deviceType;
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
