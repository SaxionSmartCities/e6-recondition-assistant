# Development Plan: Guided Reconditioning Application

## Overview
The Guided Reconditioning Application is developed incrementally using an Agile methodology. Establish a small backend foundation first, then deliver end-to-end workflow slices using Jakarta EE 11, PostgreSQL and React. [The desired workflow model](docs/design/workflow-model.md) is authoritative; unspecified behavior remains open rather than being inherited from the previous model.

The MVP includes all Must-have [user stories](docs/requirements/User_Stories.md) and necessary supporting workflow behavior. Iterations 1–6 sequence that scope before release; identify supporting behavior explicitly and verify the Must-have acceptance criteria and their dependencies. Resolve conflicts between stories and the workflow model before treating affected criteria as complete. Other stories are outside the MVP unless their behavior is necessary support.

Retain the frontend shell, navigation and dashboard where practical, while adapting or replacing the workflow view and backend runtime as needed. Reuse existing infrastructure, including layered configuration resolution and transactional persistence, where it fits the new model. Define the OpenAPI contract alongside each slice and regenerate clients; test the engine, persistence, authorization and relevant UI flows together.

The seven iterations and item numbers are retained for existing checklist links. Item meanings have changed: completed checklist entries describe historical work, not completion of the new workflow. Reconcile `tasks.md` and its links separately against this plan without erasing completed history.

---

## Iterations and Incremental Goals

### Iteration 1: Walking Skeleton & Foundation
*Goal: Establish the infrastructure and runtime foundations for the new workflow.*
1.  **Infrastructure and Persistence**: Maintain PostgreSQL, WildFly 40, Jakarta EE and the database migration and transactional persistence infrastructure. Database cleaning at startup is disabled in the Flyway migration; schema changes and migrations execute non-destructively without wiping database history across restarts.
2.  **OIDC & JWT Security**: Maintain external OIDC integration, MicroProfile JWT authentication and backend authorization foundations.
3.  **Base Domain & Identity**: Maintain users, organizations and role mapping; verify exactly one organization per user, including administrators, and deny access when membership cannot be verified without inferring it from a requested job. Membership assignment is outside the MVP; enforce current verified membership, creation-time job ownership and manual, state-dependent handover when an assigned operator changes organization.
4.  **Workflow Runtime Foundation**: Define job state and cursor, distinct section-occurrence identity, immutable configuration snapshots, append-only outcomes and invalidations, and transition history. Design atomic state/history updates and job-wide stale-request protection from the start.
5.  **Initial UI and Contract**: Retain the mobile-friendly React shell, login, navigation and dashboard where practical. Define the evolving API contract alongside the runtime foundation.

### Iteration 2: Workflow Configuration
*Goal: Extend the existing layered configuration foundation to express the new workflow.*
1.  **Persistence Layer**: Adapt configuration versions, device families and immutable effective payloads to the new section and rule model.
2.  **Layered Resolution**: Support ordered and empty section occurrences and mixed rule types; allow matching section keys across an organization's family and type versions for overrides using only MERGE and REPLACE modes (§17.4), with section deletion on empty REPLACE and sortOrder uniqueness validation. Replace global/organization selection and family applicability with organization-local family/type selection. Implement manual publication, validated selection and consistent snapshot pinning; verify publication/start races and existing snapshots. Defer scheduling and in-application approval.
3.  **Configuration API**: Evolve the OpenAPI contract and endpoints for authoring and retrieving the new configuration, including immutable snapshots and a visible trace of the configuration layers used in resolution.
4.  **Validation and Scoring Configuration**: Validate rule weights, section cutoffs, the section-level all-scored-rules-failed setting and safety priorities, including configurations without scored rules and configurations with no executable rules.
5.  **Configuration UI Bridge**: Adapt the React configuration and workflow rendering boundaries to the resolved model while retaining the common shell. Support clearly labeled, authorized full-workflow previews isolated from operational jobs, device history, escalations and statistics.

