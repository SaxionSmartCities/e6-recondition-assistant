# Previous workflow discussion (reference only)

> **Status: Historical.** See the [design index](index.md) for scope and document status.

This is the previous document preserved for reference. It mixes historical behavior, earlier agreements and open questions; it is not the authoritative desired workflow. See [workflow-model.md](workflow-model.md) for the desired workflow.

This is a working design and discussion document. **Current** describes existing behavior; **agreed** records feedback for future work; **undecided** identifies a gap.

## Desired workflow template

Use this section to describe the target behavior. Leave anything not yet decided as **open**; existing behavior is not automatically retained. The examples below are prompts, not proposed decisions.

### Normal job example

Describe a representative job from start to finish, including the sections, who performs each action, the expected outcomes and when the job ends:

The overall job workflow is determined by the sequence of sections, and the transitions between them. Each section has 
a set of possible transitions, and the next section is determined by the current section and the event that occurs. The 
happy path is a linear flow, but there a jumps to terminal sections, representing final instructions. Such a section 
correlates to the terminal job status such as COMPLETED, SCRAPPED, REJECTED, FAILED.

The operator executes the workflow in a the happy path. Whenever a decision is required, a technician will step in. His
decision determines the next action (next rule, next section). When a technician executes the workflow, the decision 
options are immediately visible in the frontend page. So, a technician can complete the job without having to wait for 
somebody else.

Each section contains one or more rules. Rule types correlate to the section phase for now. 

### Desired transitions

Add one row per transition. Describe the current state and event in terms that make sense for the desired workflow; include the resulting action or prompt as well as the next state.

| Current state / section | Event and actor | Condition | Next state / section | Resulting action or prompt | Decision status |
|---|---|---|---|---|---|
| Open | Open | Open | Open | Open | Open |

### Exceptions and decisions

- **Failed checks:** Open
- **Corrections and retests:** Open
- **Pauses and resumption:** Open
- **Safety hazards, escalation and review:** Open
- **Rejection, scrapping and other terminal outcomes:** Open
- **Invalid events, permissions and required evidence:** Open

### Current versus desired behavior

For each relevant existing behavior, identify whether it should remain, change or be removed. Leave unreviewed behaviors open.

| Existing behavior | Remain / change / remove / open | Desired behavior or rationale |
|---|---|---|
| Open | Open | Open |

## Application roles

| Role | General responsibility |
|---|---|
| `OPERATOR` | Executes the basic reconditioning workflow. |
| `TECHNICIAN` | Handles escalated devices and provides technical assistance. |
| `SUPERVISOR` | Oversees work within an organization, including role assignment and configuration. |
| `ADMINISTRATOR` | Administers the system and has access across organizations. |

## Job statuses

| JobStatus | Current meaning or finding | Terminal? |
|---|---|---|
| `IN_PROGRESS` | An operator can submit the current action. Safety checks, inspections, corrections and retests run under this status. | No |
| `ESCALATED` | A technician or supervisor must come over at some point. The operator may put the device aside, leave the job and start another device. | No |
| `SAFETY_STOP` | Work stops for a safety hazard in any section; a technician or supervisor comes over and assists. Review policy is described below. | No |
| `AWAITING_SUPERVISOR` | Current lock status, retained temporarily until hazard classification and review flows are agreed. | No |
| `ON_HOLD` | The job is explicitly paused, not merely idle. The operator can leave the job screen and start another job. | No |
| `COMPLETED` | Terminal: the configured workflow has advanced past its last step. | Yes |
| `SCRAPPED` | Terminal: the job is marked scrapped; physical disposal is outside the application. | Yes |
| `REJECTED` | A person ends the job because the device cannot continue through this workflow, without prescribing its destination. The decision-maker and any supplied reason are recorded. | Yes |
| `FAILED` | Terminal failure due to some application error. For now a failed job is a lost job, it cannot be restarted or continued. | Yes |

`OPEN`, `CLOSED`, and `ALL` are query filters (`JobExecutionState`), not job statuses. The API defines `COMPLETED`, `SCRAPPED`, `REJECTED`, and `FAILED` as closed.

`SAFETY_GATE`, `INTAKE`, `INITIALIZING`, and `TECH_REVIEW` have been removed from the API status model. `AWAITING_SUPERVISOR` remains temporarily for existing non-safety locks.

## Configuration section types

The complete configuration of a workflow for a device consists of number configurations sections. 
Each section type has a type that determines it overall meaning in the workflow. The type 
is the same as the section's (primary) rule type, it is not a job status. Configuration sections are 
also used to split the workflow in phases, to keep it manageable and structured for 
all roles involved, in particular the supervisor (managing the workflow) and the 
operator (executing the workflow).

