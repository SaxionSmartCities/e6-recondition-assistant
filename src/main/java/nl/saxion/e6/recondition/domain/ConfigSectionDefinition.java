package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;
import nl.saxion.e6.recondition.domain.support.Audit;
import nl.saxion.e6.recondition.domain.support.AuditListener;
import nl.saxion.e6.recondition.domain.support.Auditable;

/**
 * Defines a configuration section's type and its default mapping to a rule type. The name serves as
 * the primary identifier.
 */
@Entity
@Table(name = "config_section_definition")
@EntityListeners(AuditListener.class)
public class ConfigSectionDefinition extends AbstractIdentifiable<String> implements Auditable {

  /** The unique name of the section (e.g., 'safety-gate', 'visual-inspection'). */
  @Id
  @Column(name = "name", nullable = false)
  private String name;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The type of rule that this section is designed to hold. */
  @Enumerated(EnumType.STRING)
  @Column(name = "rule_type", nullable = false)
  private RuleType ruleType;

  /** Audit information for the section definition. */
  @Embedded private Audit audit;

  @Override
  public String getId() {
    return name;
  }

  @Override
  public void setId(String id) {
    this.name = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public RuleType getRuleType() {
    return ruleType;
  }

  public void setRuleType(RuleType ruleType) {
    this.ruleType = ruleType;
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
