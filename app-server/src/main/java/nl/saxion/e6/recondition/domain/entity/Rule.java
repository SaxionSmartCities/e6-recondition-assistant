package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Stores the definition of a business rule for a specific section (e.g., Safety Gate, Inspection
 * Point, or Approved Action). Rules are reusable across different configuration versions and device
 * families.
 */
@Entity
@Table(name = "rule")
@EntityListeners(AuditListener.class)
public class Rule extends AbstractIdentifiable<Long> implements Auditable {

  /** Database identifier for this rule record. */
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

  /** Whether a defect requires a photo. */
  @Column(name = "photo_required", nullable = false)
  private boolean photoRequired;

  /** Whether an unacceptable outcome requires technician resolution. */
  @Column(name = "lock_job_on_unacceptable_outcome", nullable = false)
  private boolean lockJobOnUnacceptableOutcome = false;

  /** Whether an unacceptable result automatically triggers a safety stop; defaults to false. */
  @Column(name = "safety_related", nullable = false)
  private boolean safetyRelated;

  /** Whether an inspection defect can be repaired before retesting; null is treated as false. */
  @Column(name = "fixable")
  private Boolean fixable;

  /** Repair instructions presented for a fixable inspection defect, if provided. */
  @Column(name = "corrective_action")
  private String correctiveAction;

  /** Optional guidance replacing the shared message when an unacceptable result stops the job. */
  @Column(name = "locked_outcome_message", columnDefinition = "text")
  private String lockedOutcomeMessage;

  /** Display name or question text of the rule. */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** Detailed description or instructions for the rule. */
  private String description;


  /** Answer identified as hazardous for the rule. */
  @Enumerated(EnumType.STRING)
  @Column(name = "hazardous_answer")
  private WorkflowSnapshot.HazardousAnswer hazardousAnswer;

  /** Escalation priority associated with the rule's safety outcome. */
  @Enumerated(EnumType.STRING)
  @Column(name = "safety_priority")
  private WorkflowSnapshot.EscalationPriority safetyPriority;

  /** Whether failing this safety rule directly scraps the device instead of escalating. */
  @Column(name = "scrap_on_failure", nullable = false)
  private boolean scrapOnFailure = false;

  /** Physical handling instructions displayed when the rule fails. */
  @Column(name = "handling_instructions", columnDefinition = "text")
  private String handlingInstructions;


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

  /** Media references associated with this rule. */
  @OneToMany(mappedBy = "rule")
  private List<RuleMediaAsset> mediaReferences = new ArrayList<>();

  public List<RuleMediaAsset> getMediaReferences() {
    return mediaReferences;
  }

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

  public boolean getPhotoRequired() {
    return photoRequired;
  }

  public boolean isLockJobOnUnacceptableOutcome() {
    return lockJobOnUnacceptableOutcome;
  }

  public boolean isSafetyRelated() {
    return safetyRelated;
  }

  public void setSafetyRelated(boolean safetyRelated) {
    this.safetyRelated = safetyRelated;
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

  public String getLockedOutcomeMessage() {
    return lockedOutcomeMessage;
  }

  public void setLockedOutcomeMessage(String lockedOutcomeMessage) {
    this.lockedOutcomeMessage = lockedOutcomeMessage;
  }

  public void setPhotoRequired(boolean photoRequired) {
    this.photoRequired = photoRequired;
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

  public WorkflowSnapshot.HazardousAnswer getHazardousAnswer() { return hazardousAnswer; }
  public void setHazardousAnswer(WorkflowSnapshot.HazardousAnswer value) { hazardousAnswer = value; }
  public WorkflowSnapshot.EscalationPriority getSafetyPriority() { return safetyPriority; }
  public void setSafetyPriority(WorkflowSnapshot.EscalationPriority value) { safetyPriority = value; }

  public boolean isScrapOnFailure() {
    return scrapOnFailure;
  }

  public void setScrapOnFailure(boolean scrapOnFailure) {
    this.scrapOnFailure = scrapOnFailure;
  }

  public String getHandlingInstructions() {
    return handlingInstructions;
  }

  public void setHandlingInstructions(String handlingInstructions) {
    this.handlingInstructions = handlingInstructions;
  }

}
