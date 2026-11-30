package nl.saxion.e6.recondition.service.dto;

import java.util.List;

import nl.saxion.e6.recondition.domain.OverrideModeType;

public record SectionWriteRequest(
        String sectionDefinitionKey,
        OverrideModeType overrideMode,
        Boolean required,
        Integer sortOrder,
        List<Long> ruleIds,
        Integer recordVersion) {
}