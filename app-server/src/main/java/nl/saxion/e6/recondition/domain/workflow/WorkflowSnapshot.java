package nl.saxion.e6.recondition.domain.workflow;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;

/**
 * An independent, ordered effective configuration and its exact source versions.
 */
public record WorkflowSnapshot(
        int formatVersion, List<SourceConfiguration> sourceConfigurations, List<Section> sections,
        Map<String, String> statusInstructions,
        boolean intakePhotoRequired, boolean finalPhotoRequired) {
    public static final int FORMAT_VERSION = 3;

    public WorkflowSnapshot {
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalArgumentException("Invalid snapshot format version");
        }
        sourceConfigurations = List.copyOf(sourceConfigurations);
        if (sourceConfigurations.isEmpty() || sourceConfigurations.size() > 2) {
            throw new IllegalArgumentException("At least one source is required");
        }
        sections = List.copyOf(sections);
        statusInstructions = statusInstructions == null ? Map.of() : Map.copyOf(statusInstructions);
        var identities = new HashSet<String>();
        for (Section section : sections) {
            if (!identities.add(section.occurrenceId())) {
                throw new IllegalArgumentException("Duplicate section occurrence identity");
            }
        }
    }


    public record SourceConfiguration(Long id, Integer versionNumber, ConfigVersionStateType status,
                                      SourceConfigurationSet configurationSet) {}

    public record SourceConfigurationSet(Long id, String displayName, ConfigSetScopeType scopeType) {}

    public record Section(
            String occurrenceId,
            String sectionKey,
            String displayName,
            WorkflowPhaseType phase,
            List<Rule> rules,
            BigDecimal scrapCutoff,
            BigDecimal escalationCutoff,
            Boolean scrapOnAllScoredRulesFail) {
        public Section {
            if (scrapOnAllScoredRulesFail == null) {
                scrapOnAllScoredRulesFail = true;
            }
            requireText(occurrenceId, "occurrenceId");
            requireText(sectionKey, "sectionKey");
            Objects.requireNonNull(displayName, "displayName");
            Objects.requireNonNull(phase, "phase");
            rules = List.copyOf(rules);
            var identities = new HashSet<String>();
            for (Rule rule : rules) {
                if (!identities.add(rule.ruleId())) {
                    throw new IllegalArgumentException("Duplicate rule identity in section occurrence");
                }
            }
            boolean scored = rules.stream().anyMatch(rule -> rule.type() != RuleType.SAFETY_GATE
                    && rule.weight() != null && rule.weight().signum() > 0);
            if ((scrapCutoff == null) != (escalationCutoff == null)
                    || (scored && scrapCutoff == null)) {
                throw new IllegalArgumentException("Section requires a pair of cutoffs");
            }
            if (scrapCutoff != null && (scrapCutoff.signum() < 0
                    || scrapCutoff.compareTo(escalationCutoff) > 0
                    || escalationCutoff.compareTo(BigDecimal.TEN) > 0)) {
                throw new IllegalArgumentException("Invalid section cutoffs");
            }
        }
    }

    public record Rule(
            String ruleId, RuleType type, String displayName, String instructions, BigDecimal weight,
            HazardousAnswer hazardousAnswer, EscalationPriority safetyPriority, boolean photoRequired,
            boolean scrapOnFailure, String handlingInstructions) {
        public Rule(String ruleId, RuleType type, String displayName, String instructions, BigDecimal weight,
                    HazardousAnswer hazardousAnswer, EscalationPriority safetyPriority, boolean photoRequired) {
            this(ruleId, type, displayName, instructions, weight, hazardousAnswer, safetyPriority, photoRequired, false, null);
        }
        public Rule(String ruleId, RuleType type, String displayName, String instructions, BigDecimal weight,
                    HazardousAnswer hazardousAnswer, EscalationPriority safetyPriority) {
            this(ruleId, type, displayName, instructions, weight, hazardousAnswer, safetyPriority, false, false, null);
        }
        public Rule {
            requireText(ruleId, "ruleId");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(displayName, "displayName");
            if (weight != null && (weight.signum() < 0 || weight.compareTo(BigDecimal.TEN) > 0)) {
                throw new IllegalArgumentException("Invalid rule weight");
            }
            if (type == RuleType.SAFETY_GATE && hazardousAnswer == null) {
                throw new IllegalArgumentException("Safety rule requires a hazardous answer");
            }
            if (type == RuleType.SAFETY_GATE && safetyPriority == null) {
                safetyPriority = EscalationPriority.NORMAL;
            }
        }
    }

    public enum HazardousAnswer {YES, NO}

    public enum EscalationPriority {NORMAL, URGENT}

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}