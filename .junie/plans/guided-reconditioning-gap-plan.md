---
sessionId: session-261127-090656-1nrt
---

# Gap Analysis

### Existing journey and gaps
- **Start and configuration:** `ConfigurationService` merges effective global and organization versions and stores checksum-deduplicated JSON with source configuration metadata; `JobConfigurationSnapshotService` commits the payload before `JobService` passes its ID to Temporal. `ReconditionerActivitiesImpl` loads that ID through the worker-only payload endpoint. `V000__baseline.sql` rejects payload updates and deletes; existing PostgreSQL, transaction and worker tests cover parts of this path. No new snapshot mechanism is needed. Remaining gaps: asynchronous first-action/error handling; validation of ordering, overrides and supported semantics; and traceability through `WorkflowConfigMapper`, which currently defaults missing identifiers and does not map source configurations. Site scope is not yet resolved.
- **Operator journey:** `WorkflowPage.tsx` renders one rule at a time and uses action revisions and idempotency keys, but blocks rule-level required photos and accepts only a positive inspection checkbox. It cannot normally report defects or complete photo-required rules; section-only evidence is merely a manually entered reference. Unsupported rule types and risk actions are blocked rather than fully guided.
- **Workflow behavior:** `ReconditionerWorkflowImpl` contains safety, corrective-action and retest branches, but rule evaluation defaults missing answers to pass, uses limited hard-coded semantics, and can index an empty rule list. Status assignments bypass the search-attribute updater, including lock and completion; grade is hard-coded. Validate configuration-driven semantics and safe empty/unsupported cases instead of silently passing.
- **Server and recovery:** `JobsResource.getJobStatus` returns an empty body; `JobService.getJobStatusInfo` supplies placeholder progress and grade. Escalation queue information and status indexing are incomplete; ensure role and organization enforcement for all job operations. `jobs.service.ts` falls back to mock success on non-authentication failures for start and resolution, masking real failures.
- **Evidence and audit:** worker audit and media activities currently log rather than persist. Server `MediaAsset` stores object-storage references but does not itself implement job evidence upload or a durable job event trail. Escalation UI omits the documented retry decision.
- **Role authorization:** `JobsResource` uses one operator/technician/supervisor class gate for job operations, excludes administrator, and accepts organization filters from requests; per-operation and tenant enforcement must be verified. `AuthProvider.tsx` recognizes technician, but recognition alone does not enforce inherited capabilities. `ConfigurationAuthorization` provides a reference for organization-scoped supervisor and system-wide administrator checks.

### Outcome
An operator, technician or supervisor follows the pinned effective configuration to completion or a safe escalation; technicians and supervisors can review and resolve escalations in their organization, and administrators retain system-wide authority. Durable evidence and audit are server-managed. Configuration authoring, broad adaptive-risk features and external integrations beyond necessary media storage are outside scope; preserve configuration governance and its organization boundaries.

# Technical Design

