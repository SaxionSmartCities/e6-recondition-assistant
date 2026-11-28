package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.RuleType;

public record RuleWriteRequest(
        String ruleKey, RuleType ruleType, String displayName, String description,
        Boolean global, Long deviceFamilyId, Integer recordVersion) {}