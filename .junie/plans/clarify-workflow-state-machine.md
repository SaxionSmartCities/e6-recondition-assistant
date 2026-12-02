---
sessionId: session-261201-085904-2twv
---

# Approach

### How we can work together
1. Describe the desired workflow in plain language or provide a diagram. Start with one representative job, then describe exceptions such as failed checks, retries, pauses and supervisor decisions.
2. I will document **current behavior** separately from the **desired behavior**, and prepare a transition table: current state, event, condition, next state and resulting action. Unspecified behavior will be marked open, not assumed unchanged.
3. You review the table and examples. We resolve contradictions before choosing implementation details or changing code.
4. Once the target is agreed, I will map each transition to code and tests, propose incremental changes, and ask for approval before implementation. At each step, the agreed transition table remains the source of truth; tests distinguish intentional changes from regressions.

### Current reference points
`ReconditionerTransitions` makes workflow decisions; `JobService` persists the cursor, status and current action against a pinned configuration. `ReconditionerTransitionsTest` and `JobServicePersistenceTest` provide existing examples. The attached `example-configuration.json` illustrates safety, inspection and action sections, but its section-level `ruleType` uses the older representation; do not treat it as the authoritative current schema.

### What to provide first
A normal start-to-finish example and the first behavior you want to change are enough. Include who performs each action and what happens on failure; we can work out the rest together. The earlier inspection scoring discussion is not assumed to be part of this change.

# Validation

For each agreed transition, capture an example with expected state and action, including invalid events and exceptional paths. During implementation, adapt transition and persistence tests to the approved behavior; account explicitly for API, UI, configuration snapshots and existing jobs only where the agreed changes affect them.

# Delivery Steps

### * Step 1: Establish current and desired behavior
A reviewed transition table separates the existing workflow from the intended workflow.

- Trace `ReconditionerTransitions`, `JobService` and existing tests to establish the current baseline.
- Record desired states, events, conditions, actions and unresolved decisions from user examples.
- Confirm which existing behaviors remain and which change before designing the implementation.

###   Step 2: Translate agreed behavior into an implementation plan
An actionable implementation plan and acceptance scenarios reflect the approved transitions.

- Map agreed changes to workflow decisions, persistence and any affected API or UI contracts.
- Specify transition and persistence tests, including exceptional and invalid paths.
- Identify snapshot and active-job implications where relevant, then obtain approval before modifying code.