### Responsibilities and contract
- Keep orchestration and rule evaluation deterministic in `ReconditionerWorkflowImpl`; activities handle configuration and server I/O. Reuse the committed payload ID and activity result already recorded in Temporal history; preserve source-version traceability from payload into workflow status or records without inventing identifiers. Preserve replay compatibility using Temporal versioning for changed paths.
- Extend `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and generated clients as needed. Define initialization success/failure and timeout behavior; expose accurate current action and status including completed-step count and final grade when actually calculated. Do not fabricate a grade.
- Define and validate a supported configuration contract for section/rule ordering, answer values, required evidence, safety actions, corrective actions, retest and terminal outcomes. Fail closed with an actionable error for unsupported or inconsistent configuration; do not infer new safety policies from free-form metadata.
- Persist job-scoped audit events and evidence metadata through authenticated, tenant-authorized app-server APIs and activities; use server-managed upload/object storage for photo bytes. Define stable event and upload identifiers so activity retries and submission retries do not duplicate records. Verify references belong to the job and organization before accepting them. Never trust submitted operator or supervisor IDs over authenticated identity.
- Enforce JWT identity and effective capabilities even with only the highest role in IAM: technician inherits operator; supervisor inherits technician within their organization; administrator has system-wide authority. Restrict escalation review and resolution to technicians or supervisors in the job organization, or administrators; deny operator overrides and preserve safety restrictions. Apply checks to listing, direct job access, updates, evidence and audit; derive actors and organization from trusted identity and job data, never request filters or submitted IDs, and fail closed if organization is unknown. Detailed job ownership and approval authority remain undefined; do not invent policies or grant technicians grading overrides.
- Route lock, retry, unlock, technician and scrap consistently with mandatory justification and durable actor-attributed audit. Capture final escalation evidence and notify the organization's supervisor. Update Temporal search attributes for every lifecycle transition and return meaningful escalation context. Handle duplicate, stale and concurrent submissions without advancing twice.
- Keep supervisor configuration, reference media, user management and quality monitoring organization-scoped and administrator management and monitoring system-wide; verify existing boundaries and identify gaps without expanding this workflow plan into configuration authoring or full management features.

### Relevant files
- Modify `workers/worker-reconditioner/src/main/java/nl/saxion/e6/reconditioner/workflow/{ReconditionerWorkflowImpl,ReconditionerActivitiesImpl,WorkflowConfigMapper}.java` and shared workflow contracts under `common` as required.
- Modify `app-server/src/main/java/nl/saxion/e6/recondition/{resource/v1/JobsResource.java,service/JobService.java,service/ConfigurationService.java}` and relevant mappers; reuse `service/JobConfigurationSnapshotService.java`, `repository/ConfigurationPayloadDao.java` and the existing worker-only `resource/v1/ConfigurationPayloadsResource.java`. Add server-side job audit/evidence resources, services, persistence and migrations consistent with existing patterns.
- Modify `app-frontend/src/pages/workflow/WorkflowPage.tsx`, `src/services/jobs.service.ts`, `src/context/AuthProvider.tsx` and landing role perspective, intake and escalation components as needed, and generated API bindings. Reuse identity and scope patterns in `ConfigurationAuthorization`. Update `tasks.md`, preserving phases and linking modified tasks to existing user stories and development-plan items.

### Flow
```mermaid
graph LR
Operator --> Frontend
Frontend --> Server
Server --> Temporal
Temporal --> Worker
Worker --> Server
Server --> Storage
Technician --> Frontend
Supervisor --> Frontend
Administrator --> Frontend
```

### Risks
Temporal history replay, retention and activity retry behavior require explicit compatibility and deduplication tests. Media storage deployment, access policy, file limits and retention must be specified during implementation; fail safely if storage is unavailable.

# Testing

### Validation
- Use `TestWorkflowEnvironment` and mocked activities for ordered multi-section/rule execution, empty sections, validation, safety lock, corrective/retest, all resolution decisions, terminal states, duplicate updates and replay compatibility. Extend existing snapshot tests to verify pinned payload behavior across later configuration changes, retry, worker mapping and source traceability; retain PostgreSQL immutability and transaction tests.
- Add server resource/service and persistence tests for all four roles, inherited capabilities with single-role tokens, operator resolution denial, same-organization technician/supervisor resolution, cross-organization denial, administrator system-wide access, forged organization/actor IDs, missing identity or organization, startup failures, status bodies, escalation visibility, event deduplication and evidence ownership/upload failures.
- Extend frontend tests for role-specific perspectives and inherited capabilities, intake errors, resume/reload, positive and negative answers, required photos, uncertain submissions, conflicts, locks, justified technician/supervisor resolution and completion; ensure production failures never create mock jobs.
- Exercise an end-to-end configured job through completion and an escalation/retest path; run applicable Gradle quality checks and frontend tests.

# Delivery Steps

### ! Step 1: Make job startup and configuration reliable
A job starts against a validated, traceable effective configuration and returns a usable initial action or a clear failure.
- Harden `JobService`, `JobsResource`, and worker configuration mapping and initialization, including bounded waits and accurate HTTP errors.
- Reuse the existing committed immutable payload and payload-ID workflow input; do not reimplement snapshot pinning.
- Define supported configuration semantics and validate ordering, rules and overrides; preserve actual source-version metadata through worker mapping and job traceability, removing fabricated mapper defaults where unsafe.
- Extend existing payload, snapshot transaction and worker tests for configuration changes after job start, retries, mapping and traceability.
- Implement trusted-identity role inheritance and organization authorization for job start, list, read and updates, including administrator system-wide access; test forged filters and cross-organization access.
- Allow administrators to explicitly select the target organization when starting a job; validate the selection on the server and use it for the job and configuration.
- Remove mock-success fallback for job creation; test startup, missing configuration, unsupported configuration and tenant isolation.
- Update relevant linked `tasks.md` checklist entries without changing phase structure.
- TODO: Verify snapshot pinning against a real database across subsequent configuration changes.
- TODO: Verify compatibility with historical Temporal workflow histories.

### ! Step 2: Implement safe workflow progression and status
Configured rules drive reliable progression, defect handling and accurate job status.
- Extend `ReconditionerWorkflowImpl` and shared contracts to validate answers, support configured safety and corrective/retest paths, and fail closed for unsupported inputs.
- Update search attributes on all transitions and expose real progress and terminal outcomes through `JobService` and `JobsResource`.
- Version replay-sensitive changes and cover empty sections, failed rules, idempotency, concurrency and replay in Temporal and server tests.
- TODO: Replay pre-change production histories; legacy executions may retain fabricated output grades.
- TODO: Complete durable rule-photo evidence in Step 3 and verify remaining concurrency interleavings.

### ! Step 3: Persist job evidence and audit via server
Job events and required photo evidence are durably stored and associated with the correct tenant and job.
- Add authenticated server upload, evidence metadata and audit APIs, storage integration, persistence and migrations; update OpenAPI and generated clients.
- Replace worker logging-only activities with idempotent server calls, using stable retry identifiers and authenticated worker identity.
- Validate file and reference ownership and derive audit actors from authenticated identity; test retry duplication, storage failures, authorization and tenant boundaries.
- TODO: Persist step-to-evidence associations, replace the logging-only media activity, and enable rule-required photos only after ownership is enforced end to end.
- TODO: Bind human audit actors to authenticated requests; worker-authenticated audit records currently identify the worker only.
- TODO: Verify migrations, concurrent idempotency, upload failures and tenant isolation against PostgreSQL; document storage capacity and retention policy and complete generated/frontend clients.
- TODO: Replace PostgreSQL photo-byte storage with the planned file service when available; retain authorized job-scoped evidence metadata and references.

### ! Step 4: Complete operator and escalation-review journey
Operators and inherited roles can complete configured steps; technicians and supervisors can resolve their organization's escalations without simulated success.
- Update `WorkflowPage.tsx` to render supported answer types, positive and negative inspection outcomes, photo upload, recovery and terminal states.
- Complete escalation context and role-sensitive landing UI for technician, supervisor and administrator; deny operator resolution and enforce organization scope on server APIs.
- Support justified, audited decisions including retry, subject to safety restrictions; capture final escalation evidence and notify the organization's supervisor.
- Remove mock-success fallback for escalation and surface actionable service errors; test role inheritance, cross-organization denial, administrator access, reload, stale revisions, uncertain retries, locks, resolution and completion.
- TODO: Complete required-photo upload and final escalation evidence after durable step associations are supported; notify the organization's supervisor when notification infrastructure exists.
- TODO: Bind escalation audit to authenticated human actors and verify recovery across browser sessions; verify role and tenant enforcement end to end.
- TODO: Remove remaining mock dashboard reads or clearly distinguish them from production data.

### ! Step 5: Verify end-to-end configured journeys
A real configured job is verified from intake through completion or escalation and resolution.
- Add integration coverage across frontend, server, worker and durable records for normal, defect/retest and safety-lock paths, including technician and supervisor resolution, operator denial and administrator access.
- Run applicable frontend and Gradle quality checks and document workflow usage, supported configuration and storage requirements.
- Mark only verified completed tasks in `tasks.md`, retaining user-story and development-plan links.
- TODO: Run real end-to-end configured journeys and cross-service integration coverage once durable evidence, notification and required services are available.