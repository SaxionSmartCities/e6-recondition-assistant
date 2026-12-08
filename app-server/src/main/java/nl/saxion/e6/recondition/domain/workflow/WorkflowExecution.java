package nl.saxion.e6.recondition.domain.workflow;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;

/**
 * Pure, in-memory execution of the linear answer path of a validated workflow snapshot.
 */
public final class WorkflowExecution {
    private static final BigDecimal TEN = BigDecimal.TEN;

    public enum RuleType {SAFETY_GATE, INSPECTION_POINT, APPROVED_ACTION}

    public enum Outcome {PASS, FAIL}

    public enum Command {TECH_REVIEW, HOLD, RESUME, GO_BACK, UNDO}

    public enum Priority {NORMAL, URGENT}

    public enum Decision {RESUME, REPAIR, SCRAP_DEVICE, TERMINATE}

    public enum RepairDecision {REPAIR_DONE, HOLD, SCRAP_DEVICE}

    public enum EscalationCause {RULE_FAILURE, SECTION_SCORE, TECH_REVIEW}

    public enum Status {IN_PROGRESS, ESCALATED, ON_HOLD, IN_REPAIR, REPAIRED, PENDING_EVIDENCE, COMPLETED, SCRAPPED, TERMINATED}

    public record Rule(RuleType type, BigDecimal weight, Priority safetyPriority, boolean scrapOnFailure, String handlingInstructions) {
        public Rule(RuleType type, BigDecimal weight, Priority safetyPriority) {
            this(type, weight, safetyPriority, false, null);
        }

        public Rule {
            Objects.requireNonNull(type);
            if (weight != null && (weight.signum() < 0 || weight.compareTo(TEN) > 0)) {
                throw new IllegalArgumentException("Weight must be between 0 and 10");
            }
            if (safetyPriority == null) {
                safetyPriority = Priority.NORMAL;
            }
        }

        boolean scored() {
            return type != RuleType.SAFETY_GATE && weight != null && weight.signum() > 0;
        }
    }

    public record Section(List<Rule> rules, BigDecimal scrapCutoff, BigDecimal escalationCutoff,
                          boolean scrapOnAllScoredRulesFail, WorkflowPhaseType phase) {
        public Section(List<Rule> rules, BigDecimal scrapCutoff, BigDecimal escalationCutoff,
                       boolean scrapOnAllScoredRulesFail) {
            this(rules, scrapCutoff, escalationCutoff, scrapOnAllScoredRulesFail, WorkflowPhaseType.INSPECTION);
        }

        public Section {
            Objects.requireNonNull(phase);
            rules = List.copyOf(rules);
            boolean scored = rules.stream().anyMatch(Rule::scored);
            if ((scrapCutoff == null) != (escalationCutoff == null)
                    || (scored && scrapCutoff == null)) {
                throw new IllegalArgumentException("Scored sections require both cutoffs");
            }
            if (scrapCutoff != null && (scrapCutoff.signum() < 0
                    || scrapCutoff.compareTo(escalationCutoff) > 0
                    || escalationCutoff.compareTo(TEN) > 0)) {
                throw new IllegalArgumentException("Invalid cutoffs");
            }
        }
    }

    public record Cursor(int section, int rule) {
    }

    /**
     * Exact score represented as numerator/denominator, without rounding.
     */
    public record Score(BigDecimal numerator, BigDecimal denominator) {
    }

    public static final class State {
        private final List<Section> sections;
        private final Cursor cursor;
        private final Status status;
        private final Priority priority;
        private final Status intendedDisposition;
        private final List<List<Outcome>> outcomes;
        private final List<Score> scores;
        private final EscalationCause escalationCause;

        private State(List<Section> sections, Cursor cursor, Status status, Priority priority,
                      Status intendedDisposition, List<List<Outcome>> outcomes, List<Score> scores,
                      EscalationCause escalationCause) {
            this.sections = sections;
            this.cursor = cursor;
            this.status = status;
            this.priority = priority;
            this.intendedDisposition = intendedDisposition;
            this.outcomes = outcomes.stream().map(List::copyOf).toList();
            this.scores = java.util.Collections.unmodifiableList(new ArrayList<>(scores));
            this.escalationCause = escalationCause;
        }

        private State(List<Section> sections, Cursor cursor, Status status, Priority priority,
                      Status intendedDisposition, List<List<Outcome>> outcomes, List<Score> scores) {
            this(sections, cursor, status, priority, intendedDisposition, outcomes, scores, null);
        }

