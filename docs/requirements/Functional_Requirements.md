# Functional Requirements for a Guided Reconditioning Application

> **Review status: Authoritative.** See the [requirements index](index.md).
> The [workflow model](../design/workflow-model.md) is authoritative for workflow behavior.

This document specifies **functional requirements** for a guided application that supports 
**non-technical operators** in reconditioning household electrical and electronic devices. 
The requirements are **device-agnostic by default** and rely on configuration rather than 
custom development for individual device types.

Where customization is required, this is explicitly marked as:

> 🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**

---

## 1. Purpose & Scope

### 1.1 Purpose
The application shall enable non-technical operators to safely, consistently, and traceably:
- Inspect
- Test
- Recondition
- Classify or escalate

household electrical and electronic devices by following **system-controlled, guided workflows**.

### 1.2 Scope
In scope:
- Household electrical devices (e.g. kettles, vacuum cleaners, fans)
- Household electronic devices (e.g. radios, monitors, small appliances with electronics)

Out of scope by default (handled via escalation):
- Industrial equipment
- Medical devices
- Devices requiring certified or licensed repair

---

## 2. User Roles & Authentication

The application delegates authentication to the trusted Keycloak Identity and Access Management (IAM) provider using **OpenID
Connect (OIDC)**. The realm administrator is responsible for its correct configuration, including access-token lifetime and issuing updated claims. All roles are also bound to the organization of the person that has the role.
This association does not limit the Administrator's system-wide authority.

Every user, including an Administrator, belongs to exactly one organization. Access shall be denied when that membership cannot be verified; it shall not be inferred from a requested job. Membership assignment is outside the MVP. Users may change organization; access shall reflect the membership and roles in the verified token used for the request.

Membership and role changes take effect for a request when it uses an accepted token containing the updated claims. The application imposes no access-token lifetime or change-propagation deadline; immediate revocation is not required for the MVP. An old token may retain former access until expiry plus allowed clock skew, unless rejected under the issue-time rule below. Token lifetime bounds acceptance of an individual token, not propagation if the provider continues issuing stale claims.

For each user, across all sessions and devices, the application shall retain the latest accepted verified access token issue time (`iat`) on the user record. Reject a token with a missing `iat` or an `iat` older than the stored value; accept equal issue times, including reuse of the same token, subject to normal validation and authorization. Atomically compare and advance the stamp for newer tokens and reconcile identity data so concurrent requests cannot restore data from a token with an older `iat` after a newer one has been accepted. Authorize each request using its own accepted token claims. Tokens with equal issue times may have different claims and cannot be ordered by this rule; requests already in progress may finish using older claims. A rejected older token may require the client to refresh and retry.

A job remains owned by its creation-time organization if its assigned operator changes organization. With a token reflecting the change, the former operator may no longer act on the job or view it, except that an Administrator retains system-wide read-only access. Reassignment is not automatic: the original organization arranges handover outside the application, and an authorized technician and operator use the existing state-dependent workflow to hand over the job. For an `IN_PROGRESS` job, the technician places it `ON_HOLD` and an operator in the job's organization resumes it and takes assignment.

### 2.1 Operator (Non-Technical)
- Executes guided workflows
- Makes observation-based selections only
- Cannot override safety, quality, or routing rules

### 2.2 Technician
- Inherits capabilities of Operator
- Reviews and handles escalated jobs (within their own organization)
- Can resolve escalated jobs with written justification using the authoritative decisions: `RESUME` (to `ON_HOLD`), `SCRAP_DEVICE`, `REPAIR`, or `TERMINATE`

### 2.3 Supervisor
- Inherits capabilities of Technician within their own organization
- Monitors process quality
- Manages organization configurations and organization rules, including reference media concerning his organization configurations
- Manages users and permissions within his own organization

### 2.4 Administrator
- Inherits capabilities of Supervisor within their own organization
- Is the system-wide superuser and manages global configuration, optional organization configurations as well
- Configures device families and types
- Maintains global rules, instructions, and reference media
- Manages users and permissions
- Monitors process quality system-wide
- Has read-only access to the workflow data of other organizations.

These are intended role boundaries; implementation of organization and job authorization must be verified separately. Detailed job ownership and approval authority remain to be defined.

---

## 3. Core Design Principles

