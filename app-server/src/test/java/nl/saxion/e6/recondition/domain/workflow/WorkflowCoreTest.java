package nl.saxion.e6.recondition.domain.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import org.junit.jupiter.api.Test;

class WorkflowCoreTest {
    @Test
    void snapshotFormatsPreserveSourceProvenance() throws Exception {
        var mapper = new ObjectMapper();
        var old = mapper.readValue("{\"formatVersion\":1,\"global\":{\"versionId\":\"old\",\"content\":\"{}\"},\"sections\":[]}", WorkflowSnapshot.class);
        assertEquals("old", old.global().versionId());
        var family = new WorkflowSnapshot.Source("family", "{}");
        var type = new WorkflowSnapshot.Source("type", "{}");
        var current = WorkflowSnapshot.familyType(family, type, List.of(), Map.of());
        assertEquals(current, mapper.readValue(mapper.writeValueAsString(current), WorkflowSnapshot.class));
        assertThrows(IllegalArgumentException.class, () -> WorkflowSnapshot.familyType(null, null, List.of(), Map.of()));
    }

    private static WorkflowSnapshot.Rule inspection() {
        return new WorkflowSnapshot.Rule("rule", RuleType.INSPECTION_POINT, "Inspect", "Look",
                BigDecimal.ONE, null, null);
    }

    private static WorkflowSnapshot.Section section(String id, List<WorkflowSnapshot.Rule> rules) {
        return new WorkflowSnapshot.Section(id, "same-definition", "Section",
                WorkflowPhaseType.INSPECTION, rules, BigDecimal.ZERO, BigDecimal.TEN, true);
    }

    @Test
    void snapshotCopiesListsAndDistinguishesRepeatedSections() {
        var rules = new ArrayList<>(List.of(inspection()));
        var sections = new ArrayList<>(List.of(section("first", rules), section("second", rules)));
        var source = new WorkflowSnapshot.Source("v1", "exact source");
        var snapshot = new WorkflowSnapshot(1, source, null, sections);
        rules.clear();
        sections.clear();
        assertEquals(2, snapshot.sections().size());
        assertEquals(1, snapshot.sections().getFirst().rules().size());
        assertEquals("exact source", snapshot.global().content());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.sections().clear());
        assertNotEquals(new WorkflowCursor("first", "rule"), new WorkflowCursor("second", "rule"));
    }

    @Test
    void rejectsDuplicateIdentitiesAndInvalidScores() {
        var source = new WorkflowSnapshot.Source("v1", "{}");
        var section = section("first", List.of(inspection()));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot(1, source, null, List.of(section, section)));
        assertThrows(IllegalArgumentException.class,
                () -> section("first", List.of(inspection(), inspection())));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot.Section("id", "key", "name", WorkflowPhaseType.ACTION,
                        List.of(inspection()), BigDecimal.TEN, BigDecimal.ZERO, true));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot.Section("id", "key", "name", WorkflowPhaseType.ACTION,
                        List.of(inspection()), null, null, true));
    }

    @Test
    void safetyRequiresHazardousAnswerAndDefaultsPriority() {
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot.Rule("s", RuleType.SAFETY_GATE, "Safety", null,
                        BigDecimal.ONE, null, null));
        var rule = new WorkflowSnapshot.Rule("s", RuleType.SAFETY_GATE, "Safety", null,
                BigDecimal.ONE, WorkflowSnapshot.HazardousAnswer.YES, null);
        assertEquals(WorkflowSnapshot.EscalationPriority.NORMAL, rule.safetyPriority());
    }

    @Test
    void defaultsScoringAndRejectsUnknownFormats() {
        var rule = new WorkflowSnapshot.Rule("r", RuleType.INSPECTION_POINT, "Inspect", null,
                null, null, null);
        var section = new WorkflowSnapshot.Section("id", "key", "name", WorkflowPhaseType.INSPECTION,
                List.of(rule), BigDecimal.ZERO, BigDecimal.TEN, null);
        assertEquals(BigDecimal.ONE, rule.weight());
        assertTrue(section.scrapOnAllScoredRulesFail());
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot(2, new WorkflowSnapshot.Source("v", "{}"), null, List.of(section)));
    }

    @Test
    void invalidationsAreImmutableAndStatusesMatchLifecycle() {
        var cursor = new WorkflowCursor("first", "rule");
        var identities = new ArrayList<>(List.of(cursor));
        var invalidation = new WorkflowInvalidation(identities);
        identities.clear();
        assertEquals(List.of(cursor), invalidation.rules());
        assertThrows(UnsupportedOperationException.class, () -> invalidation.rules().clear());
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowInvalidation(List.of(cursor, cursor)));
        assertEquals(WorkflowOutcome.Answer.FAIL,
                new WorkflowOutcome(cursor, WorkflowOutcome.Answer.FAIL).answer());
        assertTrue(WorkflowLifecycle.COMPLETED.isTerminal());
        assertTrue(WorkflowLifecycle.SCRAPPED.isTerminal());
        assertTrue(WorkflowLifecycle.TERMINATED.isTerminal());
        assertTrue(WorkflowLifecycle.FAILED.isTerminal());
        assertFalse(WorkflowLifecycle.PENDING_EVIDENCE.isTerminal());
        assertFalse(WorkflowLifecycle.IN_REPAIR.isTerminal());
    }
}