package nl.saxion.e6.recondition.domain;

public enum WorkflowPhaseType {
  SAFETY_CHECK(RuleType.SAFETY_GATE),
  INSPECTION(RuleType.INSPECTION_POINT),
  ACTION(RuleType.APPROVED_ACTION);

  private final RuleType ruleType;

  WorkflowPhaseType(RuleType ruleType) {
    this.ruleType = ruleType;
  }

  public RuleType getRuleType() {
    return ruleType;
  }
}