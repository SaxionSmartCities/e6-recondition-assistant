---
sessionId: session-261206-162410-xs8u
---

# Requirements

### Scope
Implement Current 5.2a: durable optional photo capture by upload or device camera, associated with intake, a defect/inspection occurrence, or a final disposition. Photo files are publicly accessible to anyone knowing their URL; closed jobs cannot be modified.

Preserve immediate safety escalation and existing fail-closed behavior for required or unknown photo configurations. Requirements, pending dispositions, waivers and corrections remain under Current 5.2b–c; do not mark those tasks complete. Update `tasks.md` with evidence only after the slice passes its checks.

# Technical Design

### Current implementation
`JobEvidenceService` and `JobEvidenceDao` store JPEG/PNG bytes in PostgreSQL (maximum 5 MiB), validate UUIDs and hashes, and reject uploads for workflow jobs. `WorkflowJobsResource` delegates revision-protected operations to `JobWorkflowApplicationService`; `WorkflowEvidenceFreeValidator` blocks unsupported evidence requirements. `WorkflowPage.tsx` and `workflow.service.ts` implement the current React workflow.

### Staged integration
Upload validated photos first and submit their identifiers with the corresponding start, answer or disposition action. Persist the workflow event and typed association together; an unsuccessful or abandoned action may leave staged uploads indefinitely, with no cleanup or retention policy in this slice. Pre-start uploads are scoped to the verified organization, actor and start token because no job exists yet; a successful start binds them to the new job and its intake event. Existing-job uploads are scoped to the job and authorized actor, lock the job, check its expected revision and advance it once per committed upload; the client uses the returned revision for the action.

At association time validate ownership, intended context and unconsumed status under transaction and lock; reject cross-job, cross-tenant, reused or mismatched references. Bind defect evidence to the exact occurrence and rule/outcome and final evidence to the recorded disposition. Extend start-token replay and action retry handling to include the evidence identifiers and reject mismatched retries without duplicate associations. For automatic completion or scrap, permit optional final staging before the triggering action; provide a no-photo path and never delay immediate safety escalation for upload. Reject new uploads and associations to closed jobs. Authorize association metadata reads according to the workflow model, while photo file URLs are public.

### Contracts and files
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` with staging uploads, optional evidence identifiers on actions, returned job revision, typed association metadata and public file paths; regenerate backend and frontend clients. Specify per-upload size limits, scoping and exact retry/conflict behavior.
- Extend `JobEvidenceService`, `JobEvidenceDao`, `JobEvidenceResource`, the workflow application service and resource, and `app-server/src/main/resources` Flyway schema for durable typed associations and actor attribution. Keep persistence in DAOs and avoid editing generated sources.
- Store photo files through `FileManager` and persist file references and association metadata in PostgreSQL. Use the development public file servlet and `VITE_FILE_SYSTEM_URL` as the frontend photo URL prefix.
- Add reusable camera/file capture to `app-frontend/src/pages/workflow/WorkflowPage.tsx` and its intake and review flows; use `workflow.service.ts` and localized strings. Preserve existing non-photo actions and clear error/retry feedback.

### Architecture
```mermaid
graph LR
UI --> StagingResource
StagingResource --> EvidenceService
EvidenceService --> EvidenceDAO
EvidenceService --> FileManager
FileManager --> FileSystem
UI --> WorkflowResource
WorkflowResource --> WorkflowService
WorkflowService --> EvidenceService
WorkflowService --> JobDAO
EvidenceDAO --> PostgreSQL
JobDAO --> PostgreSQL
```

### Risks
Staged uploads can accumulate indefinitely; cleanup is explicitly deferred. Upload requests must respect WildFly and application size limits. A safety escalation must not wait on capture or photo submission; retain a no-photo path. Existing fail-closed validation remains until the separately planned evidence gates are implemented.

# Testing

### Validation
Add backend service, resource and PostgreSQL tests for pre-start and job-scoped staging, all three association types, durable public file reads after reload, metadata authorization and cross-tenant isolation, closed jobs, malformed/oversized images, rollback, stale revisions, simultaneous submissions and exact versus conflicting retries. Verify failed actions leave unassociated staged uploads, safety escalation works without photos, and required/unknown evidence configurations remain rejected.

Add frontend tests for file and camera selection, optional submission, capture failure and retry, and finalizing flows. Run focused backend and frontend tests, generated contract validation, server WAR and frontend build; report any unavailable PostgreSQL or deployment checks.

# Delivery Steps

### ✓ Step 1: Implement durable staged evidence uploads
Authorized users can stage validated photos before a job start or against an existing open job.
- Extend the OpenAPI specification and regenerate clients for scoped staging, action references, association reads and public file paths.
- Update the evidence DAO, service, resource and Flyway schema for bounded images stored via `FileManager`, actor and scope metadata, and typed associations; leave orphan cleanup out of scope.
- Lock and revision-protect existing-job staging; return the updated revision and cover upload replay, authorization, validation and persistence with focused tests.

### ✓ Step 2: Associate staged evidence with workflow events
Workflow actions atomically associate staged photos with the events they create.
- Integrate start-token-scoped intake, occurrence-specific defect and final disposition references into `JobWorkflowApplicationService` and `WorkflowJobsResource`, validating scope and single use under transaction.
- Include evidence identifiers in replay and conflict checks; preserve immediate escalation, closed-job locking and the evidence-required fail-closed validator.
- Test rollback leaving staged uploads intact, contention, replay and automatic as well as reviewer-initiated dispositions against PostgreSQL.

### ✓ Step 3: Add photo capture to workflow screens
Operators can optionally capture or upload photos at supported workflow points.
- Connect reusable file and camera controls to intake, inspection and finalizing flows through the generated client and `workflow.service.ts`; stage first and submit identifiers with the latest revision. Resolve public photo paths using `VITE_FILE_SYSTEM_URL`.
- Add localized error and retry states and test capture, failed uploads, action retries and no-photo paths.
- Run relevant builds and update Current 5.2a in `tasks.md` only when implementation evidence and checks support completion.