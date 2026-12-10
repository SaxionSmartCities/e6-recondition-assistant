# Job status and outcome transitions

This is a working design and discussion document, not an implementation specification. **Current** describes existing behavior; **agreed** records feedback for future work; **undecided** identifies a gap. Candidate responses are not currently executable outcome commands. No status rename, technician lookup or rule-specific lock message has been implemented as part of this design.

## Job statuses

| JobStatus | Current meaning or finding |
|---|---|
| `INTAKE` | Listed in the API; its role and transitions are undecided. |
| `INITIALIZING` | Job initialization; initialization failures may produce `FAILED`. Rule outcomes do not apply during initialization. |
| `IN_PROGRESS` | An operator can submit the current action. Safety checks, inspections, corrections and retests run under this status. |
| `SAFETY_GATE` | Listed in the API; safety checks currently run in `IN_PROGRESS`, not in a separate safety-gate state. |
| `ESCALATED` | Listed in the API; the current lock transition uses `AWAITING_SUPERVISOR` instead. |
| `TECH_REVIEW` | Listed in the API; no corresponding core transition is implemented. Its relationship to locked review is undecided. |
| `AWAITING_SUPERVISOR` | Current locked state for an unacceptable safety or inspection result when locking is enabled. The failed rule prompt remains available. **Agreed:** a technician reviews it and the status name should become role-neutral; `AWAITING_REVIEW` is a proposal, not a finalized name. |
| `COMPLETED` | Terminal: the configured workflow has advanced past its last step. |
| `SCRAPPED` | Terminal: the job is marked scrapped; physical disposal is outside the application. |
| `FAILED` | Terminal failure, including initialization failure. Recovery and reopening need clarification. |

`OPEN`, `CLOSED`, and `ALL` are query filters (`JobExecutionState`), not job statuses. The API defines `COMPLETED`, `SCRAPPED`, and `FAILED` as closed.

## Outcomes and responses

There is **no explicit `OK` enum**. In the table, `OK` means a conceptual acceptable result or confirmation, not an API value. The current rule answer is a boolean or yes/no value: for `SAFETY_GATE`, **no** means no reported risk and advances; for `INSPECTION_POINT`, **yes** means the inspection passes and advances; for `APPROVED_ACTION`, **yes** confirms the action and advances. A no for an approved action is rejected, not treated as an executable unacceptable response. Section-only actions have no rule answer. Required evidence and a valid current action are still required.

The five `UnacceptableResponse` values describe candidate responses to an unacceptable result, not the result itself and not currently supported buttons or authorized decisions:

| Response | Intended concept; details still to decide |
|---|---|
| `ESCALATE` | Stop normal processing and request review by a technician or supervisor. Relationship to the lock and review process needs definition. |
| `SCRAP` | End reconditioning and route for safe recycling where policy permits. Authorization, evidence and physical disposition need definition. |
| `CORRECT_AND_RETEST` | Perform an approved correction and repeat the check. Who acts, retry limits and fallback need definition. A limited inspection correction flow exists independently of this candidate. |
| `HOLD` | Pause until an external condition is met. Release condition, responsibility and status are undecided. |
| `REJECT` | End reconditioning without prescribing subsequent device disposition. Terminal state and follow-up are undecided. |

Defaults per rule type are: `SAFETY_GATE` = `ESCALATE`, `HOLD`, `SCRAP`; `INSPECTION_POINT` = all five; `APPROVED_ACTION` = `ESCALATE`, `HOLD`, `REJECT`, `SCRAP`. A rule can restrict these to a nonempty subset. The effective candidates are pinned with the workflow and included in the rule prompt, including the failed prompt while locked; they do not currently constrain resolution decisions. They can be absent on older snapshots or synthetic prompts.

## Locked outcome: agreed direction

