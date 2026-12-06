# User Stories of the Guided Reconditioning Application – Household Electrical & Electronic Devices

> **Review status: Authoritative.** See the [requirements index](index.md). These stories include older workflow 
> assumptions and conflicting evidence priorities; they are not implementation status.
> The accepted configuration-selection requirements are not yet implemented; see [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance).

This document contains the **user stories** for the Guided Reconditioning Application, grouped by epic and ordered by story ID.
The MVP includes all Must-have user stories plus necessary supporting behavior of the workflow model. Any conflict 
between a user story and the workflow model must be resolved 
explicitly.

## MoSCoW Categorization
To prioritize the delivery of these functions, the MoSCoW method is used:
- **Must Have (M):** Critical requirements that form the core of the application and form the MVP. Without these, the product cannot be used.
- **Should Have (S):** Important requirements that are not vital for the initial release but add significant value.
- **Could Have (C):** Desirable requirements that will be implemented if time and resources permit.
- **Won't Have (W):** Requirements that are out of scope for the current application but may be considered for future versions.


Notation:
> **As a [role], I want [capability], so that [value].**

---

### EPIC 1 – User Access & Security

#### US‑1.1 User Login [M]
**As a user**, I want to securely authenticate via Keycloak, **so that** I can access the system without managing separate credentials.

**Acceptance criteria**
- Redirect to Keycloak for OIDC login
- Token exchange and backend validation of JWT signature, issuer, intended audience and expiry as specified in functional requirements §18
- Session management based on OIDC tokens
- Enforce the per-user token issue-time rule in functional requirements §2, including equal timestamps and rejection of missing or older `iat` values

#### US‑1.2 Role-Based Access Control (RBAC) [M]
**As an administrator**, I want the system to map roles from OIDC claims to application roles (Operator, Technician, Supervisor, Administrator), **so that** users' permissions are automatically synchronized with the central IAM.

**Acceptance criteria**
- Role mapping configuration (IAM Group -> App Role)
- Every user, including an Administrator, belongs to exactly one organization. Deny access if that membership cannot be verified; do not infer it from a requested job.
- Membership assignment is outside the MVP. Access follows the membership and roles in each accepted verified token; changed claims take effect when an updated token is used. Older tokens may retain access until expiry plus allowed clock skew, unless rejected by the per-user issue-time rule in functional requirements §2. An assigned job remains in its creation-time organization and is handed over manually using the applicable workflow. With a token reflecting the change, the former operator loses access except for an Administrator's system-wide read-only access.
- Operator: Can execute workflows
- Technician: Inherits Operator capabilities and can review, unlock, or redirect escalated jobs in their own organization with justification
- Supervisor: Inherits Technician capabilities and manages configurations, reference media, users, and permissions in their own organization
- All roles can read all job data, including evidence and history, in their own organization, independently of assignment.
- Administrator: System-wide superuser who can manage users, system settings, and global configurations. Has Supervisor job capabilities in their own organization and read-only job access in other organizations.

---

### EPIC 2 – Device Intake & Eligibility

#### US‑2.1 Device intake [M]
**As an operator**, I want to scan or enter a device ID when it arrives, **so that** the system creates a traceable job record.

**Acceptance criteria**
- Device ID is mandatory
- Job ID is generated automatically
- Job cannot proceed without ID

#### US‑2.2 Capture "as received" condition [S]
**As an operator**, I want to take an initial photo of the device, **so that** its incoming condition is documented.

**Acceptance criteria**
- Photo is mandatory if configured so in workflow configuration, subject to the safety waiver in functional requirements §12.2.
- Photo or waiver is associated with the job and intake event and retained indefinitely.

#### US‑2.3 Enforce eligibility decision tree [C]
**Scope:** Deferred beyond the MVP; the proposed decision tree is not an approved operational policy.

**As the system**, I want to automatically determine whether a device is eligible for non‑technical handling, **so that** unsafe or complex devices never enter guided workflows.

**Acceptance criteria**
- Eligibility questions are system‑driven
- Operator cannot override eligibility
- Ineligible devices are locked and escalated

---

### EPIC 3 – Device Identification

#### US‑3.1 Device type selection [M]
**As an operator**, I want to select the device type (e.g., via UNU-key), **so that** the correct workflow rules are applied.

