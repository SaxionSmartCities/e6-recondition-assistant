package nl.saxion.e6.recondition.service.dto;

import java.math.BigDecimal;

public record SectionRuleWrite(Long ruleId, BigDecimal scoreWeight) {}