- When an unacceptable outcome causes a lock, a **technician** is the intended reviewer. The frontend should ask the system for the names of technicians in the job's organization; assignment and automatic notification have not been agreed.
- A separate locked-outcome message should be configurable per rule, with default `null`. The frontend can display a shared message. How a configured message is combined with that shared message remains to be decided.
- The current implementation instead uses `AWAITING_SUPERVISOR` and built-in supervisor-oriented lock text. It does not implement the agreed technician lookup or configurable message.
- Current resolution supports `UNLOCK_AND_PROCEED` (advance or complete), `RETRY_STEP` (return to the failed check), and `SCRAP_DEVICE` (end as scrapped), with a justification. `ROUTE_TECHNICIAN` is exposed in the API/dialog but unsupported by the transition logic. Existing authorization also permits other privileged roles; restricting decisions to technicians is not implemented.
- The operator must reload the current action to see updated state. The supervisor's decision and justification are not explicitly presented as an operator handoff for retry or proceed. The app does not physically isolate the device or automatically notify a technician.

## Transition discussion table

Each status repeats the same six outcomes for comparison. `OK` is conceptual; the other five are candidate responses. “Not applicable” means the current status is not accepting a rule outcome; it does not assert a future policy. Rows marked undecided are questions, not allowed transitions. Lifecycle events such as initialization failure are not rule outcomes and are described separately.

