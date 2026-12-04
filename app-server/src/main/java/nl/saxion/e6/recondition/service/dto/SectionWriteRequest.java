package nl.saxion.e6.recondition.service.dto;

import java.util.List;
import java.math.BigDecimal;

import nl.saxion.e6.recondition.domain.OverrideModeType;

public record SectionWriteRequest(
        String sectionDefinitionKey,
        OverrideModeType overrideMode,
        Boolean required,
        Integer sortOrder,
        List<Long> ruleIds,
        Integer recordVersion,
        BigDecimal scoreLowerCutoff,
        BigDecimal scoreUpperCutoff,
        Boolean scrapOnAllScoredRulesFail,
        List<SectionRuleWrite> ruleLinks,
        Boolean resetScoreCutoffs) {
    public SectionWriteRequest(String key, OverrideModeType mode, Boolean required, Integer order,
            List<Long> ids, Integer version) {
        this(key, mode, required, order, ids, version, null, null, null, null, null);
    }

    public SectionWriteRequest(String key, OverrideModeType mode, Boolean required, Integer order,
            List<Long> ids, Integer version, BigDecimal lower, BigDecimal upper, Boolean scrap,
            List<SectionRuleWrite> links) {
        this(key, mode, required, order, ids, version, lower, upper, scrap, links, null);
    }
}