        public Cursor cursor() {
            return cursor;
        }

        public Status status() {
            return status;
        }

        public Priority priority() {
            return priority;
        }

        public Status intendedDisposition() {
            return intendedDisposition;
        }

        public List<List<Outcome>> outcomes() {
            return outcomes;
        }

        public List<Score> scores() {
            return scores;
        }

        public EscalationCause escalationCause() {
            return escalationCause;
        }
    }

    private WorkflowExecution() {
    }

    /** Applies a recorded disposition only after the caller has verified all evidence is satisfied. */
    public static State resolveEvidence(State state, Cursor expectedCursor, Status disposition) {
        Objects.requireNonNull(state);
        if (state.status != Status.PENDING_EVIDENCE || !state.cursor.equals(expectedCursor)
                || state.intendedDisposition != disposition
                || (disposition != Status.COMPLETED && disposition != Status.SCRAPPED)) {
            throw new IllegalStateException("Not the pending disposition");
        }
        return new State(state.sections, state.cursor, disposition, null, null, state.outcomes, state.scores);
    }

    public static State start(List<Section> configuration) {
        List<Section> sections = List.copyOf(configuration);
        Cursor first = next(sections, -1);
        if (first == null) {
            throw new IllegalArgumentException("Workflow has no executable rules");
        }
        List<List<Outcome>> outcomes = new ArrayList<>();
        List<Score> scores = new ArrayList<>();
        for (Section ignored : sections) {
            outcomes.add(List.of());
            scores.add(null);
        }
        return new State(sections, first, Status.IN_PROGRESS, null, null, outcomes, scores);
    }

