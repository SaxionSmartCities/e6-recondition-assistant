package nl.saxion.e6.recondition.service.dto;

import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;

public record RuleWriteRequest(
        String ruleKey, RuleType ruleType, String displayName, String description,
        Boolean global, Long deviceFamilyId, Integer recordVersion,
        WorkflowSnapshot.HazardousAnswer hazardousAnswer,
        WorkflowSnapshot.EscalationPriority safetyPriority,
        Boolean scrapOnFailure,
        String handlingInstructions,
        Long riskCharacteristicId,
        Boolean resetRiskCharacteristic) {
    public RuleWriteRequest(String key, RuleType type, String name, String description,
            Boolean global, Long family, Integer version) {
        this(key, type, name, description, global, family, version, null, null, null, null, null, null);
    }
    public RuleWriteRequest(String key, RuleType type, String name, String description,
            Boolean global, Long family, Integer version,
            WorkflowSnapshot.HazardousAnswer hazardousAnswer,
            WorkflowSnapshot.EscalationPriority safetyPriority) {
        this(key, type, name, description, global, family, version, hazardousAnswer, safetyPriority, null, null, null, null);
    }
    public RuleWriteRequest(String key, RuleType type, String name, String description,
            Boolean global, Long family, Integer version,
            WorkflowSnapshot.HazardousAnswer hazardousAnswer,
            WorkflowSnapshot.EscalationPriority safetyPriority,
            Boolean scrapOnFailure,
            String handlingInstructions) {
        this(key, type, name, description, global, family, version, hazardousAnswer, safetyPriority, scrapOnFailure, handlingInstructions, null, null);
    }
}