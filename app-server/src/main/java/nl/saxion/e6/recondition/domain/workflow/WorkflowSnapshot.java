package nl.saxion.e6.recondition.domain.workflow;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;

/**
 * An independent, ordered effective configuration and its exact source versions.
 */
public record WorkflowSnapshot(
        int formatVersion, Source global, Source organization, List<Section> sections,
        Map<String, String> statusInstructions, Source family, Source type,
        boolean intakePhotoRequired, boolean finalPhotoRequired) {
    public static final int FORMAT_VERSION = 1;
    public static final int FAMILY_TYPE_FORMAT_VERSION = 2;

    public WorkflowSnapshot(int formatVersion, Source global, Source organization, List<Section> sections,
                            Map<String, String> statusInstructions) {
        this(formatVersion, global, organization, sections, statusInstructions, null, null, false, false);
    }

    public WorkflowSnapshot(int formatVersion, Source global, Source organization, List<Section> sections,
                            Map<String, String> statusInstructions, Source family, Source type) {
        this(formatVersion, global, organization, sections, statusInstructions, family, type, false, false);
    }

    public static WorkflowSnapshot familyType(Source family, Source type, List<Section> sections,
                                              Map<String, String> statusInstructions) {
        return familyType(family, type, sections, statusInstructions, false, false);
    }

    public static WorkflowSnapshot familyType(Source family, Source type, List<Section> sections,
                                              Map<String, String> statusInstructions,
                                              boolean intakePhotoRequired, boolean finalPhotoRequired) {
        return new WorkflowSnapshot(FAMILY_TYPE_FORMAT_VERSION, null, null, sections, statusInstructions,
                family, type, intakePhotoRequired, finalPhotoRequired);
    }

    public WorkflowSnapshot(int formatVersion, Source global, Source organization, List<Section> sections) {
        this(formatVersion, global, organization, sections, Map.of());
    }

    public WorkflowSnapshot {
        if (formatVersion != FORMAT_VERSION && formatVersion != FAMILY_TYPE_FORMAT_VERSION) {
            throw new IllegalArgumentException("Invalid snapshot format version");
        }
        if ((formatVersion == FORMAT_VERSION && (global == null && organization == null || family != null || type != null))
                || (formatVersion == FAMILY_TYPE_FORMAT_VERSION && (family == null && type == null || global != null || organization != null))) {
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

    /**
     * Exact serialized source content is retained alongside its version identity.
     */
    public record Source(String versionId, String content) {
        public Source {
            requireText(versionId, "versionId");
            Objects.requireNonNull(content, "content");
        }
    }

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
                    && rule.weight().signum() > 0);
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
            HazardousAnswer hazardousAnswer, EscalationPriority safetyPriority, boolean photoRequired) {
        public Rule(String ruleId, RuleType type, String displayName, String instructions, BigDecimal weight,
                    HazardousAnswer hazardousAnswer, EscalationPriority safetyPriority) {
            this(ruleId, type, displayName, instructions, weight, hazardousAnswer, safetyPriority, false);
        }
        public Rule {
            requireText(ruleId, "ruleId");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(displayName, "displayName");
            if (weight == null) {
                weight = BigDecimal.ONE;
            }
            if (weight.signum() < 0 || weight.compareTo(BigDecimal.TEN) > 0) {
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