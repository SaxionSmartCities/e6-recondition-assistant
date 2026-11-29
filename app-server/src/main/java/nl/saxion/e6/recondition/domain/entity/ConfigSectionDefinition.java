package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.*;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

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
  @Column(name = "section_key", nullable = false)
  private String sectionKey;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The type of rule that this section is designed to hold. */
  @Enumerated(EnumType.STRING)
  @Column(name = "rule_type", nullable = false)
  private RuleType ruleType;

  /** The unique name of the section (e.g., 'safety-gate', 'visual-inspection'). */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** Audit information for the section definition. */
  @Embedded private Audit audit;

  /**
   * The organization this configuration set definition belongs to. Null for global base
   * definitions.
   */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_config_set_organization"))
  private Organization organization;

  @Override
  public String getId() {
    return sectionKey;
  }

  @Override
  public void setId(String id) {
    this.sectionKey = id;
  }

  public String getSectionKey() {
    return sectionKey;
  }

  public void setSectionKey(String key) {
    this.sectionKey = key;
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

  public int getVersion() {
    return version;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  @Override
  public String toString() {
    final StringBuffer sb = new StringBuffer("ConfigSectionDefinition{");
    sb.append("sectionKey='").append(sectionKey).append('\'');
    sb.append('}');
    return sb.toString();
  }
}
