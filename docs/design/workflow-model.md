# Desired workflow

> **Status: Authoritative workflow behavioral specification.** See the [design index](index.md) for scope and document status.

This model specifies required observable workflow behavior, including roles, transitions, safety escalation and scoring.
It also describes design concepts such as the cursor, section-occurrence identity and history model that organize that
behavior. These concepts describe the workflow model, not a mandate for a particular implementation technology.
The broader [functional requirements](../requirements/Functional_Requirements.md) cover additional product scope;
conflicts and unspecified workflow behavior must be flagged for clarification rather than resolved by assumption.

Describe only the workflow you want here. Leave undecided behavior **open**; existing behavior is not automatically 
retained. Earlier discussion is preserved in [workflow-model-previous.md](workflow-model-previous.md) for reference, not as the 
target workflow.

Verification that safety hazards have been resolved, and the physical inspection and actions themselves, are outside
the scope of this app. Physical disposal of scrapped devices and the workflow for devices under repair are also outside
the application.

## Workflow overview

A job starts in `IN_PROGRESS` at the first executable rule and normally progresses through its configured sections
until it reaches `COMPLETED`. A failed safety gate or a request for assistance or review can move it to `ESCALATED`;
section evaluation can also escalate or scrap the job. An operator or technician can pause work with `ON_HOLD`.

A reviewer can resolve an escalation by putting the job on hold, scheduling repair, scrapping the device or terminating
the job. Repair enters `IN_REPAIR`; a completed repair enters `REPAIRED` and restarts the workflow when an operator
resumes it. A repair decision can also be cancelled, returning the job to `ON_HOLD`. Open jobs can be terminated,
and an application failure can move a non-terminal job to `FAILED`.

An authorized technician can undo `COMPLETED` or `SCRAPPED` to correct a human decision error, returning the job to
`ON_HOLD` for an operator to resume. Physical disposal remains outside the application.