| Type | Meaning |
|---|---|
| `SAFETY_GATE` | The section is intended to check a risk. |
| `INSPECTION_POINT` | Check a certain condition, optionally using a simple tool; |
| `APPROVED_ACTION` | Perform an action, e.g. 'clean brush'. |

## Configuration section definitions

Section names are the primary progress labels, shown alongside the job status. A job retains 
its current section when it stops. The following global definitions are defined for now; 
their meanings are initial interpretations of their names, not specified workflow behavior.


| Section key | Display name | Type | Meaning |
|---|---|---|---|
| `safety-gate` | Safety Gate | `SAFETY_GATE` | Check for hazards before proceeding. |
| `visual-inspection` | Visual Inspection | `INSPECTION_POINT` | Inspect the device for visible defects. |
| `functional-test` | Functional Test | `INSPECTION_POINT` | Check whether the device's functions work. |
| `performance-validation` | Performance Validation | `INSPECTION_POINT` | Assess the device's performance. |
| `corrective-actions` | Corrective Actions | `APPROVED_ACTION` | Perform approved actions to address issues. |
| `reassembly` | Reassembly | `INSPECTION_POINT` | Check the device after reassembly. |
| `final-quality-gate` | Final Quality Gate | `INSPECTION_POINT` | Perform final quality checks. |
| `completed` | Final instructions | `APPROVED_ACTION` | Specific instructions to handle the completed device. |
| `for-scrap` | Recycle Instruction | `APPROVED_ACTION` | Specific instructions to recycle the device. |

Definitions are available phases, not necessarily steps in every job. The seeded global vacuum-cleaner 
configuration uses Safety Gate, Visual Inspection and Corrective Actions, in that order; an organization can 
provide section overrides. Section can be repeated

## Outcomes and responses

There is **no explicit `OK` enum**. In the table, `OK` means a conceptual acceptable result or confirmation, not an API value. The rule answer is a boolean or yes/no value: for `SAFETY_GATE`, **no** means no reported risk and advances; for `INSPECTION_POINT`, **yes** means the inspection passes and advances; for `APPROVED_ACTION`, **yes** confirms the action and advances. The opposite answer is unacceptable. Section-only actions have no rule answer. Required evidence and a valid current action are still required.

The five `UnacceptableResponse` values describe responses to an unacceptable result, not the result itself. Operator selections are subject to rule eligibility, evidence requirements, safety stops and locks:

| Response | Intended concept; details still to decide |
|---|---|
| `ESCALATE` | Stop normal processing and request review by a technician or supervisor. Relationship to the lock and review process needs definition. |
| `SCRAP` | End reconditioning; physical recycling remains outside the application. |
| `CORRECT_AND_RETEST` | Select a configured correction for an eligible inspection and repeat the check without a retry limit. |
| `HOLD` | Pause the job in `ON_HOLD`. For a `SAFETY_GATE` rule, reset the cursor to the start of that section occurrence. |
| `REJECT` | End reconditioning in terminal `REJECTED` status without prescribing subsequent device disposition. |

`ESCALATE`, `HOLD`, `REJECT` and `SCRAP` apply to all rule types. `CORRECT_AND_RETEST` applies only to fixable inspections. The workflow snapshot and rule prompt carry the `fixable` flag, not a response list. Reviewer decisions are independent of operator responses.

### Rule types and default outcomes

`OK` below is an implicit acceptable result, not an enum value. The other entries are default candidate responses to an unacceptable result, not results themselves.

| Rule type | Outcome | Description |
|---|---|---|
| `SAFETY_GATE` | `OK` | No risk reported; the workflow advances. |
| `SAFETY_GATE` | `ESCALATE` | Request review; a safety hazard may require the proposed `SAFETY_STOP` and technician assistance. |
| `SAFETY_GATE` | `HOLD` | Pause work and reset the cursor to the start of the section containing the rule. |
| `SAFETY_GATE` | `SCRAP` | End reconditioning and mark the device for recycling. |
| `SAFETY_GATE` | `REJECT` | End reconditioning without prescribing disposition. |
| `INSPECTION_POINT` | `OK` | The inspection passes; the workflow advances. |
| `INSPECTION_POINT` | `ESCALATE` | Request technician or supervisor review; the proposed `ESCALATED` follow-up remains to be defined. |
| `INSPECTION_POINT` | `HOLD` | Pause work. |
| `INSPECTION_POINT` | `SCRAP` | End reconditioning and mark the device for recycling. |
| `INSPECTION_POINT` | `CORRECT_AND_RETEST` | Select the configured correction and repeat the check; retries are unlimited. |
| `INSPECTION_POINT` | `REJECT` | End reconditioning without prescribing disposition. |
| `APPROVED_ACTION` | `OK` | The action is confirmed; the workflow advances. |
| `APPROVED_ACTION` | `ESCALATE` | Request technician or supervisor review; follow-up remains undecided. |
| `APPROVED_ACTION` | `HOLD` | Pause work. |
| `APPROVED_ACTION` | `SCRAP` | End reconditioning and mark the device for recycling. |
| `APPROVED_ACTION` | `REJECT` | End reconditioning without prescribing disposition. |