The accepted family/type model permits at most one family set per organization and removes applicability lists and
family-set transfers. Preview draft selection, publication impact and warning behavior and library copying require
product-owner review before implementation. Prior applicability work is historical evidence,
not evidence that the accepted model is implemented.

### Iteration 3: First End-to-End Workflow Slice
*Goal: Create and complete a configured job through an authorized, safety-aware path.*
1.  **Atomic Job Start**: Require a scanned or entered device ID and selection of a predefined device type; generate a job ID and create and start the job atomically at the first executable rule, skipping empty sections and rejecting configurations with no rules.
2.  **Ordered Execution and History**: Execute rules in configuration order against the job's immutable snapshot, without operator-initiated skipping of included sections; record outcomes and transitions atomically with state changes and reject stale requests.
3.  **Section Evaluation**: Implement weighted scoring with exact cutoff comparisons, configurable all-scored-rules-failed scrapping or normal escalation, and correct handling of unscored and empty sections.
4.  **Immediate Safety Enforcement**: Enforce failed safety rules immediately, including configured escalation priority, before section evaluation.
5.  **Completion and Authorization**: Advance through sections to completion or the required scrap/escalation state; enforce organization and assigned-operator permissions in the backend.
6.  **React Workflow Slice**: Connect job creation and rule execution to a minimal workflow view using the regenerated API. Present one clear inspection or corrective-action step at a time with the agreed `PASS`/`FAIL` answer labels; provide assistance and review commands rather than requiring operators to guess. Dedicated functional-test presentation is deferred beyond the MVP. Do not expose an incomplete workflow for production without the safety and authorization guarantees required by its available configuration.

### Iteration 4: Safety and Review
*Goal: Deliver assistance, immediate safety hard-stops, and review flows with appropriate permissions and auditability.*
1.  **Assistance and Immediate Stops**: Standardize operator assistance on `TECH_REVIEW` with `NORMAL` priority (`HELP` is deprecated). Enforce hard safety stops via `scrapOnFailure` (directly moving failed safety gates to `SCRAPPED` or `PENDING_EVIDENCE`) and keep physical handling instructions accessible across active failed outcomes.
2.  **Escalation Review & Repair Decisions**: Support justified technician or supervisor decisions (`RESUME`, `REPAIR`, `SCRAP_DEVICE`, `TERMINATE`), implementing the two-way `RESUME` reset (retaining cursor for single-rule failures, or resetting to first scored rule and invalidating subsequent outcomes for section-score escalations). Support `REPAIR_DONE` (resetting all progress to start), `HOLD`, and `SCRAP_DEVICE` repair decisions, closing active escalations and repairs while retaining history.
3.  **Authorization and Handoffs**: Enforce organization and role permissions, assigned-operator restrictions and cross-organization administrator read-only job access in the backend and UI.
4.  **Review Experience**: Show relevant status instructions, review decisions, physical handling instructions, and the technician list for urgent escalation; integrate the slice through API and React.

### Iteration 5: Handover and Correction
*Goal: Support safe pauses, reassignment and correction while preserving history.*
1.  **Hold and Resume**: Implement hold, operator reassignment on resume and phase-dependent resets, including restarting the current safety-check section occurrence. Verify technician-led manual handover after an assigned operator changes organization, without automatic transfer or reassignment.
2.  **Go Back**: Implement `GO_BACK` across executable rules, including invalidation of affected outcomes and scores and rejection at the first rule.
3.  **History and Evidence**: Implement independently configured intake, defect and final photo requirements, pending final dispositions, authorized safety waivers and traceable evidence corrections in non-terminal states; enforce organization and assignment permissions and closed-job locking. Associate evidence with its intake event, defect report or inspection point, or final disposition as appropriate. Retain photos, waivers and their history indefinitely and preserve immutable answers, decisions and ordered invalidations across resets; with startup database clearing disabled, verify that persisted history and evidence survive application restarts. Derive active outcomes without reusing invalidated answers.
4.  **Configuration Administration**: Adapt configuration management interfaces for the new sections, rules, scoring and status-specific instruction content as prioritized; the Should-have administration stories are not independently required for the MVP.

