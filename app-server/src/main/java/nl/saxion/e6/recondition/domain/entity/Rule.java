package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.*;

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
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import java.util.Objects;
import java.util.Set;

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

  @Convert(converter = UnacceptableResponseSetConverter.class)
  @Column(name = "unacceptable_response_override")
  private Set<UnacceptableOutcomeType> unacceptableResponseOverride;

  /** Specifies when a photo is required; defaults to unacceptable outcomes. */
  @Enumerated(EnumType.STRING)
  @Column(name = "photo_required", nullable = false)
  private PhotoRequiredType photoRequired = PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME;

  /** Whether an unacceptable outcome requires supervisor resolution. */
  @Column(name = "lock_job_on_unacceptable_outcome", nullable = false)
  private boolean lockJobOnUnacceptableOutcome = false;

  /** Whether an inspection defect can be repaired before retesting; null is treated as false. */
  @Column(name = "fixable")
  private Boolean fixable;

  /** Repair instructions presented for a fixable inspection defect, if provided. */
  @Column(name = "corrective_action")
  private String correctiveAction;

  /** Display name or question text of the rule. */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** Detailed description or instructions for the rule. */
  private String description;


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

  /** The risk characteristic checked by this rule, if applicable. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "risk_characteristic_id", foreignKey = @ForeignKey(name = "fk_rule_risk_characteristic"))
  private RiskCharacteristic riskCharacteristic;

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
    if (unacceptableResponseOverride != null
        && !optionsFor(ruleType).containsAll(unacceptableResponseOverride)) {
      throw new IllegalArgumentException("Override contains responses unavailable for the rule type");
    }
    this.ruleType = ruleType;
  }

  /** Returns the explicit override, or null when the rule type defaults apply. */
  public Set<UnacceptableOutcomeType> getUnacceptableResponseOverride() {
    return unacceptableResponseOverride == null ? null : Set.copyOf(unacceptableResponseOverride);
  }

  /** Returns the effective allowed responses, including rule type defaults. */
  public Set<UnacceptableOutcomeType> getAllowedUnacceptableResponses() {
    return unacceptableResponseOverride == null
        ? optionsFor(ruleType) : Set.copyOf(unacceptableResponseOverride);
  }

  /** Sets an explicit override; null restores the rule type defaults. */
  public void setAllowedUnacceptableResponses(Set<UnacceptableOutcomeType> responses) {
    if (responses != null && (responses.isEmpty() || responses.stream().anyMatch(Objects::isNull)
        || !optionsFor(ruleType).containsAll(responses))) {
      throw new IllegalArgumentException("Override must be a non-empty subset of responses for the rule type");
    }
    unacceptableResponseOverride = responses == null ? null : Set.copyOf(responses);
  }

  private static Set<UnacceptableOutcomeType> optionsFor(RuleType type) {
    return Set.of(outcomeOptionsFor(type));
  }

  public PhotoRequiredType getPhotoRequired() {
    return photoRequired;
  }

  public boolean isLockJobOnUnacceptableOutcome() {
    return lockJobOnUnacceptableOutcome;
  }

  public void setLockJobOnUnacceptableOutcome(boolean lockJobOnUnacceptableOutcome) {
    this.lockJobOnUnacceptableOutcome = lockJobOnUnacceptableOutcome;
  }

  public Boolean getFixable() {
    return fixable;
  }

  public void setFixable(Boolean fixable) {
    this.fixable = fixable;
  }

  public String getCorrectiveAction() {
    return correctiveAction;
  }

  public void setCorrectiveAction(String correctiveAction) {
    this.correctiveAction = correctiveAction;
  }

  public void setPhotoRequired(PhotoRequiredType photoRequired) {
    this.photoRequired = Objects.requireNonNull(photoRequired, "photoRequired");
  }

  /**
   * Returns candidate actions for an unacceptable result of this rule's type. These options do not
   * imply workflow support or policy approval. Scrapping safety-gated devices requires safe
   * handling; rejecting or scrapping an approved action depends on policy. Safety isolation remains
   * mandatory, and correction and retesting require an appropriate corrective action and fallback.
   *
   * @return a new array of candidates, or an empty array if the rule type is not set
   */
  @Transient
  public UnacceptableOutcomeType[] getUnacceptableOutcomeOptions() {
    return outcomeOptionsFor(ruleType);
  }

  private static UnacceptableOutcomeType[] outcomeOptionsFor(RuleType type) {
    if (type == null) {
      return new UnacceptableOutcomeType[0];
    }
    return switch (type) {
      case SAFETY_GATE -> new UnacceptableOutcomeType[] {
        UnacceptableOutcomeType.ESCALATE, UnacceptableOutcomeType.HOLD, UnacceptableOutcomeType.SCRAP
      };
      case INSPECTION_POINT -> new UnacceptableOutcomeType[] {
        UnacceptableOutcomeType.ESCALATE,
        UnacceptableOutcomeType.SCRAP,
        UnacceptableOutcomeType.CORRECT_AND_RETEST,
        UnacceptableOutcomeType.HOLD,
        UnacceptableOutcomeType.REJECT
      };
      case APPROVED_ACTION -> new UnacceptableOutcomeType[] {
        UnacceptableOutcomeType.ESCALATE,
        UnacceptableOutcomeType.HOLD,
        UnacceptableOutcomeType.REJECT,
        UnacceptableOutcomeType.SCRAP
      };
    };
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

  public RiskCharacteristic getRiskCharacteristic() {
    return riskCharacteristic;
  }

  public void setRiskCharacteristic(RiskCharacteristic riskCharacteristic) {
    this.riskCharacteristic = riskCharacteristic;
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