While executing the rules the JobStatus is ` IN_PROGRESS`. 

## Decisions on escalations

For an `ESCALATED` job, a technician or supervisor comes over at some point and decides the follow-up. For a `SAFETY_STOP`, a technician or supervisor must attend and assist.

**Current:** A technician or supervisor may resolve an escalated or safety-stopped job within their authorized organization using `UNLOCK_AND_PROCEED`, `RETRY_STEP`, or `SCRAP_DEVICE`, with a written justification. A reviewer may advance past a failed safety check; the app does not itself verify that the hazard is resolved.

The current locked-job workflow uses `AWAITING_SUPERVISOR` and offers the following decisions, with a justification:
** Agreed:** The table below is used to document the decisions available in the `ESCALATED` and `SAFETY_STOP` states.


| Decision | Current behavior or finding |
|---|---|
| `UNLOCK_AND_PROCEED` | Advance past the failed check, or complete the job if it was the last step. This does not verify that a hazard has been resolved. |
| `RETRY_STEP` | Return to the failed check; this does not verify that a correction was performed. |
| `SCRAP_DEVICE` | End the job as `SCRAPPED`; physical disposal remains outside the application. |

** Agreed:** Drop `ROUTE_TECHNICIAN`.

These decisions are distinct from the operator's unacceptable responses above and are not restricted by them.

## Locked outcome: agreed direction

- A safety hazard can cause a `SAFETY_STOP` in any section, not just the safety gate. A rule marked safety-related always triggers a safety stop on an unacceptable result; an operator can also flag an unacceptable result on an unmarked rule as a safety hazard. Work stops, and a technician or supervisor must come over and assist. The job retains the section where it stopped; section names are the primary progress labels, with status shown separately.
- Newly authored rules default to not safety-related; the existing seeded safety-gate rules will be explicitly marked safety-related.
- When an unacceptable outcome causes a lock, a **technician** is the intended reviewer. For an `ESCALATED` job, a technician or supervisor comes over at some point; the operator may put the device aside and start another device. The frontend should ask the system for the names of technicians in the job's organization; assignment and automatic notification have not been agreed.
- A separate locked-outcome message is configurable per rule, defaults to `null`, and is pinned in the workflow prompt. The rule-specific message replaces the shared frontend guidance when present; otherwise the shared message is shown.
- Technician names are looked up within the job's organization; this does not assign or notify anyone.
- For now, an enabled lock on a non-hazardous unacceptable result retains `AWAITING_SUPERVISOR` and takes precedence over operator escalation. Otherwise, the operator may select `ESCALATE` for an unacceptable result.
- Current resolution supports `UNLOCK_AND_PROCEED` (advance or complete), `RETRY_STEP` (return to the failed check), and `SCRAP_DEVICE` (end as scrapped), with a justification. `ROUTE_TECHNICIAN` has been removed. Existing authorization also permits other privileged roles; the agreed authorization for the proposed states is described above.
- The stopped job refreshes automatically and displays the reviewer's decision and any instructions, without requiring operator acknowledgment. The reviewer supplies optional operator instructions separately from the required justification. The app does not physically isolate the device or automatically notify a technician.



## Decisions still needed

Operators are permitted to place and resume holds and to select permitted `REJECT` or `SCRAP` responses. An operator may pause independently of a rule outcome; a hold reason and terminal decision reason are optional, and a held job can resume directly without a separate confirmation. No evidence beyond the rule's existing photo requirements is required.

A mandatory `SAFETY_STOP` takes precedence: an operator cannot request `HOLD` for that result. The section reset for a safety-gate rule applies when an eligible rule hold occurs, not to the safety stop itself.

The operator explicitly selects `CORRECT_AND_RETEST` for a fixable inspection. Correction instructions are optional. After each failed retest, the operator may select another eligible response, including correction. Retries are unlimited and do not automatically trigger review; manual escalation remains available where eligible.

1. Define physical disposition and workplace safety procedures outside the application.
2. Decide whether correction requires a separate status.

## Sources

- `../../app-server/src/main/resources/db/migration/V004__seed_org_version_vacuum_cleaners.sql`: seeded section definitions and vacuum-cleaner configurations.
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`: `JobStatus`, `JobExecutionState`, `UnacceptableResponse`, `EscalationDecision`, `StepAction` and `StepSubmission`.
- `app-server/src/main/java/nl/saxion/e6/recondition/service/ReconditionerTransitions.java`: current rule submission, locking, resolution and advancement.
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/Rule.java`: rule configuration and lock setting.
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/UnacceptableOutcomeType.java`: candidate response descriptions.