### Iteration 6: Repair, Recovery and Hardening
*Goal: Complete the remaining lifecycle transitions and verify recovery and concurrency.*
1.  **Repair Lifecycle**: Implement repair completion, cancellation and related decisions, with justification, the specified resets and operator reassignment on resume.
2.  **Termination and Undo**: Implement authorized termination and `UNDO` of eligible completed or scrapped jobs, preserving history and evidence and applying the specified reset.
3.  **Failure Recovery**: Implement guarded failure recording in a separate transaction, distinguishing expected rejections from application failures and preserving terminal or concurrently changed jobs.
4.  **Concurrency and Integration Testing**: Verify stale-request rejection for every committed job modification, atomic state/history updates, guarded failure recording and race conditions across persistence, API and UI.
5.  **MVP Release Verification**: Verify all Must-have stories and necessary supporting workflow behavior end to end, including permissions, auditability, safety and applicable lifecycle transitions. Resolve or explicitly track story/model conflicts before accepting affected criteria; do not treat historical checklist completion as evidence.

### Iteration 7: Optional Enhancements & Final Polish
*Goal: Improve usability and operational quality according to product priorities.*
1.  **Optional Features**: Consider visual assistance, automatic eligibility checks, adaptive risk profiling, dedicated configurable finishing checklists and repeat tests including initial-result comparison if prioritized after the MVP. Specify the future mandatory-check and review behavior in the workflow model before implementation; the proposed eligibility tree is not approved operational policy and future exclusions, hazard data and handling guidance require safety review.
2.  **Governance & Localization**: Consider scheduled activation and multi-language support after the MVP; in-application configuration approval remains Won't-have unless reprioritized.
3.  **Advanced Monitoring**: Consider dashboards for performance and quality bottlenecks.
4.  **Hardening**: Perform end-to-end performance tuning and scenario-based load testing as prioritized.

---

## Dependencies, Risks, and Considerations

### Dependencies
- **PostgreSQL and WildFly**: Transactional persistence, migrations, Jakarta EE and identity-provider integration must be available and operational. Automatic database clearing at startup is disabled in the Flyway migration, ensuring database history and schema state are preserved across server restarts.
- **Asset Storage**: If evidence capture is required, provide reliable storage and retain uploaded evidence across workflow resets; the workflow model does not prescribe a storage implementation.
- **API and Client Generation**: Keep the OpenAPI specification and generated backend and frontend contracts aligned with each delivered slice.

### Risks
- **Concurrency and Recovery**: Stale requests, partial history writes and failure-recording races can corrupt workflow state; enforce atomicity and guarded recovery from the foundation and verify them with integration tests.
- **Configuration Resolution Performance**: Layered configuration resolution and JSONB persistence may require indexing or caching as usage grows.
- **Connectivity on the Shop Floor**: Handle interrupted or ambiguous requests safely, refresh current state and avoid duplicate operations.
- **Non-Technical User Adoption**: The operator interface must be intuitive and usable under shop-floor conditions.

### Key Considerations
- **Immutable Versioning and History**: Each job uses its immutable effective configuration; preserve answers, decisions, invalidations and transition history. With startup database clearing disabled, persisted database history and evidence are retained across restarts rather than cleared.
- **Scope**: Status-specific instructions are content, not executable workflow sections. Physical repair, hazard resolution and disposal are outside the application.
- **Safety and Scope**: Automatic eligibility checks, adaptive risk profiling, dedicated finishing checklists and repeat-test comparison are deferred beyond the MVP. Agree with safety stakeholders which devices and manually configured workflows are safe to admit and which checks each device type needs; mandatory safety screening and immediate escalation remain required. Photo requirements apply only when configured as specified in the workflow model.
- **Mobile-First Design**: Optimize the React interface for touch, high contrast and shop-floor use.
- **Configuration Flexibility**: Support new device categories and safety rules through validated configuration without redeployment where practical.
