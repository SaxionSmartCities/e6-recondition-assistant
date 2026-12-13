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

import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfiguration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfigurationSet;
import org.junit.jupiter.api.Test;

class WorkflowCoreTest {
    @Test
    void snapshotSerializesOrderedSourceConfigurations() throws Exception {
        var mapper = new ObjectMapper();
        var family = new SourceConfiguration(1L, 2, ConfigVersionStateType.PUBLISHED,
                new SourceConfigurationSet(10L, "Family", ConfigSetScopeType.ORGANIZATION));
        var type = new SourceConfiguration(2L, 3, ConfigVersionStateType.DRAFT,
                new SourceConfigurationSet(11L, "Type", ConfigSetScopeType.ORGANIZATION));
        var current = new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, List.of(family, type),
                List.of(), Map.of("ready", "Done"), true, false);
        var json = mapper.valueToTree(current);
        assertEquals(1L, json.path("sourceConfigurations").get(0).path("id").asLong());
        assertEquals("DRAFT", json.path("sourceConfigurations").get(1).path("status").asText());
        assertEquals(11L, json.path("sourceConfigurations").get(1).path("configurationSet").path("id").asLong());
        assertEquals("Type", json.path("sourceConfigurations").get(1).path("configurationSet").path("displayName").asText());
        assertEquals("ORGANIZATION", json.path("sourceConfigurations").get(1).path("configurationSet").path("scopeType").asText());
        assertTrue(json.path("global").isMissingNode());
        assertTrue(json.path("family").isMissingNode());
        assertEquals(current, mapper.readValue(mapper.writeValueAsString(current), WorkflowSnapshot.class));
        assertThrows(IllegalArgumentException.class, () -> new WorkflowSnapshot(
                WorkflowSnapshot.FORMAT_VERSION, List.of(), List.of(), Map.of(), false, false));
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
        var source = new SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
                new SourceConfigurationSet(1L, "Source", ConfigSetScopeType.ORGANIZATION));
        var sources = new ArrayList<>(List.of(source));
        var snapshot = new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, sources, sections, Map.of(), false, false);
        rules.clear();
        sections.clear();
        sources.clear();
        assertEquals(2, snapshot.sections().size());
        assertEquals(1, snapshot.sections().getFirst().rules().size());
        assertEquals(List.of(source), snapshot.sourceConfigurations());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.sourceConfigurations().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.sections().clear());
        assertNotEquals(new WorkflowCursor("first", "rule"), new WorkflowCursor("second", "rule"));
    }

    @Test
    void rejectsDuplicateIdentitiesAndInvalidScores() {
        var source = new SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
                new SourceConfigurationSet(1L, "Source", ConfigSetScopeType.ORGANIZATION));
        var section = section("first", List.of(inspection()));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, List.of(source),
                        List.of(section, section), Map.of(), false, false));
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
        assertEquals(null, rule.weight());
        assertTrue(section.scrapOnAllScoredRulesFail());
        assertThrows(IllegalArgumentException.class,
                () -> new WorkflowSnapshot(2, List.of(new SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
                        new SourceConfigurationSet(1L, "Source", ConfigSetScopeType.ORGANIZATION))), List.of(section), Map.of(), false, false));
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
        assertTrue(JobStatus.COMPLETED.isTerminal());
        assertTrue(JobStatus.SCRAPPED.isTerminal());
        assertTrue(JobStatus.TERMINATED.isTerminal());
        assertTrue(JobStatus.FAILED.isTerminal());
        assertFalse(JobStatus.PENDING_EVIDENCE.isTerminal());
        assertFalse(JobStatus.IN_REPAIR.isTerminal());
    }
}