The application shall:

1. Replace technical reasoning with system guidance
2. Restrict user input to predefined choices
3. Enforce mandatory steps and quality gates
4. Automatically record all actions
5. Treat escalation as a valid and expected outcome

> **Design rule:** If an operator must reason technically, the workflow is incorrectly designed.

---

## 4. Job Lifecycle Management

### 4.1 Job Initialization
The intake wizard shall collect both the device ID and the device type upfront. Creating and starting a job is a single atomic operation:
- The system validates that the device ID is provided and the predefined device type is selected (see §5.1).
- The system resolves and pins the effective workflow configuration snapshot (see §17.4). If no usable configuration exists, the configuration has no rules, or the effective workflow is invalid, the start is rejected and no job is created.
- Upon successful creation, the system assigns a unique job identifier, and the job immediately enters `IN_PROGRESS` with its cursor at the first executable rule (the first rule in configuration order, skipping empty sections).
- The effective configuration may specify whether an initial “as received” intake photo is required (default: `false`). When required, rule answers are blocked until the photo is attached or waived under §12.2; `HOLD`, `TECH_REVIEW` and authorized `TERMINATE` remain available under their normal rules. A scrap decision with the photo outstanding waits in `PENDING_EVIDENCE`.

Constraints:
- Operator cannot modify job identifiers.
- A job cannot exist in an unstarted, draft, or unpinned state.

---

## 5. Device Identification & Classification