    public static State command(State state, Cursor expectedCursor, Command command) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(command);
        if (command == Command.UNDO) {
            return undo(state, expectedCursor);
        }
        if (!state.cursor.equals(expectedCursor)
                || (command == Command.RESUME
                ? state.status != Status.ON_HOLD && state.status != Status.REPAIRED
                : state.status != Status.IN_PROGRESS)) {
            throw new IllegalStateException("Not the current executable rule");
        }
        if (command == Command.GO_BACK) {
            Cursor target = previous(state.sections, state.cursor);
            if (target == null) {
                throw new IllegalStateException("Already at the first executable rule");
            }
            List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
            List<Score> scores = new ArrayList<>(state.scores);
            outcomes.set(target.section(), outcomes.get(target.section()).subList(0, target.rule()));
            for (int i = target.section(); i < state.sections.size(); i++) {
                scores.set(i, null);
                if (i > target.section()) {
                    outcomes.set(i, List.of());
                }
            }
            return new State(state.sections, target, Status.IN_PROGRESS, null, null, outcomes, scores);
        }
        if (command == Command.HOLD) {
            return new State(state.sections, state.cursor, Status.ON_HOLD, null, null, state.outcomes, state.scores);
        }
        if (command == Command.RESUME) {
            if (state.status == Status.REPAIRED) {
                return new State(state.sections, state.cursor, Status.IN_PROGRESS, null, null,
                        state.outcomes, state.scores);
            }
            if (state.sections.get(state.cursor.section()).phase() != WorkflowPhaseType.SAFETY_CHECK) {
                return new State(state.sections, state.cursor, Status.IN_PROGRESS, null, null,
                        state.outcomes, state.scores);
            }
            List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
            List<Score> scores = new ArrayList<>(state.scores);
            for (int i = state.cursor.section(); i < state.sections.size(); i++) {
                outcomes.set(i, List.of());
                scores.set(i, null);
            }
            return new State(state.sections, new Cursor(state.cursor.section(), 0), Status.IN_PROGRESS,
                    null, null, outcomes, scores);
        }
        if (command == Command.TECH_REVIEW) {
            return new State(state.sections, state.cursor, Status.ESCALATED, Priority.NORMAL, null,
                    state.outcomes, state.scores, EscalationCause.TECH_REVIEW);
        }
        throw new IllegalStateException("Unsupported command");
    }

    public static State terminate(State state, Cursor expectedCursor, String justification) {
        Objects.requireNonNull(state);
        if (justification == null || justification.isBlank()) {
            throw new IllegalArgumentException("Justification is required");
        }
        if (!state.cursor.equals(expectedCursor) || switch (state.status) {
            case IN_PROGRESS, ON_HOLD, ESCALATED, IN_REPAIR, REPAIRED, PENDING_EVIDENCE -> false;
            default -> true;
        }) {
            throw new IllegalStateException("Not the current open job");
        }
        return new State(state.sections, state.cursor, Status.TERMINATED, null, null, state.outcomes, state.scores);
    }

    public static State undo(State state, Cursor expectedCursor) {
        Objects.requireNonNull(state);
        if (!state.cursor.equals(expectedCursor)
                || (state.status != Status.COMPLETED && state.status != Status.SCRAPPED)) {
            throw new IllegalStateException("Not the current closed disposition");
        }
        int section = state.cursor.section();
        List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
        List<Outcome> active = new ArrayList<>(outcomes.get(section));
        if (active.size() > state.cursor.rule()) {
            active.remove(state.cursor.rule());
        }
        outcomes.set(section, active);
        List<Score> scores = new ArrayList<>(state.scores);
        scores.set(section, null);
        return new State(state.sections, state.cursor, Status.ON_HOLD, null, null, outcomes, scores);
    }

    public static State repairDecision(State state, Cursor expectedCursor, RepairDecision decision,
                                       String justification, boolean outstandingDispositionEvidence) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(decision);
        if (justification == null || justification.isBlank()) {
            throw new IllegalArgumentException("Justification is required");
        }
        if (state.status != Status.IN_REPAIR || !state.cursor.equals(expectedCursor)) {
            throw new IllegalStateException("Not the current repair");
        }
        List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
        List<Score> scores = new ArrayList<>(state.scores);
        if (decision == RepairDecision.SCRAP_DEVICE) {
            return disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence);
        }
        if (decision == RepairDecision.REPAIR_DONE) {
            for (int i = 0; i < state.sections.size(); i++) {
                outcomes.set(i, List.of());
                scores.set(i, null);
            }
            return new State(state.sections, next(state.sections, -1), Status.REPAIRED, null, null, outcomes, scores, null);
        }
        if (decision == RepairDecision.HOLD) {
            int section = state.cursor.section();
            List<Outcome> active = new ArrayList<>(outcomes.get(section));
            if (active.size() > state.cursor.rule()) {
                active.remove(state.cursor.rule());
            }
            outcomes.set(section, active);
            scores.set(section, null);
            return new State(state.sections, state.cursor, Status.ON_HOLD, null, null, outcomes, scores, null);
        }
        throw new IllegalStateException("Unsupported repair decision");
    }

    public static State review(State state, Cursor expectedCursor, Decision decision, String justification) {
        return review(state, expectedCursor, decision, justification, false);
    }

    public static State review(State state, Cursor expectedCursor, Decision decision, String justification,
                               boolean outstandingDispositionEvidence) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(decision);
        if (justification == null || justification.isBlank()) {
            throw new IllegalArgumentException("Justification is required");
        }
        if (state.status != Status.ESCALATED || !state.cursor.equals(expectedCursor)) {
            throw new IllegalStateException("Not the current escalation");
        }
        List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
        List<Score> scores = new ArrayList<>(state.scores);
        Status status = switch (decision) {
            case RESUME -> Status.ON_HOLD;
            case REPAIR -> Status.IN_REPAIR;
            case SCRAP_DEVICE -> Status.SCRAPPED;
            case TERMINATE -> Status.TERMINATED;
        };
        if (decision == Decision.RESUME) {
            int section = state.cursor.section();
            if (state.escalationCause == EscalationCause.SECTION_SCORE) {
                int firstScoredRule = -1;
                List<Rule> rules = state.sections.get(section).rules();
                for (int i = 0; i < rules.size(); i++) {
                    if (rules.get(i).scored()) {
                        firstScoredRule = i;
                        break;
                    }
                }
                if (firstScoredRule >= 0) {
                    Cursor newCursor = new Cursor(section, firstScoredRule);
                    List<Outcome> active = new ArrayList<>(outcomes.get(section));
                    if (active.size() > firstScoredRule) {
                        active = new ArrayList<>(active.subList(0, firstScoredRule));
                    }
                    outcomes.set(section, active);
                    scores.set(section, null);
                    return new State(state.sections, newCursor, Status.ON_HOLD, null, null, outcomes, scores, null);
                }
            }
            List<Outcome> active = new ArrayList<>(outcomes.get(section));
            if (active.size() > state.cursor.rule()) {
                active.remove(state.cursor.rule());
            }
            outcomes.set(section, active);
            scores.set(section, null);
            return new State(state.sections, state.cursor, Status.ON_HOLD, null, null, outcomes, scores, null);
        }
        if (decision == Decision.SCRAP_DEVICE) {
            return disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence);
        }
        return new State(state.sections, state.cursor, status, null, null, outcomes, scores, null);
    }

    /**
     * Answers only the current rule. Evidence status is supplied by the caller at disposition time.
     */
    public static State answer(State state, Cursor expectedCursor, Outcome outcome,
                               boolean outstandingDispositionEvidence) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(outcome);
        if (state.status != Status.IN_PROGRESS || !state.cursor.equals(expectedCursor)) {
            throw new IllegalStateException("Not the current executable rule");
        }
        int s = state.cursor.section();
        int r = state.cursor.rule();
        Section section = state.sections.get(s);
        Rule rule = section.rules().get(r);
        List<List<Outcome>> outcomes = new ArrayList<>(state.outcomes);
        List<Outcome> sectionOutcomes = new ArrayList<>(outcomes.get(s));
        sectionOutcomes.add(outcome);
        outcomes.set(s, sectionOutcomes);
        List<Score> scores = new ArrayList<>(state.scores);
        if (rule.type() == RuleType.SAFETY_GATE && outcome == Outcome.FAIL) {
            if (rule.scrapOnFailure()) {
                return disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence);
            }
            return new State(state.sections, state.cursor, Status.ESCALATED, rule.safetyPriority(),
                    null, outcomes, scores, EscalationCause.RULE_FAILURE);
        }
        if (r + 1 < section.rules().size()) {
            return new State(state.sections, new Cursor(s, r + 1), Status.IN_PROGRESS, null, null,
                    outcomes, scores);
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal passed = BigDecimal.ZERO;
        for (int i = 0; i < section.rules().size(); i++) {
            Rule candidate = section.rules().get(i);
            if (candidate.scored()) {
                total = total.add(candidate.weight());
                if (sectionOutcomes.get(i) == Outcome.PASS) {
                    passed = passed.add(candidate.weight());
                }
            }
        }
        if (total.signum() > 0) {
            Score score = new Score(passed.multiply(TEN), total);
            scores.set(s, score);
            if (passed.signum() == 0) {
                if (section.scrapOnAllScoredRulesFail()) {
                    return disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence);
                }
                return new State(state.sections, state.cursor, Status.ESCALATED, Priority.NORMAL,
                        null, outcomes, scores, EscalationCause.SECTION_SCORE);
            }
            if (score.numerator().compareTo(section.scrapCutoff().multiply(total)) < 0) {
                return disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence);
            }
            if (score.numerator().compareTo(section.escalationCutoff().multiply(total)) < 0) {
                return new State(state.sections, state.cursor, Status.ESCALATED, Priority.NORMAL,
                        null, outcomes, scores, EscalationCause.SECTION_SCORE);
            }
        }
        Cursor next = next(state.sections, s);
        if (next == null) {
            return disposition(state, outcomes, scores, Status.COMPLETED, outstandingDispositionEvidence);
        }
        return new State(state.sections, next, Status.IN_PROGRESS, null, null, outcomes, scores);
    }

    private static State disposition(State state, List<List<Outcome>> outcomes, List<Score> scores,
                                     Status disposition, boolean evidenceOutstanding) {
        return new State(state.sections, state.cursor,
                evidenceOutstanding ? Status.PENDING_EVIDENCE : disposition, null,
                evidenceOutstanding ? disposition : null, outcomes, scores);
    }

    private static Cursor next(List<Section> sections, int afterSection) {
        for (int i = afterSection + 1; i < sections.size(); i++) {
            if (!sections.get(i).rules().isEmpty()) {
                return new Cursor(i, 0);
            }
        }
        return null;
    }

    private static Cursor previous(List<Section> sections, Cursor cursor) {
        if (cursor.rule() > 0) {
            return new Cursor(cursor.section(), cursor.rule() - 1);
        }
        for (int i = cursor.section() - 1; i >= 0; i--) {
            if (!sections.get(i).rules().isEmpty()) {
                return new Cursor(i, sections.get(i).rules().size() - 1);
            }
        }
        return null;
    }
}