`RESUME` has different effects depending on the status: from `ESCALATED` it
[resolves the escalation](#resuming-an-escalated-job) and puts the job on hold; from `IN_REPAIR` it
[cancels repair](#cancelling-repair) and puts the job on hold; from `ON_HOLD` it
[resumes work](#hold) with a phase-dependent reset; and from `REPAIRED` it
[restarts the workflow](#repair_done). See also [undoing a closed job](#undoing-a-closed-job) and
[device under repair](#device-under-repair).

## Application roles

| Role | General responsibility |
|---|---|
| `OPERATOR` | Executes the basic reconditioning workflow. |
| `TECHNICIAN` | Handles escalated devices and provides technical assistance. |
| `SUPERVISOR` | Oversees work within an organization, including role assignment and configuration. |
| `ADMINISTRATOR` | Administers the system across organizations; has supervisor permissions within their own organization and read-only job access elsewhere. |

Every user, regardless of role, is a member of exactly one organization. A TECHNICIAN inherits OPERATOR permissions, 
and a SUPERVISOR inherits TECHNICIAN permissions, within their organization. Restrictions stated specifically for a 
lower role do not automatically restrict a higher role; broader permissions are stated explicitly. General workflow 
and safety rules apply to all roles unless otherwise specified.

Deny access when the user's single organization membership cannot be verified; do not infer membership from a requested job. Membership assignment is outside the MVP. For each request, access follows the membership and roles in its accepted verified token, as specified in [functional requirements §2](../requirements/Functional_Requirements.md#2-user-roles--authentication). Changes apply when a token with updated claims is used; older tokens can retain former access until expiry plus allowed clock skew unless rejected by the per-user issue-time rule. Keycloak token lifetime is administrator-configured; immediate revocation is not required for the MVP.

An ADMINISTRATOR has all non-job permissions and read-only access to jobs across organizations. Within their own 
organization, an administrator also has SUPERVISOR permissions, including job permissions, subject to the same 
workflow and assignment rules. In other organizations, their job access is read-only.

Non-administrators may read all jobs in their own organization, including evidence and history, whether or not they are assigned. Read access does not confer permission to modify a job.

## Workflow configuration

> The configuration-selection requirements in this section and
> [functional requirements §17](../requirements/Functional_Requirements.md#17-configuration-governance--approval-workflow)
> are accepted; the current implementation still follows the previous model.

A job requires a predefined device type and uses only configurations belonging to its organization. Each organization
has at most one configuration set per family; family applicability modes and type lists are removed. Global
configurations are examples, never automatic bases or fallbacks.

If a published type configuration exists, it either works alone or requests the latest published configuration for its
family in the same organization. Reject the start if the requested family configuration is absent. If no published type
configuration exists, the published family configuration may be used alone only when its family-only-start flag permits
it; the flag defaults to enabled and does not control inheritance by a type configuration. Reject a start with no usable
configuration or an invalid effective workflow.

A new type configuration defaults to using its family configuration; the supervisor may choose to make it work alone.
Only when both layers are used, match sections by `sectionKey`. A family section omitted from the type configuration
is inherited unchanged. A type section may use:

- `MERGE`: Requires a matching family section. Retain family rules unless a type rule has the same `ruleKey`; the type
  rule then replaces the family rule completely. Add unmatched type rules. A specified type section setting overrides
  the family value; an omitted setting inherits it. Explicit clearing is not supported.
- `REPLACE`: Use the type section and its rules instead of the matching family section. A replacement with no rules
  removes the matching family section entirely, including its settings and scoring behavior. `REPLACE` may also provide
  a section without a matching family section.

Within each section of a configuration layer, `ruleKey` values must be unique; duplicate keys make the configuration
invalid. The same key may occur in different sections or in matching family and type sections. Effective sections must
also have unique rule keys.

Order effective sections by section `sortOrder` and effective rules within each section by rule `sortOrder`. Duplicate
section orders within the effective workflow or duplicate rule orders within an effective section make the workflow
invalid. Under `MERGE`, section `sortOrder` is inherited or overridden like any other section setting. These ordering
and validation rules also apply when a single configuration layer is used. `INHERIT`, `APPEND` and `LOCKED` are not used.

For each organization-local family and type configuration set, a preview uses the latest draft if present; otherwise,
it uses the published version. Apply the selected versions' flags and validate the resulting effective workflow.
Previews remain isolated and must not automatically use global examples.

Before publication, review changes to the selected family and type configurations and the prospective availability and
validity of affected device types. Explicitly confirm affected types whose prospective workflows are unavailable or
invalid, including those already unavailable. Recheck the reviewed impact at publication and reject a stale review. See
[functional requirements §17.4](../requirements/Functional_Requirements.md#174-layered-configuration--inheritance).
After device type selection, indicate whether an applicable configuration is available for the organization before
the user proceeds. This indication is not a reservation; at job start, atomically recheck availability, select and
validate the effective configuration, and pin the snapshot, rejecting the start if the recheck fails. Preview selection
and snapshot pinning must also be consistent even when publication occurs concurrently. Retain source version
headers, including their status at snapshot creation and configuration set identity, alongside the effective contents.
Draft headers do not preserve earlier draft contents; published version identities provide provenance. Later edits or
publications never change a running job or preview. Existing snapshot machinery
is a foundation, not evidence that these selection and concurrency rules are implemented.

A supervisor may run a clearly labeled preview for their own organization; an administrator may do so acting as a
supervisor in their own organization. A preview simulates the workflow, including completion, scrapping and escalation
screens, without creating an operational job, device history or real escalation, affecting real devices, or appearing
in operational lists or statistics.

A configuration set consists of multiple sections. Each section has a phase type, and sections and phases structure
the work. Each section contains rules executed in configuration order. The happy path runs linearly from the first
section to the end; events may cause an early exit to a terminal state. The job cursor controls movement between rules.

### Sections and phases

The complete configuration of a workflow for a device consists of a number of configuration sections.
Each section has a phase that indicates its overall purpose and groups similar activities performed by the operator.

The section phases are listed below.  

| Type | Meaning | Prevalent Rule type |
|---|---|---|
| `SAFETY_CHECK` | The section is intended to check a risk. | `SAFETY_GATE` |
| `INSPECTION` | Check a certain condition, optionally using a simple tool; | `INSPECTION_POINT` |
| `ACTION` | Perform an action, e.g. 'clean brush'. | `APPROVED_ACTION` |

Any rule type can appear in any phase; the prevalent rule types are typical associations, not restrictions.

Any section can maintain a score for its non-safety rules, see below.

#### Section definitions

Section names are the primary progress labels, shown alongside the job status. A job retains
its current section when it stops. The following global definitions are defined for now;
their meanings are initial interpretations of their names, not specified workflow behavior.


| Section key | Display name | Section phase | Meaning |
|---|---|---|---|
| `safety-gate` | Safety Gate | `SAFETY_CHECK` | Check for hazards before proceeding. |
| `visual-inspection` | Visual Inspection | `INSPECTION` | Inspect the device for visible defects. |
| `functional-test` | Functional Test | `INSPECTION` | Check whether the device's functions work. |
| `performance-validation` | Performance Validation | `INSPECTION` | Assess the device's performance. |
| `corrective-actions` | Corrective Actions | `ACTION` | Perform approved actions to address issues. |
| `reassembly` | Reassembly | `INSPECTION` | Check the device after reassembly. |
| `final-quality-gate` | Final Quality Gate | `INSPECTION` | Perform final quality checks. |

Definitions are available phases, not necessarily steps in every job. The seeded global vacuum-cleaner
configuration illustrates Safety Gate, Visual Inspection and Corrective Actions, in that order; it is not an automatic
base. Within each configuration version, a `sectionKey` may appear at most once. The same key may appear once in
the family version and once in the type version, allowing the type section to override the family section.
Each section occurrence has a distinct identity and order. The cursor, rule outcomes and
section scores identify the occurrence to which they belong.

Configure only applicable sections before starting a job. Operators cannot skip a configured section in the MVP;
empty sections are passed over automatically. If a step is unsafe or uncertain, request assistance or review rather
than skip it. Safety stakeholders should validate configured workflows before use.

### Rules

A rule is the smallest executable item in the workflow. Rules contain instructions for the operator and are executed
in their order in the section. The rule type determines its overall meaning:

| Type | Meaning |
|---|---|
| `SAFETY_GATE` | The section is intended to check a risk. |
| `INSPECTION_POINT` | Check a certain condition, e.g., 'Are cracks present?' |
| `APPROVED_ACTION` | Perform an action, e.g. 'clean brush'. |

Safety-gate outcomes are enforced immediately; other rule outcomes are evaluated at the end of the section. A safety
rule may specify a flag to scrap the device on failure, default set to false. Otherwise, a failed safety issue will 
escalate so that a technician can check. The application cannot and does not prevent the operator from continuing with a different job.

#### Rule attributes by rule type

The rule entity uses a unified data model across all three rule types, but each type restricts and utilizes a specific subset of attributes. The table below defines which attributes apply to each rule type and how they govern workflow authoring and execution:

| Attribute | `SAFETY_GATE` | `INSPECTION_POINT` | `APPROVED_ACTION` | Description and Workflow Behavior |
|---|:---:|:---:|:---:|---|
| `ruleKey`, `displayName`, `prompt` | **Yes** | **Yes** | **Yes** | Core definition: stable unique business key, display header, and operator-facing question or instruction. |
| `deviceFamily`, `organization` | **Yes** | **Yes** | **Yes** | Scoping & ownership: governs inheritance, applicability across device families, and organizational boundaries. |
| `hazardousAnswer` | **Yes** (Mandatory) | No | No | Defines which operator response (`YES` or `NO`) indicates a detected hazard (`FAIL`). Forbidden on other rule types. |
| `safetyPriority` | **Yes** | No | No | Escalation priority (`NORMAL` or `URGENT`) assigned to the job when the safety gate fails. |
| `scrapOnFailure` | **Yes** | No | No | If `true`, failure transitions the job immediately to `SCRAPPED` (`EV_SCRAP`) instead of `ESCALATED` (`EV_REVIEW`). |
| `handlingInstructions` | **Yes** | No | No | Physical safety and disposal handling instructions presented immediately to the operator upon failure. |
| `riskCharacteristic` | **Yes** | No | No | Traceable risk category checked by this safety gate (e.g., mains voltage, battery hazard). |
| `photoRequired` | No | **Yes** (Enforced on `FAIL`) | No | If `true`, operator must capture defect photo evidence before a `FAIL` outcome can be submitted. Forbidden on safety gates and actions. |
| `fixable` | No | **Yes** | No | Indicates whether an identified defect can be repaired before retesting. Forbidden on safety gates and actions. |
| `correctiveAction` | No | **Yes** (Requires `fixable`) | No | Remediation guidance for repairable defects. Strictly requires `fixable == true`. |
| `scoreWeight` *(section link)* | **Ignored** (Never scored) | **Yes** | **Yes** | Section score contribution. Safety gates are pure pass/fail gates and are strictly excluded from section scoring. |
| `sortOrder` *(section link)* | **Yes** | **Yes** | **Yes** | Execution order within the containing section. |
| `retired` | **Yes** | **Yes** | **Yes** | If set the rule can no longer be used in new sections.|


## Job statuses

| JobStatus | Current meaning or finding | Terminal? |
|---|---|---|
| `IN_PROGRESS` | An operator can submit the current action. Safety checks, inspections, corrections and retests run under this status. | No |
| `ESCALATED` | The job is blocked pending review by a technician or supervisor. A different job can be worked on. | No |
| `ON_HOLD` | The job is explicitly paused. The operator can leave the job screen and start another job. | No |
| `IN_REPAIR` | The technician has decided to let the device be repaired. | No |
| `REPAIRED` | Repair is reported complete; the workflow will restart at the beginning when an operator resumes it. | No |
| `PENDING_EVIDENCE` | A completion or scrap disposition has been decided but required evidence remains outstanding. | No |
| `COMPLETED` | Terminal: the configured workflow has advanced past its last step. | Yes |
| `SCRAPPED` | Terminal: the job is marked scrapped; physical disposal is outside the application. | Yes |
| `TERMINATED` | A person ends the job because the device cannot continue through this workflow.| Yes |
| `FAILED` | Terminal failure due to some application error. The error will be recorded. | Yes |

`OPEN`, `CLOSED`, and `ALL` are query filters (`JobExecutionState`), not job statuses. The API defines `COMPLETED`, 
`SCRAPPED`, `TERMINATED`, and `FAILED` as closed. Open covers the other statuses, including `PENDING_EVIDENCE`.
`COMPLETED` and `SCRAPPED` are closed but can be reopened by `UNDO`; after the transition to `ON_HOLD`, the job is open.
`TERMINATED` and `FAILED` cannot be undone.

### Status-specific instructions

Status-specific instructions are content, not executable rules. They do not participate in rule ordering, cursor
movement, scoring or completion.

Optional instructions may be configured for `ON_HOLD`, `ESCALATED`, `IN_REPAIR`, `COMPLETED` and `SCRAPPED`.
For each status, a nonblank type instruction overrides the selected family instruction; a missing or blank value
falls back to the selected family instruction. The effective instructions are pinned in the job snapshot at creation.
When configured instructions are absent, the frontend or backend provides standard instructions for the status.
The frontend or backend also provides standard instructions for `FAILED` and `TERMINATED`.

For `REPAIRED`, use the standard message: “Repair is complete. Select `RESUME` to restart the workflow from the beginning.”

Display the applicable instructions after the status change and when an authorized user reopens the job in that status.
Acknowledgment is not required to leave, resume or resolve the job, and no acknowledgment is recorded.

## Workflow runtime model

The workflow runtime model is a representation of the current state of a job within the workflow. It includes the 
current job status, a cursor pointing to the current section, and the current rule within that section. The 
runtime model is used to determine the next steps to take in the workflow.

The first executable rule is the first rule in configuration order, skipping empty sections. Creating a job and starting
it are one atomic operation: the job enters `IN_PROGRESS` with its cursor at the first executable rule. A configuration
with no rules produces an error and no job is created.

We use a state-transition machine to model the workflow. Operator or technician inputs, the current state and the
workflow configuration determine the next event. The event and current state determine the transition and trigger an
action. The next state may be the same state.

## Assignment and handover

A job belongs to the organization of the user who creates it. Any operator in that organization may create and start
a job, becoming its assigned operator.

The job remains owned by its creation-time organization when an assigned operator changes organization. With a token
reflecting the change, the former operator can no longer act on that job or see it unless they are an administrator,
whose cross-organization access is read-only. There is no automatic transfer or reassignment. The original organization arranges handover outside the
application: for an `IN_PROGRESS` job, a technician puts it `ON_HOLD`, and an operator in that organization resumes it
to take assignment. Other statuses follow their existing authorized transitions before work can be reassigned.

While a job is `IN_PROGRESS`, only its assigned operator may answer rules or issue operator commands. To hand it over,
the assigned operator or a technician puts it `ON_HOLD`. Requesting a technician to assist with a handover is outside
the application.

The assigned-operator requirement for answering rules applies to operators, technicians and supervisors.
An administrator who is a member of the job’s organization may answer rules when assigned to the job, like any other 
supervisor. A technician who needs to answer rules on another operator's job must first put it `ON_HOLD` and resume it 
to take assignment. A technician may hold another operator's `IN_PROGRESS` job or terminate any open job within the
job's organization. These permissions also apply to supervisors and administrators who have supervisor permissions in
that organization.

Any operator in the job's organization may resume it from `ON_HOLD` or `REPAIRED`. The operator who resumes it becomes
the assigned operator. Resuming from `ON_HOLD` follows the rules described under `HOLD`.
Any operator in the job's organization may also terminate it in either status without taking assignment.

## Operator input at each step

| Decision | Description |
|---|---|
| `PASS` | The safety check, inspection or action was successful. |
| `FAIL` | The safety check, inspection or action was unsuccessful. |


For SAFETY_GATE rules, the operator gets a question. A positive answer means FAIL, a negative answer is PASS. It is the 
responsibility of the Supervisor to formulate the question in the right way. The application will not verify the 
contents of the question. Existing questions will be rewritten where necessary, this is the responsibility of the 
supervisor. The UI is responsible for coupling the right buttons to the `PASS` and `FAIL` outcomes.

A safety rule may specify physical handling instructions in the job's pinned effective configuration. When the rule
fails, display any configured instructions immediately alongside the resulting status: `ESCALATED`, `PENDING_EVIDENCE`
or `SCRAPPED`. Evidence capture shall not delay their display. If no instructions are configured, show no rule-specific
instructions.

Keep the instructions for each active failed safety outcome accessible on the job screen, including when an authorized
user reopens or views the job, alongside applicable status-specific instructions. Scheduling repair, deciding to scrap
or terminating the job does not itself clear that outcome: its instructions remain visible in `IN_REPAIR`,
`PENDING_EVIDENCE`, `SCRAPPED` and `TERMINATED` while it remains active.

When `REPAIR_DONE` clears all active outcomes, show their instructions only in history. A `RESUME`, `UNDO` or `GO_BACK` moves
instructions for an outcome to history when it clears that outcome, including any outcomes cleared by a subsequent
phase-specific operator resume. Instructions for other active failed safety outcomes remain visible. If a rule fails
again after its previous outcome was cleared, display its configured instructions again.

For MVP visual inspection, present **No defect found** → `PASS` and **Defect found** → `FAIL`. For guided corrective  
actions, present **Issue corrected** → `PASS` and **Issue not corrected** → `FAIL`. Show one observation or action at  
a time with clear instructions that do not require technical diagnosis. The Job API receives the mapped `PASS` or  
`FAIL` outcome. Dedicated functional-test presentation is deferred with US-6.2.

If the operator cannot determine an answer or cannot safely perform the step, they should not guess; they can request  
assistance via `TECH_REVIEW`, subject to the command rule below. This is a command, not an  
additional answer. The workflow engine evaluates the current state and the operator input.

An inspection or action rule can be answered FAIL, but that does not necessarily mean the job fails: these outcomes are 
evaluated together at the end of the section. 

The evaluation proceeds as follows:
1. Record the rule’s PASS or FAIL outcome. If a safety rule fails, emit EV_REVIEW or EV_SCRAP, dependent on the rule  
   evaluation.
2. Otherwise, if more rules remain in the current section, emit EV_PASS to advance to the next rule.
3. If this was the last rule in the section, evaluate the section. Emit EV_SCRAP or EV_REVIEW if its 
   evaluation requires it.
4. If the section passes, emit EV_PASS to advance to the next rule in the next non-empty section, or EV_COMPLETED if no 
   rules remain.

The cursor moves only when the selected event is applied by the state transition table.

## Photo evidence and final disposition

Intake and final photo requirements are independent of rule-photo requirements and each default to `false`; there is no
section photo requirement. A required intake photo blocks rule answers until attached or waived, but does not prevent
`HOLD`, `TECH_REVIEW` or authorized `TERMINATE` under their normal rules. If scrapping is decided while it is
outstanding, enter `PENDING_EVIDENCE` until it is attached or waived. A final photo documents the device's condition at
the final disposition, not necessarily a device ready for reuse.

Every rule may independently configure `requirePhotoOnPass` and `requirePhotoOnFail`:

| Rule type | `requirePhotoOnPass` default | `requirePhotoOnFail` default |
| --- | --- | --- |
| Safety | `false` | `true` |
| Inspection | `false` | `true` |
| Action | `true` | `false` |

An outcome may be recorded and the workflow may proceed without its required photo; record the missing photo as
outstanding. Associate the requirement and its photo or waiver with the specific outcome.

Safety escalation and direct scrapping are not delayed for photo capture. Escalation is not a final disposition; if review resumes the job, final evidence is due at the 
eventual completion or scrap decision.

Required rule photos apply only to active outcomes. When `GO_BACK`, `UNDO`, `RESUME` or `REPAIR_DONE` clears
an outcome, its outstanding photo no longer blocks completion or scrapping. Existing photos, waivers and history remain
preserved. A new outcome requires its own photo or authorized waiver when configured, including after repair; evidence
for an earlier outcome does not satisfy it.

When completion or scrapping is decided, including automatic scoring and reviewer decisions from `ESCALATED` or  
`IN_REPAIR`, enter `PENDING_EVIDENCE` if a required intake, final or active outcome photo has not been  
attached or waived. Record the intended disposition and the originating decision, retain the cursor and close any  
active escalation when leaving `ESCALATED`. If no evidence is outstanding, transition directly to the intended terminal 
status. Once all outstanding evidence is satisfied, transition automatically to that recorded status. The pending  
status is not a completed or scrapped job and cannot be undone as one.

An authorized technician or supervisor in the job's organization may waive an outstanding required photo if taking it  
is unsafe or impossible; record the reason and actor. Administrators have this authority only within their own  
organization. Never require someone to approach or handle an unsafe device for evidence. Authorized users may attach  
outstanding photos; access is subject to job organization and assignment permissions. Safety stakeholders must review  
the handling and waiver rules.

Associate intake photos and waivers with the job and intake event, rule photos and waivers with the job and specific
rule outcome, and final photos and waivers with the job and specific completion or scrap
disposition. Classification is a planned job variable, not a separate evidence owner; final evidence belongs to the
disposition and is retained even without a classification. Retain photos, waivers and their immutable history
indefinitely in both the MVP and production.

The assigned operator and technicians and supervisors in the job's organization may attach evidence and add evidence
corrections in any non-terminal status, including `ESCALATED` and `PENDING_EVIDENCE`, subject to workflow and safety
rules. Administrators have these permissions only in their own organization. A correction may designate a different
photo as satisfying a requirement; record the actor and reason and preserve the original photo and its history. Evidence
and audit history cannot be overwritten or deleted. A correction cannot waive a required photo; waiver authority remains
as stated above. Once all outstanding evidence is
satisfied, the pending disposition transitions automatically. Closed jobs remain locked; corrections are permitted only
after an authorized `UNDO` reopens an eligible job.

Evidence, correction and waiver actions, pending disposition and terminal transition are subject to job-wide
stale-request rejection and atomic history/state updates. Preserve earlier evidence on `UNDO`, but a new final
disposition requires its own final photo or waiver if configured; old evidence remains historical. Termination and
application failure retain their existing non-terminal behavior while evidence is pending.

## Section evaluation

### Section score
The section score represents the estimated quality of the device on a scale from 0 to 10. It is calculated after
the last rule in the section has been answered, after any safety rule has been enforced.

Scored rules are `INSPECTION_POINT` and `APPROVED_ACTION` rules with a weight greater than zero. Safety rules and
rules with a null or zero weight are excluded. The weight is stored on `ConfigSectionRule`, so the same rule can have different
weights in different sections. Weights are decimal numbers from 0 to 10 and default to null. Compare the score to each
cutoff exactly, without rounding: compare 10 times the passed-weight sum with the cutoff times the total-weight sum.
Rounding for display must not affect the evaluation.

For a section with scored rules, calculate the normalized weighted sum:

**Score = 10 × (sum of weights of passed scored rules) / (sum of weights of all scored rules)**

For example, with weights 2, 3, and 5, passing the first two gives 10 × 5 / 10 = 5. Passing all three gives 10.

Each section with scored rules, regardless of phase, defines a scrap cutoff and an escalation cutoff. Both are
decimal numbers satisfying 0 ≤ scrap cutoff ≤ escalation cutoff ≤ 10. For sections without scored rules, the cutoffs
are optional; if supplied, both must be supplied and validated as a pair. They have no effect without scored rules.
Each section also has a boolean `scrapOnAllScoredRulesFail`, defaulting to `true` when omitted. It is part of the
effective configuration captured in the job snapshot and has no effect in a section without scored rules.
Evaluate a section with scored rules in this order:

1. If all scored rules failed, emit `EV_SCRAP` when `scrapOnAllScoredRulesFail` is `true`; otherwise emit 
   `EV_REVIEW`.
2. Otherwise, if the score is below the scrap cutoff, emit `EV_SCRAP`.
3. Otherwise, if the score is below the escalation cutoff, emit `EV_REVIEW`.
4. Otherwise, the section passes, including when its score equals the escalation cutoff.

All scored rules failing follows the configured outcome regardless of the cutoff values, including when the scrap  
cutoff is zero. Zero-weight rules and safety rules do not affect whether all scored rules failed. A cutoff of 10
requires all scored rules to pass to reach that cutoff.

Equal cutoffs disable score-based escalation, but all scored rules failing still follows the configured outcome. With
both cutoffs set to zero, all scored rules failing causes scrapping or escalation according to the setting;
otherwise, the section passes.

A section without scored rules passes without calculating a score, once its safety gates have passed. An empty section
is skipped when looking for the next rule. After a section passes, emit `EV_PASS` if more rules remain, or
`EV_COMPLETED` otherwise.

### Evaluation precedence
Evaluate operator or technician commands as commands. For a rule answer, enforce the current safety rule first. A
passed safety rule does not interrupt evaluation. If the answer is for the last rule of a section and safety
enforcement does not produce an event, evaluate the section using the ordered conditions above: scrap, escalation,
and pass, with the all-scored-rules-failed outcome evaluated first. Only after a section passes can the workflow advance or complete.


## Operator commands (or decisions)

In general the workflow engine determines the next steps to take. The operator can also issue commands during workflow
execution, subject to [assignment and handover](#assignment-and-handover) and the status and section phase restrictions
below.

| Command | Current JobStatus | Section Phase | Description |
| --- | --- | --- | --- |
| `GO_BACK` | `IN_PROGRESS` | any phase | Go to the previous rule, if one exists. |
| `HOLD` | `IN_PROGRESS` | any phase | Safely pause the job, e.g. because of waiting for a part. |
| `RESUME` | `ON_HOLD`, `REPAIRED` | any phase | Resume the job according to the rules under `HOLD` and `REPAIR_DONE`. |
| `TECH_REVIEW` | `IN_PROGRESS` | any phase | Request a review. |
| `TERMINATE` | `IN_PROGRESS`, `ON_HOLD`, `REPAIRED` | any phase | Abort the job. |

The commands are buttons in some form in the Operator GUI. A button is disabled when the command is not allowed.
The backend rejects requests for commands that are not allowed, including requests that violate these status, phase or
cursor restrictions.

### GO_BACK
`GO_BACK` moves the cursor to the previous executable rule in configuration order, skipping empty sections. The command
is disabled at the first executable rule, and the backend rejects a request to go back from it.

Clear the active outcomes of the target rule and all later rules. Retain calculated scores for sections entirely before
the target section, and discard scores for the target section and all later sections. Outcomes before the target remain
active. Previous answers and the `GO_BACK` action remain in the immutable job history; uploaded evidence is not
automatically deleted.

The operator must answer each revisited rule again; invalidated outcomes are not automatically reused. Safety failures
are enforced immediately, and each section is reevaluated when its last rule is answered, using the normal scrap,
escalation and completion rules.

There is no limit to the number of `GO_BACK` commands. Each command moves one executable rule backward and invalidates
outcomes from the new target onward.

### HOLD
Hold is used to pause the job, e.g. because of waiting for a part. The assigned operator or a technician may hold an
`IN_PROGRESS` job in any phase, including `SAFETY_CHECK`.

When an operator resumes from `ON_HOLD` in a `SAFETY_CHECK` section, reset the cursor to the first rule of that section
occurrence. Clear active outcomes for that section and all later rules, and discard scores for that section and later
sections. Retain outcomes and scores for earlier sections, previous answers and decisions in the immutable job
history, and uploaded evidence. The operator answers the restarted section again, with normal safety enforcement and
section evaluation.

The application does not enforce a maximum duration for a SAFETY_CHECK section.

In other phases, resuming from `ON_HOLD` leaves the cursor and existing active outcomes unchanged, even if the section
contains `SAFETY_GATE` rules. Restarting depends on the section phase, not on the types of its rules.

### TECH_REVIEW
The Tech Review command is used to escalate a job to a technician or supervisor for review. The job 
is blocked until the review is completed. The operator can continue with a different job.

### TERMINATE
Terminate is used to abort the job. 

## Technician (or supervisor) decisions on escalations

Whenever a job leaves `ESCALATED`, close the active escalation, including when the job transitions to `FAILED` after  
an application failure. Retain the relevant decision or failure in the immutable job history. Closing
an escalation due to an application failure does not imply that the underlying issue was resolved.

Escalation blocks the affected job pending review by a technician or supervisor; the operator can 
start a different job.

A technician or supervisor may resolve an escalated job within their authorized organization using 
`TERMINATE`, `RESUME`, `SCRAP_DEVICE` or `REPAIR`, with a written justification. A reviewer 
may resume a failed safety check after which the operator performs the check again; the app does not itself verify that 
the hazard is resolved. 

| Decision | Description|
|---|---|
| `RESUME` | Resolve the escalation and put the job on hold for an operator to resume. | 
| `SCRAP_DEVICE` | Decide on `SCRAPPED`, subject to the evidence gate; physical disposal remains outside the application. |
| `REPAIR` | Schedule the device for repair. The repair procedure is out of scope for the app.|
| `TERMINATE` | Abort the Job. | 

Each command or decision is discussed in the next subsections.

### Resuming an escalated job
A `RESUME` decision resolves the escalation and puts the job `ON_HOLD`:
- For an escalation caused by a single rule failure (such as a safety rule) or an operator `TECH_REVIEW` request, clear
  the current rule's active outcome, if present, and leave the cursor on that rule. If the rule is unanswered, clearing
  its outcome has no effect.
- For an escalation caused by a section score, reset the section cursor to the first scored rule of that section. Clear
  active outcomes of the first scored rule and all subsequent rules in that section, and discard the section score. Active
  outcomes for any rules preceding the first scored rule in that section (such as passed safety gates) remain active.

The original answers, scores, and the reviewer's justification remain in the immutable job history. Uploaded evidence
is not automatically deleted; outstanding photo requirements apply only to active outcomes as defined in the evidence
lifecycle.

Discard any score for the current section, retaining scores for earlier sections. An operator must then resume the job
from `ON_HOLD`, becoming its assigned operator. That operator resume follows the phase-specific rules under `HOLD`,
including restarting a `SAFETY_CHECK` section if applicable. In other phases, the operator resumes at the cursor, answers
each revisited rule again, and the section is reevaluated when its last rule is answered again.

### SCRAP_DEVICE
The Technician decides to scrap the device.  

### REPAIR
The technician schedules the device for repair. The workflow leading to a repaired device is out of scope for this
application. When the device is returned, a technician has to let the operator know what to do next. See
[Device under repair](#device-under-repair). The JobStatus will be set to `IN_REPAIR`.

### TERMINATE 
Technician is authorized to abort an open job.

## Undoing a closed job

An authorized technician may issue `UNDO` on a `COMPLETED` or `SCRAPPED` job in their organization to correct a human
decision error. Supervisors and administrators within their own organization inherit this permission; administrators
have only read-only job access in other organizations. The backend rejects unauthorized requests and requests for any
other status. There are no time limits, disposal checks or other reopening restrictions. The technician is responsible
for handling the physical state of the device; the application does not track or confirm disposal.

`UNDO` puts the job `ON_HOLD`, retaining its current section occurrence and rule cursor. Clear the current rule's
active outcome, if present, and discard the current section's score. Retain earlier outcomes and scores, immutable
history and uploaded evidence. Record the decision, actor, invalidation and status transition atomically. An operator
must then resume the job, becoming its assigned operator; the phase-specific rules under `HOLD` apply, including
restarting a `SAFETY_CHECK` section. The current rule must be answered again, and the section is reevaluated normally.

Show `UNDO` only to authorized users for eligible statuses. Display the applicable `ON_HOLD` instructions after the
transition. A stale request is rejected under the concurrency rules below.

## Device under repair
In case of a job status `IN_REPAIR`, a Technician can decide on the next step. Each decision requires a written
justification, recorded in the immutable job history. A `TERMINATE` is also an option.

| Decision | Description |
|---|---|
| `REPAIR_DONE` | Repair succeeded; the cursor is reset to the first executable rule. |
| `RESUME` | Cancel the repair decision and put the job on hold for an operator to resume. |
| `SCRAP_DEVICE` | Repair was unsuccessful; the device is designated for scrapping.  |

### REPAIR_DONE
When the technician marks the repair complete, the same job enters `REPAIRED` using its existing immutable configuration.
Reset the cursor to the first executable rule, as defined in the workflow runtime model.

Clear all active rule outcomes and discard calculated section scores. Keep previous answers, repair decisions and other
events in the immutable job history; do not automatically delete uploaded evidence.

On `RESUME`, the operator answers every rule again. Apply the normal safety enforcement and section evaluation rules;
do not reuse previous outcomes.

### Cancelling repair
A `RESUME` decision cancels the repair decision and puts the job `ON_HOLD`. It applies the same outcome, score, history
and evidence handling as `RESUME` under Technician decisions on escalations, leaving the cursor on the current rule.
An operator must then resume the job, becoming its assigned operator, under the phase-specific rules in `HOLD`.

### SCRAP_DEVICE
The technician decides to scrap the device. The application records the `SCRAP_DEVICE` decision and applies the evidence gate before `SCRAPPED`. Physical disposal is outside the application and is not tracked or confirmed.

## Technical model

### Concurrency and atomicity

Process each answer or command atomically against the current job state. Any committed modification to a job makes
requests based on an earlier state stale, even if its status and cursor are unchanged. Read-only access does not.
An answer identifies the job, section occurrence, rule and observed job state; a command identifies the job and
observed job state. Reject a stale request without applying its changes; the user must review the current job state
before deciding what to do next. The mechanism for identifying the observed state belongs in the API or technical design.

A concurrency conflict is not an application failure. Failure recording must also check and update the current job
state atomically.

### Persistence model

The backend maintains a Job table representing the current state of each job. It contains the job’s status, cursor,
assigned operator, timestamps and owning organization. The Job table is updated atomically.

A history of the job should be maintained. A history record is append-only and records
rule answers, commands and decisions, including the actor, timestamps and justifications. It also records, in order,
which outcomes are invalidated by a reset. Historical rows are not updated or deleted.

Active outcomes are derived by processing answers and invalidations in order, identified by section occurrence and
rule. An invalidated outcome is not reused; a new answer becomes active only when it is submitted. Each operation's
history and current-state changes are recorded atomically.

The detailed contents of the tables are to be specified later on implementation. The goal is to track the
complete life-cycle of each Job.

### Workflow events

Evaluation of JobStatus and condition will create an event. The event steers the job to the next transition.

| JobStatus | Condition | Event |
|---|---|---|
| IN_PROGRESS | Non-safety rule fail and more rules to execute in same section| EV_PASS |
| IN_PROGRESS | Non-safety rule pass and more rules to execute in same section| EV_PASS |
| IN_PROGRESS | Safety rule pass and more rules to execute in same section| EV_PASS |
| IN_PROGRESS | Safety rule fails and `scrapOnFailure` is `true` | EV_SCRAP |
| IN_PROGRESS | Safety rule fails and `scrapOnFailure` is `false` | EV_REVIEW |
| IN_PROGRESS | All scored rules failed and `scrapOnAllScoredRulesFail` is `true` | EV_SCRAP |
| IN_PROGRESS | All scored rules failed and `scrapOnAllScoredRulesFail` is `false` | EV_REVIEW |
| IN_PROGRESS | Not all scored rules failed and section score below scrap cutoff | EV_SCRAP |
| IN_PROGRESS | Not all scored rules failed and section score is at or above scrap cutoff but below escalation cutoff | EV_REVIEW |
| IN_PROGRESS | Section pass and more rules to execute| EV_PASS |
| IN_PROGRESS | Section pass and no more rules to execute   | EV_COMPLETED |
| IN_PROGRESS | GO_BACK command issued | EV_GO_BACK |
| IN_PROGRESS | TECH_REVIEW command issued | EV_REVIEW |
| IN_PROGRESS | HOLD command issued in any phase | EV_HOLD |
| ESCALATED | REPAIR command issued  | EV_REPAIR |
| ESCALATED | RESUME command issued  | EV_RESUME |
| ESCALATED | SCRAP_DEVICE command issued  | EV_SCRAP |
| ON_HOLD | RESUME command issued  | EV_RESUME |
| IN_REPAIR | REPAIR_DONE command issued  | EV_REPAIRED |
| IN_REPAIR | SCRAP_DEVICE command issued  | EV_SCRAP |
| IN_REPAIR | RESUME command issued  | EV_RESUME |
| PENDING_EVIDENCE | All required evidence attached or waived | EV_EVIDENCE_SATISFIED |
| REPAIRED | RESUME command issued | EV_RESUME |
| COMPLETED | UNDO command issued | EV_UNDO |
| SCRAPPED | UNDO command issued | EV_UNDO |
| non-terminal | Application failure | EV_FAILURE |
| non-terminal | TERMINATE command issued  | EV_TERMINATE |

### State transition table
The state transition table defines the navigation flow from one state to the next and the events that trigger the 
transition. The job maintains a cursor to the active rule being processed. Some events move the cursor forward,
`GO_BACK` moves it backward (if possible), and some events do not move it. When the Rule Cursor cell is empty in the
table below, the event does not affect the cursor.

For `EV_COMPLETED` and `EV_SCRAP`, the listed terminal transition is conditional: if required evidence is outstanding, 
enter `PENDING_EVIDENCE` instead and retain the intended terminal status. Evidence satisfaction then applies the  
recorded disposition.

| Event | Current JobStatus | Next JobStatus| Rule Cursor | Description |
|---|---|---|---|---| 
| EV_COMPLETED | IN_PROGRESS | COMPLETED | | Successful job completion |
| EV_EVIDENCE_SATISFIED | PENDING_EVIDENCE | COMPLETED or SCRAPPED | | Apply the recorded disposition |
| EV_FAILURE | non-terminal state | FAILED | | Application failure |
| EV_GO_BACK | IN_PROGRESS | IN_PROGRESS | Reverse| Go back to previous rule |
| EV_HOLD | IN_PROGRESS | ON_HOLD | | Job is put on pause |
| EV_PASS | IN_PROGRESS | IN_PROGRESS | Advance| Successful processing, go to next rule|
| EV_RESUME | ESCALATED | ON_HOLD | Conditional reset | Resolve escalation and pause for operator resumption; for section-score escalations, reset cursor to the first scored rule |
| EV_RESUME | ON_HOLD | IN_PROGRESS | Conditional reset | Resume the workflow; restart the current `SAFETY_CHECK` section as described under `HOLD` |
| EV_REPAIR | ESCALATED | IN_REPAIR | | Device will be repaired |
| EV_REPAIRED | IN_REPAIR | REPAIRED | Reset| Mark device as repaired; reset the job cursor to the first executable rule.|
| EV_RESUME| IN_REPAIR | ON_HOLD | | Cancel repair and pause for operator resumption | 
| EV_RESUME| REPAIRED | IN_PROGRESS | | Resume the workflow | 
| EV_REVIEW | IN_PROGRESS | ESCALATED | | Review required |
| EV_SCRAP | ESCALATED | SCRAPPED | | Device will be scrapped |
| EV_SCRAP | IN_REPAIR | SCRAPPED | | Device will be scrapped |
| EV_SCRAP | IN_PROGRESS | SCRAPPED | | Severe safety issue or bad score, scrap device   |
| EV_TERMINATE | non-terminal state | TERMINATED | | Terminate job |
| EV_UNDO | COMPLETED | ON_HOLD | | Reopen the job; invalidate the current outcome and section score |
| EV_UNDO | SCRAPPED | ON_HOLD | | Reopen the job; invalidate the current outcome and section score |

The diagram visualizes the table above; the table and its evidence condition remain authoritative. `EV_TERMINATE` and
`EV_FAILURE` apply to every non-terminal status shown in the group.

```mermaid
stateDiagram-v2
    state "Non-terminal statuses" as open {
        IN_PROGRESS --> IN_PROGRESS: EV_PASS / EV_GO_BACK
        IN_PROGRESS --> ESCALATED: EV_REVIEW
        IN_PROGRESS --> ON_HOLD: EV_HOLD
        ESCALATED --> ON_HOLD: EV_RESUME
        ESCALATED --> IN_REPAIR: EV_REPAIR
        IN_REPAIR --> ON_HOLD: EV_RESUME
        IN_REPAIR --> REPAIRED: EV_REPAIRED
        ON_HOLD --> IN_PROGRESS: EV_RESUME
        REPAIRED --> IN_PROGRESS: EV_RESUME
        IN_PROGRESS --> PENDING_EVIDENCE: EV_COMPLETED or EV_SCRAP / evidence outstanding
        ESCALATED --> PENDING_EVIDENCE: EV_SCRAP / evidence outstanding
        IN_REPAIR --> PENDING_EVIDENCE: EV_SCRAP / evidence outstanding
    }
    IN_PROGRESS --> COMPLETED: EV_COMPLETED / no evidence outstanding
    IN_PROGRESS --> SCRAPPED: EV_SCRAP / no evidence outstanding
    ESCALATED --> SCRAPPED: EV_SCRAP / no evidence outstanding
    IN_REPAIR --> SCRAPPED: EV_SCRAP / no evidence outstanding
    PENDING_EVIDENCE --> COMPLETED: EV_EVIDENCE_SATISFIED / completion disposition
    PENDING_EVIDENCE --> SCRAPPED: EV_EVIDENCE_SATISFIED / scrap disposition
    COMPLETED --> ON_HOLD: EV_UNDO
    SCRAPPED --> ON_HOLD: EV_UNDO
    open --> TERMINATED: EV_TERMINATE
    open --> FAILED: EV_FAILURE
```

### Failure Handling
An event without a matching transition for the current job status throws `UnmatchedEvent`. For this and other
unexpected errors while processing an existing job, roll back the triggering operation, including any answer,
outcome or cursor changes, and use the failure-recording process below.

Expected rejections, including invalid commands and concurrency conflicts, are not application failures and do not
mark the job `FAILED`. If job creation fails and is rolled back, there may be no job to mark `FAILED`.

In a separate transaction, record the error and atomically check the current job state. If the job is non-terminal 
and has not changed since the failed operation, apply EV_FAILURE to mark it FAILED.

If the job is terminal, preserve its status. If it has changed since the failed operation, preserve its current state 
and alert for operational review. In both cases, record the original error without changing the job. A change includes 
any committed job modification, not only a status or cursor change.

If failure recording cannot be persisted, log and alert the failure for operational recovery. Do not report the job 
as FAILED unless that status was persisted. Retry or recovery must atomically recheck whether the job is terminal or 
has changed before applying EV_FAILURE.