### 5.1 Device Category Selection
The operator shall select a predefined device type before continuing; a family alone is not sufficient. Selection may
be image-based, but shall not require images. The operator shall also be able to select the type without images.
Under [§17.4](#174-layered-configuration--inheritance), that type identifies its
organization's family configuration; a family-only configuration start still requires a selected device type.

Device categories shall be taken from the UNU-keys list. See Appendix for details. An initial list of device types and 
their relation with device families will be made available to the system administrator.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Examples:
- Dishwashers
- Vacuum cleaners
- Portable Audio & Video
- Flat Panel Display

### 5.2 Device and Risk Assignment

**Deferred beyond the MVP:** Automatic eligibility checks, adaptive risk profiling and the risk catalog and association 
capabilities below may be reconsidered later. The proposed eligibility tree is not an approved operational policy. 
The Supervisor must review any future exclusions, hazard data and handling guidance before use.

For the MVP, the Supervisor determines devices and manually configured workflows are safe to 
admit. Deferring automated eligibility does not establish that every device is safe to process. A Safety Gate is optional in the configuration; when safety rules are included, failed rules shall be enforced immediately as specified in §6.2.

If the risk catalog is pursued, the system shall maintain an extensible catalog of risk characteristics describing potential device risks. Each characteristic shall have a unique code and a description, and may include a potential hazard and an example. An initial list of risk characteristics shall be provided to the system administrator.

The Administrator (system manager) shall manage the catalog and its associations with device families and types. A device family may be associated with multiple risk characteristics, and each characteristic may be associated with multiple families. A device type inherits its family's characteristics; the Administrator may include additional characteristics or exclude inherited characteristics for that type. The system shall resolve the applicable characteristics from the family associations and type-specific inclusions and exclusions.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Examples of risk-related questions are:
- Battery present (Yes/No)
- Heating element present (Yes/No)
- Exposure to mains voltage (Yes/No)
- Presence of moving parts (Yes/No)

---

## 6. Safety Gate Module
When included in the effective configuration, the placement of a Safety Gate in the configuration is the responsibility 
of the supervisor. If the Safety Gate is not passed, the job is escalated and blocked pending review or the device is 
designated for scrapping.

### 6.1 Universal Safety Screening
The application shall present observation-only safety questions, such as:
- Visible cable or plug damage?
- Signs of burning, melting, or overheating?
- Swollen, leaking, or damaged batteries?
- Evidence of liquid ingress?
The supervisor should verify that configured questions address the relevant risks for admitted devices. Linking 
  questions to catalog-assigned risks is deferred with the risk catalog in §5.2.
  

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Additional safety checks (e.g. pressure, heat, sharp parts).

### 6.2 Safety Enforcement
When a safety rule fails, the system shall immediately apply its configured response:
- If `scrapOnFailure` is `false`, escalate the job for Technician or Supervisor review in the job's organization and block normal progress pending review.
- If `scrapOnFailure` is `true`, decide to scrap without escalation. Apply the evidence gate in §12.2 before the job becomes `SCRAPPED`; physical disposal follows the normal procedure outside the application.

A safety rule may specify physical handling instructions. When it fails, immediately display any instructions configured for that rule, whether the job is escalated or designated for scrapping, including while evidence is pending. Keep instructions accessible for each active failed safety outcome, including in `IN_REPAIR`, `PENDING_EVIDENCE`, `SCRAPPED` and `TERMINATED`, and when the job is viewed again. When an outcome is cleared by `REPAIR_DONE`, `RESUME`, `UNDO` or `GO_BACK` under the [workflow model](../design/workflow-model.md#operator-input-at-each-step), its instructions remain visible only in history; instructions for other active failures remain visible. Operators cannot override the safety restriction.

---

## 7. External Visual Inspection

### 7.1 Inspection Checklist
The application shall guide inspection of:
- Housing integrity
- Controls (buttons, dials, switches)
- Connectors and ports
- Removable or moving parts

Show one inspection item at a time with clear, observation-only instructions. Offer **No defect found** mapped to `PASS` and **Defect found** mapped to `FAIL`. A non-safety failure follows section evaluation; rule evidence follows §7.2.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Inspection points per device category.

### 7.2 Evidence Capture
- Every safety, inspection and action rule may independently specify `requirePhotoOnPass` and `requirePhotoOnFail`. Their respective defaults are `false` and `true` for safety and inspection rules, and `true` and `false` for action rules.
- An outcome may be recorded and the workflow may proceed without its required photo. Record the missing photo as outstanding, subject to the evidence and waiver rules in §12.2.
- Associate each requirement and its photo or waiver with the job and the specific rule outcome.

---

## 8. Basic Functional Test

### 8.1 Scripted Test Instructions
The application shall:
- Display standardized, safe test instructions
- Warn before energizing devices

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Definition of "basic function" per device category, explaining clearly what can be expected from a 'normally working' device.

### 8.2 Observable Outcomes
Dedicated functional-test presentation is deferred beyond the MVP with US-6.2.
Operators may select only:
- Functions normally
- Does not function normally

System routing is automatic.

---

## 9. Performance / Function Validation

### 9.1 Qualitative Testing
The application shall rely on qualitative outcomes rather than measurements.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Examples:
- Produces heat
- Produces sound
- Produces movement
- Responds to user input

---

## 10. Common Issue Resolution

### 10.1 Guided Corrective Actions
The system shall guide only pre-approved actions such as:
- Cleaning
- Reseating components
- Replacing consumables
- Clearing obstructions

Show one action at a time with clear instructions that do not require technical diagnosis. Offer **Issue corrected** mapped to `PASS` and **Issue not corrected** mapped to `FAIL`; routing follows section evaluation.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Allowed actions per device family.

### 10.2 Component Condition Recognition
The application shall present visual reference examples (e.g. clean / dirty / damaged).

All replacements must be system-recorded.

---

## 11. Escalation & Non-Repairable Handling

### 11.1 Escalation Triggers
The system shall immediately enforce a failed safety rule. Each safety rule has a `scrapOnFailure` flag, defaulting to `false`: `false` escalates the job for review; `true` decides to scrap without escalation, subject to the evidence gate in §12.2.

The system shall evaluate section results using configurable rule weights and thresholds to determine whether the job proceeds, is escalated for review, or is scrapped. Safety failures shall take precedence over section scoring.

Each section shall configure `scrapOnAllScoredRulesFail`, defaulting to `true`. If at least one scored rule exists and 
all scored rules fail, `true` selects scrapping and `false` selects escalation before applying score cutoffs. Scrapping remains subject to the evidence requirements in §12.2. See the [workflow model](../design/workflow-model.md#section-evaluation) for scoring and precedence.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Escalation rules per category.

### 11.2 Escalation Handling
- The job is blocked pending review
- Safety escalation and handling instructions shall never be delayed for a photo. If a required rule photo is not captured, record it as outstanding. Escalation is not a final disposition, so a final photo is not yet due.
- Review by a Technician or Supervisor in the job's organization is initiated. The reviewer resolves the escalation using the authoritative decision set: `RESUME` (transitions to `ON_HOLD`), `SCRAP_DEVICE`, `REPAIR`, or `TERMINATE`. Arbitrary redirection or skipping sections is not permitted.
- When resolving an escalation via `RESUME` (transitioning to `ON_HOLD`):
  - For a single rule failure or operator review request, clear the current rule's active outcome (if present) and leave the cursor on that rule.
  - For a section-score escalation, reset the section cursor to the first scored rule of that section, clear active outcomes from that rule onward in the section, and discard the section score. Rules preceding the first scored rule retain their active outcomes.
  - On operator resume, work continues from the cursor under the phase-specific rules in the workflow model.
- A review decision requires justification and an audit record; safety restrictions still apply

---

## 12. Reassembly & Finishing

### 12.1 Finishing Checklist
The dedicated finishing checklist is deferred beyond the MVP. When implemented, it shall be configurable per device type. If included, all applicable items shall be confirmed before normal completion, and unsuccessful confirmations shall route to review. Examples include reinstalling parts, replacing required consumables, cleaning the device and preparing accessories.

Finishing is not required before scrapping and shall never delay safety escalation. Safety stakeholders shall agree the checks appropriate for each device type before a workflow is used. The intake, final and active rule-outcome evidence requirements still apply to completion and scrapping (§12.2).

In the MVP, configured rules follow the workflow model's ordinary section evaluation; a section named finishing does not introduce a separate mandatory-check mechanism.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**

### 12.2 Final Evidence
The effective configuration shall specify whether a final photo is required. The default shall be `false`. The photo documents the device's condition at its final disposition, whether completion or scrapping; physical disposal is outside the application.

When required, the job shall wait before becoming `COMPLETED` or `SCRAPPED` until the final photo is attached or waived. This applies to automatic outcomes and reviewer-directed scrapping. Once all required evidence is satisfied, the pending disposition takes effect automatically; if none is outstanding, it takes effect immediately. An escalation is not a final disposition; if review resumes the job, the final photo is due only at its eventual disposition.

An authorized Technician or Supervisor in the job's organization may waive an outstanding required photo when taking it is unsafe or impossible, recording a reason. No one shall be required to approach or handle an unsafe device for evidence. Any required rule photo not captured when the outcome is recorded shall be recorded as outstanding. Outstanding required intake and active rule-outcome photos must also be attached or waived before `COMPLETED` or `SCRAPPED`; a scrap decision waits in `PENDING_EVIDENCE` while evidence is outstanding. Safety stakeholders shall review these evidence and waiver rules.

Required rule photos apply only to active outcomes. When `GO_BACK`, `UNDO`, `RESUME` or `REPAIR_DONE` clears an outcome, its outstanding photo no longer blocks completion or scrapping. Existing photos, waivers and history remain preserved. A new outcome requires its own photo or authorized waiver when configured, including after repair; evidence for an earlier outcome does not satisfy it.

Intake photos and waivers shall be associated with the job and its intake event. Rule photos and waivers shall be associated with the job and the specific rule outcome. Final photos and waivers shall be associated with the job and the specific completion or scrap disposition they document. They remain available even if no classification exists.

Photos, waivers and their history shall be retained indefinitely in both the MVP and production. After `UNDO`, evidence for the earlier disposition remains historical; a new disposition requires its own final photo or waiver if configured.

Users may read job data, including evidence and history, for all jobs in their organization; Administrators may also read jobs in other organizations. The assigned Operator and the job organization's Technicians and Supervisors may attach evidence or add corrections in any non-terminal status, including escalation and pending evidence, subject to workflow and safety rules. Administrators have Supervisor job permissions in their own organization. Closed jobs remain locked until an authorized `UNDO` reopens an eligible job.

A correction may designate another photo as satisfying a requirement, recording the actor and reason while retaining the original and its history. Evidence and audit history shall not be overwritten or deleted. A correction cannot waive a photo requirement; only authorized Technicians and Supervisors may waive it as specified above. Corrections shall not delay escalation or require unsafe handling. Satisfying all outstanding evidence automatically applies a pending disposition.

---

## 13. Final Quality Gate & Classification

### 13.1 Repeat Functional Test
The dedicated repeat-test feature, including comparison with initial results, is deferred beyond the MVP. When implemented, required final tests shall be configurable per device type; Detailed comparison behavior shall be specified when the feature is prioritized.

Neither these tests nor a successful result is required before scrapping, and testing shall never delay safety escalation. Safety stakeholders shall agree the checks appropriate for each device type before a workflow is used. The evidence requirements in §12.2 still apply to completion and scrapping. MVP rules remain subject to ordinary workflow-model scoring rather than a separate mandatory-test gate.

### 13.2 Automated Outcome Classification
This is a planned feature.

The system shall:
- Assign outcome automatically (e.g. Reconditioned / Limited / Reject)
- Technician can ovveride grading
- Store the classification as a job variable. Final evidence belongs to the job's completion or scrap disposition, not to a separate classification record; it remains associated with that disposition when no classification is available.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Classification logic and labels.

---

## 14. Data Logging & Traceability

The system shall record:
- All user actions
- Observations and selections
- All photos and evidence
- Part replacements
- Escalations and overrides
The records shall have the form of a history log, so that the subsequent steps in a workflow job are easily reviewed. 
  The history log is append-only.

  
Data shall be immutable after job closure and linked to:
- Device ID
- Operator ID
- Workflow configuration version

Exception on immutability after job closure:
An authorized Technician may use `UNDO` on a `COMPLETED` or `SCRAPPED` job to correct a human decision error. The job
returns to `ON_HOLD` with its current cursor retained. Clear the current rule's active outcome if present and discard
the current section's score; retain earlier outcomes and scores, immutable history and uploaded evidence. On resume,
the operator answers the current rule again, subject to the phase-specific reset rules in the
[workflow model](../design/workflow-model.md#undoing-a-closed-job).

---

## 15. Supervisor & Management Functions

Supervisor functions are limited to the Supervisor's own organization. Supervisors can also perform the Technician escalation-review capabilities described in section 11.

### 15.1 Dashboards
The system shall support monitoring of:
- Escalations
- Step failure rates
- Device category performance

This is a planned feature.

### 15.2 Continuous Improvement Support
The system shall provide data to improve workflows rather than rely on retraining staff.
This is a planned feature.
---

## 16. Client Form Factors & Interaction Requirements

The application serves distinct operational roles with specialized physical workstation and device form-factor requirements:

### 16.1 Operator and Technician Workbenches (Shop-Floor Tablet, Portrait Orientation)
The primary execution views for device intake, guided rule execution, safety gates, escalation review, and repair resolution (`/workflow-jobs` and `/workflow-jobs/:jobId`) are designed specifically for touch-first operation on industrial shop-floor tablets mounted at operator workbenches or handheld:
1. **Physical Orientation:** Tablet in portrait orientation (~768px to 820px CSS width). The layout must use a focused single-column vertical flow that eliminates horizontal squishing and keeps primary decision buttons within comfortable thumb reach zones.
2. **Touch-First & No-Hover Design:** On touch interfaces, `:hover` states do not exist as a discovery mechanism and can become "stuck" after tapping. All interactivity, button affordances, and necessary context must be permanently clear and visible at rest. Essential guidance, rule instructions, and action consequences must be rendered inline as visible text rather than hidden behind hover tooltips or hover disclosures.
3. **Ergonomic Touch Targets:** Primary decision cards, Pass/Fail buttons, and submission controls must have a minimum hit-box height of 48px to 64px (compliant with Fitts's law for gloved or one-handed shop-floor use). Adjacent buttons must maintain at least 8px–12px of physical separation to prevent mis-taps.
4. **Rapid Single-Tap Progression:** For high-frequency inspection and safety rules (the happy path), tapping the safe/pass card advances immediately to the next rule in a single tap without requiring a secondary submit tap. Exception/defect outcomes expand an inline evidence panel (photo capture and justification) before explicit submission.
5. **Tactile Active Feedback:** Touch controls must provide instantaneous visual depression feedback (`:active` transformation, color shifts) and loading indicators (`loading={busy}`) to prevent accidental double-tap submissions during asynchronous requests.
6. **Native Media Capture:** Photo evidence staging must invoke the tablet's rear-facing camera directly via `capture="environment"` instead of triggering desktop file picker dialogs.
7. **Shop-Floor Visual Contrast:** Use high-contrast design tokens (`brand`, `danger`, `warning`, `slate`) with solid borders and distinct elevations so text and status indicators are easily readable under harsh fluorescent bench lighting and screen glare.

### 16.2 Landing Page & Station Queues (Hybrid Tablet & Desktop)
The landing page (`/`) serves both shop-floor tablet operators looking to quickly intake or resume jobs and office/bench users monitoring queues:
1. **Responsive Dual-Mode Layout:** Scales seamlessly from portrait tablet screens to wide desktop monitors.
2. **Touch-Friendly Quick Action Hub:** Prominent Quick Action cards with oversized touch targets (minimum 48px height) for scanning/intaking devices, resuming in-progress station jobs, and opening diagnostic queues.
3. **Queue Tables:** Station job and escalation tables provide touch-accessible action buttons (minimum 38px–44px height) with clear visual badges and inline status indicators, ensuring operators on tablets can tap "Resume" or "Review & Resolve" without mis-tapping adjacent rows.

### 16.3 Supervisor & Administration Functions (Desktop)
Supervisor and administrator governance functions are operated from office desktop or workstation computers:
1. **Hardware Environment:** Desktop PC or laptop with physical keyboard, precision mouse/trackpad, and standard desktop resolution (>= 1280px width).
2. **Functional Scope:**
   - Visual configuration editing (device families, device types, section sorting, rule key mapping, and inheritance overrides).
   - Live configuration preview simulations and availability verification.
   - User and organization permission management.
   - Reference media asset authoring and upload.
3. **Desktop Ergonomics:** Multi-column layouts, dense data tables, keyboard shortcuts, modal configuration dialogs, and comprehensive preview panes tailored for high-information-density desktop displays.

### 16.4 General Non-Functional Requirements
- Visual-first interaction design with minimal free-form text input required on the shop floor.
- Multi-language support (English and Dutch default translations).
- Role-based access control (RBAC) enforced server-side.
- Complete audit-ready logging of transitions, commands, and review decisions.

---

## 17. Configuration Governance & Approval Workflow

The system shall ensure that all changes to device configurations and workflows follow a controlled process.

### 17.1 Versioning & Immutability
- Supervisors may edit an existing draft without creating a new version for each edit. Published versions are immutable; changes to a published configuration require a draft.
- Draft edits shall not change published configurations or existing snapshots.

### 17.2 Approval Lifecycle
Configuration approval is an optional future feature. When used, it shall support a multi-stage lifecycle:
1. **Draft**: Working version under modification.
2. **Pending Approval**: Version locked for review.
3. **Approved**: Version verified but not yet active.
4. **Published**: The active version used on the shop floor.

Administrators manually publish global configurations; supervisors manually publish configurations for their own
organization without in-application approval. Publication takes effect immediately and atomically. Scheduled
activation and an in-application approval workflow are outside the MVP. Any required organizational and safety
review takes place outside the application before publication.

### 17.3 Review
- The system may support configurable approval rules (e.g., four-eyes principle). This is a planned feature.

### 17.4 Layered Configuration & Inheritance
> This accepted model replaces global/organization selection; it is not yet implemented.

1. **Example library**: Global configurations are examples, not automatic bases or fallbacks for an organization. Changes to them do not affect organization configurations. Whether copying examples is supported remains open.
2. **Organization configurations**: Supervisors manage configurations for their own organization; administrators may manage them for any organization. A set targets a device type or family. Each organization has at most one set for a given family. Family applicability modes and inclusion/exclusion lists are removed.
3. **Inheritance Logic**: A new type configuration defaults to using its organization's family configuration; the supervisor may choose to make it work alone. Only when both layers are used, match sections by `sectionKey`; a family section omitted from the type configuration is inherited unchanged.
    - **`MERGE`** requires a matching family section. A type rule replaces a family rule with the same `ruleKey` completely; unmatched family rules are retained and unmatched type rules are added. A specified type section setting overrides the family value; an omitted setting inherits it. Explicit clearing is not supported.
    - **`REPLACE`** uses the type section and its rules instead of the matching family section. A replacement with no rules removes the matching family section entirely, including its settings and scoring behavior. `REPLACE` may also provide a section without a matching family section.
   `INHERIT`, `APPEND` and `LOCKED` are not used. Within each section of a configuration layer, `ruleKey` values must be unique; duplicate keys make the configuration invalid. The same key may occur in different sections or in matching family and type sections. Effective sections must also have unique rule keys. Order effective sections by section `sortOrder` and rules within each section by rule `sortOrder`. Duplicate section orders within the effective workflow or duplicate rule orders within an effective section make the workflow invalid, including when a single layer is used. Under `MERGE`, section `sortOrder` is inherited or overridden like any other section setting.
4. **Effective Configuration Resolution**: A job requires a predefined type. If a published type configuration exists, use it alone or with the requested latest published family configuration of the same organization. If it requests a family configuration and none is published, reject the start. If no published type configuration exists, use the organization's published family configuration only if its family-only-start flag permits it; the flag defaults to enabled and does not control type inheritance. Reject a start with no usable configuration or an invalid effective workflow.

For example, `F1 + T1` is used when `T1` requests `F1`; after publication of `F2`, new jobs use `F2 + T1`, while existing snapshots remain unchanged. A type configuration not requesting a family is validated alone; a global example is never a fallback.

Supervisors may preview for their own organization, and administrators acting as supervisors may preview in their own organization. For each organization-local family and type set, preview uses its latest draft if present, otherwise its published version. Apply the selected versions' flags and validate the resulting effective workflow. Preview must remain isolated and not automatically select global examples. Enforce permissions server-side. Publication remains manual as in §17.2.

Before publication, review changes to the selected family and type configurations and the prospective availability and validity of affected device types. Require explicit confirmation for affected types whose prospective workflows are unavailable or invalid, including those already unavailable. Recheck the reviewed impact at publication and reject a stale review. Global examples do not affect organization selections.

After device type selection, indicate whether a valid, executable configuration is available for the organization.
Keep device types visible, disable starting while the check is pending or unavailable, and distinguish an unavailable
configuration from a network or server error. This early indication is not a reservation: at job start, atomically recheck availability, select
and validate the effective configuration, and pin the snapshot. Reject the start if the recheck fails. Preview
selection and snapshot pinning must likewise be consistent with concurrent publication.

Select and pin one consistent, validated effective snapshot and its source versions, including when publication and
start occur concurrently. Retain layer provenance; later edits or publications do not change an existing job or preview.
A draft-flagged run is a clearly labeled preview, not a real job. It simulates the full workflow, including completion,
scrapping and escalation screens, without affecting real devices, creating operational jobs, device history or real
escalations, or appearing in operational job lists and statistics.

Unless otherwise stated, each configuration-wide setting shall have a specified default value. When a type uses its
family configuration, an explicit type value overrides the family value; otherwise use the family value if set, then
the setting's default. Without a selected family, use the type value if set, then the default.

The configuration model includes provision for a site-specific layer, but site-specific configuration and its
resolution are future features and are not currently supported.

### 17.5 Workflow Sections & Evidence
Every workflow section is optional and may be omitted from a configuration. The system shall execute only the sections
present in the effective configuration.  

In the MVP, an operator cannot skip an included section. Empty sections are passed over automatically; an unsafe or
uncertain step calls for assistance or review instead. Safety stakeholders should validate configured workflows.

Intake, rule-outcome and final photo requirements are configured independently as described in sections 4.1, 7.2 and 12.2;
intake and final photos default to `false`, while rule-photo defaults depend on the rule type and outcome. There is no separate section-level photo requirement. Operators may still upload photos when
they are not required.

---

## 18. Security

### 18.1 Authentication & SSO
The application shall:
- Use OpenID Connect (OIDC) for user authentication.
- Integrate with Keycloak as the trusted IAM provider.
- Support Single Sign-On (SSO) across the reconditioning environment.

### 18.2 Authorization
- The backend shall validate bearer-token signature, issuer, intended audience and expiry, subject to allowed clock skew, and map roles from verified claims. Local validation is sufficient; a Keycloak lookup on every request is not required.
- The application shall enforce role-based and organization-based access to operations and resources, including the Administrator's system-wide authority and read-only access to other organizations' workflow data.
- The OpenAPI specification shall declare bearer-token authentication as the default security requirement for all API operations and explicitly identify exceptions. It shall document applicable authorization requirements for each operation.
- The application shall enforce those documented requirements independently of the OpenAPI specification.

---

## Architectural Insight

> **This is one application with many configurations, not many applications.**

Complexity belongs in configuration, rules, and content — never in the operator’s head.

---

## Appendix: UNU Keys

| UNU KEY | DESCRIPTION | EXAMPLES                                          |
| --- | --- |---------------------------------------------------|
| 0001 | Central Heating (household installed) |                                                   |
| 0002 | Photovoltaic Panels (incl. inverters) |                                                   |
| 0101 | Professional Heating & Ventilation (excl. cooling equipment) |                                                   |
| 0102 | Dishwashers |                                                   |
| 0103 | Kitchen equipment | Large furnaces, ovens, cooking equipment          |
| 0104 | Washing Machines (incl. combined dryers) |                                                   |
| 0105 | Dryers (wash dryers, centrifuges) |                                                   |
| 0106 | Household Heating & Ventilation | Hoods, ventilators, space heaters                 |
| 0108 | Fridges (incl. combi-fridges) |                                                   |
| 0109 | Freezers |                                                   |
| 0111 | Air Conditioners (household installed and portable) |                                                   |
| 0113 | Professional cooling equipment | Large air conditioners, cooling displays          |
| 0114 | Microwaves (incl. combined, excl. grills) |                                                   |
| 0201 | Other small household equipment | Small ventilators, irons, clocks, adapters        |
| 0202 | Equipment for food preparation | Toasters, grills, food processing, frying pans    |
| 0203 | Small household equipment for hot water preparation | Coffee, tea, water cookers                        |
| 0204 | Vacuum Cleaners (excl. professional) |                                                   |
| 0205 | Personal Care equipment | Toothbrushes, hairdryers, razors                  |
| 0302 | Desktop PCs (excl. monitors, accessories) |                                                   |
| 0303 | Laptops (incl. tablets) |                                                   |
| 0304 | Printers | Scanners, multi -functionals, faxes               |
| 0305 | Telecommunication equipment | Cordless phones, answering machines               |
| 0306 | Mobile Phones (incl. smartphones, pagers) |                                                   |
| 0307 | Professional IT equipment | Servers, routers, data storage, copiers           |
| 0308 | Cathode Ray Tube Monitors |                                                   |
| 0309 | Flat Display Panel Monitors (LCD, LED) |                                                   |
| 0401 | Small Consumer Electronics | Headphones, remote controls                       |
| 0402 | Portable Audio & Video | MP3, e-readers, car navigation                    |
| 0403 | Music Instruments, Radio, Hi-Fi (incl. audio sets) |                                                   |
| 0404 | Video and projectors | Video recorders, DVD, Blue Ray, set-top boxes     |
| 0405 | Speakers |                                                   |
| 0406 | Cameras | Camcorders, photo & digital still cameras         |
| 0407 | Cathode Ray Tube TVs |                                                   |
| 0408 | Flat Display Panel TVs (LCD, LED, Plasma) |                                                   |
| 0501 | Small lighting equipment (excl. LED & incandescent) |                                                   |
| 0502 | Compact Fluorescent Lamps (incl. retrofit & non-retrofit) |                                                   |
| 0503 | Straight Tube Fluorescent Lamps |                                                   |
| 0504 | Special Lamps | Professional mercury, high & low pressure sodium  |
| 0505 | LED Lamps (incl. retrofit LED lamps) |                                                   |
| 0506 | Household Luminaires (incl. household incandescent fittings & household LED luminaires) |                                                   |
| 0507 | Professional Luminaires (offices, public space, industry) |                                                   |
| 0601 | Household Tools | Drills, saws, high pressure cleaners, lawn mowers |
| 0602 | Professional Tools | For welding, soldering, milling                   |
| 0702 | Game Consoles |                                                   |
| 0703 | Leisure equipment | Sports equipment, electric bikes, juke boxes      |
| 0801 | Household medical equipment | Thermometers, blood pressure meters               |
| 0802 | Professional medical equipment | Hospital, dentist, diagnostics                    |
| 0901 | Household Monitoring & Control equipment (alarm, heat, smoke, excl. screens) |                                                   |
| 0902 | Professional Monitoring & Control equipment | Laboratory, control panels                        |
| 1001 | Non-cooled Dispensers | For vending, hot drinks, tickets, money           |