**Acceptance criteria**
- A device type must be selected before continuing; a family alone is not sufficient.
- Selection is based on a predefined list of device types and does not require images.
- The selected type determines its family; configuration selection follows [functional requirements §17.4](Functional_Requirements.md#174-layered-configuration--inheritance).

#### US‑3.2 Risk profiling [C]
**Scope:** Deferred beyond the MVP.

**As the system**, I want to automatically assign risk and workflow profiles based on device attributes (battery, heating element, mains voltage, moving parts), **so that** safety protocols are tailored to the specific device type.

**Acceptance criteria**
- Risk profiles are derived from device metadata
- Workflow steps adapt to the risk profile

#### US‑3.3 Visual category selection [C]
**As an operator**, I want to select the device category using a visual gallery of images, **so that** I can identify the device faster and more accurately.

**Acceptance criteria**
- Image grid for category selection
- Zoomable reference photos

---

### EPIC 4 – Safety Enforcement

#### US‑4.1 Mandatory safety screening [M]
**As the system**, I want operators to answer observation‑only safety questions, **so that** hazards are detected early.

**Acceptance criteria**
- Each safety question offers Yes and No. Its configuration explicitly identifies which answer indicates a hazard. That answer maps to FAIL; the other maps to PASS. A FAIL immediately escalates and blocks the job according to the workflow model.
- Covers identified risks as configured in the workflow.

#### US‑4.2 Enforce hard safety stops [M]
**As the system**, I want to escalate the job immediately when a safety risk is detected, **so that** unsafe devices 
cannot be processed further.

**Acceptance criteria**
- Job is escalted automatically
- Operator can notify Technician
- Job cannot continue

#### US‑4.3 Physical handling instructions [C]
**As an operator**, I want to see specific handling instructions for hazardous devices, **so that** I can safely move or store them.

**Acceptance criteria**
- Safety protocols displayed when risks are detected
- Visual cues for hazard types

---

### EPIC 5 – Visual Inspection

#### US‑5.1 Guided external inspection [M]
**As an operator**, I want to be guided through a visual inspection checklist, **so that** inspections are consistent.

**Acceptance criteria**
- One inspection item per screen (housing, controls, connectors, etc.)
- Step-by-step guidance without requiring technical diagnosis
- Offer **No defect found** → `PASS` and **Defect found** → `FAIL`; a non-safety failure follows section evaluation.
- If an answer cannot be determined or the step cannot be performed safely, request assistance or review rather than guess; this is a command, not a third answer.

#### US‑5.2 Mandatory defect evidence [S]
**As the system**, I want to require a photo whenever a defect is reported and the configuration dictates evidence,
**so that** visual proof is available for audit and classification.

**Acceptance criteria**
- Camera interface triggered automatically upon defect selection
- Photo or waiver linked to the job and specific defect report or inspection point and retained indefinitely
- Immediate safety escalation takes precedence; an outstanding photo may be waived as described in functional requirements §12.2.

---

### EPIC 6 – Functional Testing

#### US‑6.1 Scripted basic function test [S]
**As an operator**, I want the system to tell me exactly how to test basic functionality, **so that** I do not have to decide what to test.

**Acceptance criteria**
- Step‑by‑step test instructions
- Safety warnings shown

#### US‑6.2 Observation‑only test outcomes [S]
**Scope:** Dedicated functional-test presentation is deferred beyond the MVP.

**As an operator**, I want to select from a binary choice **so that** 
- I never diagnose technically. 


**Acceptance criteria**
- operator can choose between OK → PASS and Not OK → FAIL,
- Routing follows section evaluation.

#### US‑6.3 Qualitative performance validation [S]
**As an operator**, I want to perform qualitative checks (heat, sound, movement) based on guided prompts, **so that** I can identify non-obvious functional issues.

**Acceptance criteria**
- Prompts for "Feel for heat", "Listen for grinding", etc.
- Standardized response options

#### US‑6.4 Repeat functional test [S]
**Scope:** Deferred beyond the MVP as a dedicated feature, including comparison with initial results. Configured MVP rules still follow the workflow model's scoring and safety behavior.

**As an operator**, I want to repeat key functional tests after reassembly, **so that** I can verify that the device still works as expected.

**Acceptance criteria**
- Required final tests are configurable per device type; any required test failure prevents normal completion and routes to `NORMAL` review.
- Initial and final results can be compared; detailed comparison behavior will be specified when the feature is prioritized.
- Neither the tests nor a successful result is required before scrapping; safety escalation is never delayed for testing.

---

### EPIC 7 – Guided Issue Resolution

#### US‑7.1 Guided corrective actions [M]
**As an operator**, I want to be guided through approved corrective actions (cleaning, reseating, consumable
replacement), **so that** I cannot perform unsafe repairs.

**Acceptance criteria**
- Only configuration‑approved actions shown
- Actions are step‑by‑step, one at a time, without requiring technical diagnosis
- Offer **Issue corrected** → `PASS` and **Issue not corrected** → `FAIL`.
- If an answer cannot be determined or the step cannot be performed safely, request assistance or review rather than guess; this is a command, not a third answer.
- Routing follows section evaluation.

#### US‑7.2 Replacement logging [C]
**As an operator**, I want to record all parts or consumables replaced during the process, **so that** maintenance history and stock levels are tracked.

**Acceptance criteria**
- List of approved replaceable parts
- Mandatory logging for replaced items

#### US‑7.3 Visual reference library [S]
**As an operator**, I want to see example images of component conditions (clean/dirty/damaged), **so that** I can compare them with the device in front of me.

**Acceptance criteria**
- "Show Example" button on inspection/action steps
- Side-by-side comparison view

---

### EPIC 8 – Escalation & Exception Handling

#### US‑8.1 Automatic escalation [M]
**As the system**, I want to escalate jobs automatically when defined failure conditions or persistent risks occur, **so that** operators never decide when to stop.

**Acceptance criteria**
- Escalation rules are configuration‑based (e.g., failed tests)
- Job is locked

#### US‑8.2 Technician review [M]
**As a technician**, I want to see and manage escalated devices in my organization, **so that** I can decide on 
specialist repair or disposal.

**Acceptance criteria**
- Escalated jobs listed separately for the technician's (or supervisor's) organization
- Technicians and supervisors can review, unlock, or redirect escalated jobs in their own organization; unlocking or redirecting requires justification and an audit record

