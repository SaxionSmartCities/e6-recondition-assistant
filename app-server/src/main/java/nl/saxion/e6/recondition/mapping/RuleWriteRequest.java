package nl.saxion.e6.recondition.mapping;

import java.util.Map;
import nl.saxion.e6.recondition.domain.RuleType;

public record RuleWriteRequest(
        String ruleKey, RuleType ruleType, String displayName, String description,
        Map<String, Object> metadata, String schemaVersion, Boolean global,
        Long deviceFamilyId, Integer recordVersion) {}