| JobStatus | Outcome | Description |
|---|---|---|
| `INTAKE` | OK | Not applicable currently; intake-to-initialization behavior needs clarification. |
| `INTAKE` | ESCALATE | No rule-response transition defined; undecided. |
| `INTAKE` | SCRAP | No rule-response transition defined; undecided. |
| `INTAKE` | CORRECT_AND_RETEST | No rule-response transition defined; undecided. |
| `INTAKE` | HOLD | No rule-response transition defined; undecided. |
| `INTAKE` | REJECT | No rule-response transition defined; undecided. |
| `INITIALIZING` | OK | Not a rule outcome: successful initialization starts the workflow in `IN_PROGRESS`. |
| `INITIALIZING` | ESCALATE | No rule-response transition defined; initialization failure is handled separately. |
| `INITIALIZING` | SCRAP | No rule-response transition defined; undecided. |
| `INITIALIZING` | CORRECT_AND_RETEST | No rule-response transition defined; undecided. |
| `INITIALIZING` | HOLD | No rule-response transition defined; undecided. |
| `INITIALIZING` | REJECT | No rule-response transition defined; undecided. |
| `IN_PROGRESS` | OK | Current: an acceptable answer or confirmation advances to the next rule/section, or `COMPLETED` after the last step. |
| `IN_PROGRESS` | ESCALATE | Candidate not executed. Current: an unacceptable safety or inspection answer with locking enabled enters `AWAITING_SUPERVISOR`; whether this is `ESCALATE` is undecided. |
| `IN_PROGRESS` | SCRAP | Candidate not executed on submission. Current: scrapping is available as a later locked-review decision. Who may choose it directly is undecided. |
| `IN_PROGRESS` | CORRECT_AND_RETEST | Candidate not executed. Current: an unlocked, fixable inspection with nonblank instructions offers a correction and one retest; failed retest is rejected. Safety failure without locking is rejected. |
| `IN_PROGRESS` | HOLD | Candidate not executed; hold conditions, responsible role and destination status are undecided. |
| `IN_PROGRESS` | REJECT | Candidate not executed; authority, terminal state and device disposition are undecided. |
| `SAFETY_GATE` | OK | No core rule transition from this status; current safety checks use `IN_PROGRESS`. Future use undecided. |
| `SAFETY_GATE` | ESCALATE | No core transition from this status; undecided. |
| `SAFETY_GATE` | SCRAP | No core transition from this status; undecided. |
| `SAFETY_GATE` | CORRECT_AND_RETEST | No core transition from this status; undecided. It is not a default safety-rule candidate. |
| `SAFETY_GATE` | HOLD | No core transition from this status; undecided. |
| `SAFETY_GATE` | REJECT | No core transition from this status; undecided. It is not a default safety-rule candidate. |
| `ESCALATED` | OK | No core rule transition from this status; relationship to locked review is undecided. |
| `ESCALATED` | ESCALATE | No core transition from this status; undecided. |
| `ESCALATED` | SCRAP | No core transition from this status; undecided. |
| `ESCALATED` | CORRECT_AND_RETEST | No core transition from this status; undecided. |
| `ESCALATED` | HOLD | No core transition from this status; undecided. |
| `ESCALATED` | REJECT | No core transition from this status; undecided. |
| `TECH_REVIEW` | OK | No core rule transition from this status; relationship to technician review is undecided. |
| `TECH_REVIEW` | ESCALATE | No core transition from this status; undecided. |
| `TECH_REVIEW` | SCRAP | No core transition from this status; undecided. |
| `TECH_REVIEW` | CORRECT_AND_RETEST | No core transition from this status; undecided. |
| `TECH_REVIEW` | HOLD | No core transition from this status; undecided. |
| `TECH_REVIEW` | REJECT | No core transition from this status; undecided. |
| `AWAITING_SUPERVISOR` | OK | Worker submissions are blocked. A reviewer's existing `UNLOCK_AND_PROCEED` decision advances or completes, but is not an `OK` result and does not verify safety. |
| `AWAITING_SUPERVISOR` | ESCALATE | Already locked for review; further escalation and responsibility are undecided. |
| `AWAITING_SUPERVISOR` | SCRAP | Candidate is not enforced; existing `SCRAP_DEVICE` decision moves to `SCRAPPED` regardless of the candidate list. |
| `AWAITING_SUPERVISOR` | CORRECT_AND_RETEST | Candidate is not enforced; existing `RETRY_STEP` returns to the failed check in `IN_PROGRESS`, without proving a correction occurred. |
| `AWAITING_SUPERVISOR` | HOLD | No hold decision implemented; release and status are undecided. |
| `AWAITING_SUPERVISOR` | REJECT | No reject decision implemented; disposition and status are undecided. |
| `COMPLETED` | OK | Terminal; no further rule submission. Reopening policy is undecided. |
| `COMPLETED` | ESCALATE | No rule-response transition; terminal. |
| `COMPLETED` | SCRAP | No rule-response transition; terminal. |
| `COMPLETED` | CORRECT_AND_RETEST | No rule-response transition; terminal. |
| `COMPLETED` | HOLD | No rule-response transition; terminal. |
| `COMPLETED` | REJECT | No rule-response transition; terminal. |
| `SCRAPPED` | OK | Terminal; no further rule submission. Physical disposal remains outside the workflow. |
| `SCRAPPED` | ESCALATE | No rule-response transition; terminal. |
| `SCRAPPED` | SCRAP | No further rule-response transition; already scrapped. |
| `SCRAPPED` | CORRECT_AND_RETEST | No rule-response transition; terminal. |
| `SCRAPPED` | HOLD | No rule-response transition; terminal. |
| `SCRAPPED` | REJECT | No rule-response transition; terminal. |
| `FAILED` | OK | Terminal; recovery or restart policy is undecided. |
| `FAILED` | ESCALATE | No rule-response transition; terminal. |
| `FAILED` | SCRAP | No rule-response transition; terminal. |
| `FAILED` | CORRECT_AND_RETEST | No rule-response transition; terminal. |
| `FAILED` | HOLD | No rule-response transition; terminal. |
| `FAILED` | REJECT | No rule-response transition; terminal. |

## Decisions still needed

1. Do allowed responses constrain the operator's initial choice, the technician's review decision, or both? How does `UNLOCK_AND_PROCEED` relate to those responses?
2. Define each response's responsible role, destination, safety conditions, evidence and permitted follow-up. In particular, determine when proceeding past a failed safety check is safe, and the fallback after a failed retest.
3. Decide which API statuses should remain, including a neutral name for locked review and whether hold, correction, rejection and technical review require separate statuses.
4. Define the technician handoff, how the operator learns the decision and instructions, and whether acknowledgment is required. Decide how the shared and per-rule lock messages are displayed.

## Sources

- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`: `JobStatus`, `JobExecutionState`, `UnacceptableResponse`, `EscalationDecision`, `StepAction` and `StepSubmission`.
- `app-server/src/main/java/nl/saxion/e6/recondition/service/ReconditionerTransitions.java`: current rule submission, locking, resolution and advancement.
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/Rule.java`: rule-type defaults and lock setting.
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/UnacceptableOutcomeType.java`: candidate response descriptions.