#### US‑8.3 Justification logging [S]
**As a technician**, I want to record a mandatory reason when overriding or unlocking an escalated job in my 
organization, **so that** there is accountability for exceptions and for auditability and data analysis.

**Acceptance criteria**
- Text input required for overrides
- Reason stored in the audit trail

---

### EPIC 9 – Reassembly & Quality Assurance

#### US‑9.1 Configurable finishing checklist [S]
**Scope:** Deferred beyond the MVP as a dedicated feature. Configured MVP rules still follow the workflow model's scoring and safety behavior.

**As an operator**, I want a final checklist before completion, **so that** devices leave in a consistent state.

**Acceptance criteria**
- The checklist and applicable items are configurable per device type, such as parts reinstallation and cleaning.
- When included, all applicable items must be confirmed before normal completion; unsuccessful confirmations route to review.
- The checklist is not required before scrapping and never delays safety escalation.

#### US‑9.2 Final evidence capture [S]
**As an operator**, I want to capture the device's condition at its final disposition, **so that** it is documented whether the job is completed or scrapped.

**Acceptance criteria**
- Photo mandatory before completion or scrapping if configured, subject to the safety waiver in functional requirements §12.2; escalation is never delayed for a photo.
- Photo or waiver associated with the job and the specific completion or scrap disposition and retained indefinitely, even without classification; classification is a planned job variable.
- The assigned operator and the job organization's technicians and supervisors may attach or correct evidence in non-terminal statuses, subject to workflow and safety rules; administrators have those permissions in their own organization.
- Corrections may change which photo satisfies a requirement, recording actor and reason without overwriting or deleting evidence or audit history. Only authorized technicians and supervisors may waive required photos. Closed jobs remain locked until an authorized `UNDO` reopens an eligible job.

---

### EPIC 10 – Quality Classification & Job Closure

#### US‑10.1 Automatic outcome classification [S]
**As the system**, I want to assign the final device classification (Reconditioned / Limited / Reject) automatically, **so that** grading is consistent.

**Acceptance criteria**
- Operator cannot edit grades
- Rules are configuration‑driven
- Classification is stored as a job variable; final evidence belongs to the corresponding disposition.

#### US‑10.2 Job Closure [M]
**As the system**, I want to finalize and lock the job record, **so that** it becomes an immutable audit 
trail.

**Acceptance criteria**
- The job automatically becomes `COMPLETED` and is locked when the final section passes, no rules remain and required final and outstanding defect evidence has been attached or waived.
- No further edits possible by operator until an authorized UNDO; audit history is immutable.

#### US‑10.3 Job Reopening [M]
**As an technician**, I want to reopen a COMPLETED or SCRAPPED job, **so that** i or the operator can correct 
the final decision.

**Acceptance criteria**
- Finalized job can be unlocked (if finals state is COMPLETED or SCRAPPED)
- Operator can work on the job
- Previous final state remains as is, new final state is added to the job history.

---

### EPIC 11 – Traceability, Compliance, Administration & Monitoring

#### US‑11.1 Audit Logging [M]
**As a supervisor**, I want all actions, observations, and evidence logged and linked to the device, operator, and 
workflow version, **so that** I have a complete and immutable audit trail.

**Acceptance criteria**
- Logs include timestamps and user IDs
- Linked to specific configuration/workflow version
- Immutable persistence

#### US‑11.2 Workflow Configuration [S]
**As an administrator**, I want an interface to manage device categories, rules, and instructions system-wide, **so that** I can update the business logic without changing code.

**Acceptance criteria**
- CRUD operations for workflow configurations
- Version control for changes
- Each organization has at most one configuration set per family; family applicability modes and type inclusion/exclusion lists are not used. Publication review follows [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance).

#### US‑11.3 Layered Configuration Management [S]
**As a supervisor**, I want to manage my organization's family and type configurations, **so that** its workflows can share family rules while addressing type-specific needs.

**Acceptance criteria**
- A type configuration may use its organization's family configuration or work alone; section inheritance and override modes apply when both are used.
- Global configurations are a library of examples, not automatic bases or fallbacks. Whether copying from that library is supported remains open.

#### US‑11.4 Effective Configuration Resolution [M]
**As the system**, I want to automatically merge configuration layers at runtime for a specific job, **so that** the operator sees the correct combined instructions.

**Acceptance criteria**
- Deterministic merging of configuration values
- Visible trace of which configuration layer was used
- New jobs use the current configuration; each job retains its immutable effective snapshot when configurations change.
- Publication is manual, immediate and atomic; organization-scoped authorization applies. Scheduled activation is deferred beyond the MVP.
- A published type configuration uses the latest published family configuration from the same organization if it requests one; otherwise it works alone. New type configurations default to using the family. Reject a start if the requested family is unpublished.
- Without a published type configuration, use the organization's published family configuration only if its family-only-start flag permits it; the flag defaults to enabled and does not control type inheritance. Reject a start with no usable configuration or an invalid effective workflow.
- A later family publication affects subsequent jobs using that family, not existing snapshots. Preview uses each organization-local set's latest draft, falling back to its published version; see [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance).
- Previews are labeled simulations of the full workflow, not operational jobs; they do not affect real devices, operational lists, statistics, device history or real escalations. Pin a consistent validated snapshot and source versions, including during concurrent publication.

#### US‑11.5 Configuration approval workflow [W]
**Scope:** In-application approval is outside the MVP unless reprioritized. Any required organizational and safety review is performed outside the application before publication.

**As an administrator**, I want a multi-stage approval process (Draft/Pending/Published) for workflow changes, **so that** new rules are reviewed before being deployed to production.

**Acceptance criteria**
- Workflow status tracking
- Role-based publishing permissions

#### US‑11.6 Supervision dashboards [C]
**As a supervisor**, I want to see dashboards for escalations, failure rates, and performance in my organization, **so that** I can identify bottlenecks and quality issues across the organization.

**Acceptance criteria**
- Real-time charts and metrics
- Filtering by operator, category, and date range

#### US‑11.7 Multi-language support [C]
**As a user**, I want to use the application in my preferred language, **so that** I can work more comfortably and accurately.

**Acceptance criteria**
- Support for localized UI strings
- Infrastructure for multi-language configuration content

---

## Global User Story Rule

> **Any user story that requires an operator to reason technically is invalid and must be redesigned.**

_End of User Stories_
