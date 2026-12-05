---
sessionId: session-261205-175209-143e
---

# Requirements

### Outcome
Preserve the landing page’s appearance while reconciling frontend calls with the current OpenAPI contract. Add dedicated backend dashboard reads for real workflow queues and supported statistics; retain clearly labeled local demo data only for features that cannot be derived from persisted data.

### Boundaries
- Sample actions must never modify or imply changes to real jobs; distinguish demo success, counts and navigation from live operations.
- Keep existing authentication and authorization behavior; do not silently substitute sample data for authentication or live API failures.
- Expand dashboard read APIs without changing workflow transitions or restoring the obsolete jobs API.
- Alternative: frontend-only reconciliation with labeled sample queues and locally simulated actions; do not implement both as competing sources for the same supported feature.

# Technical Design

### Current state
- `app-frontend/src/services/api.ts` binds obsolete `JobsApi` operations alongside `WorkflowJobsApi`; `jobs.service.ts`, `jobs-fallback.ts`, landing models, components and tests depend on old operations and models.
- `reconditioner-api-v1.yaml` exposes assigned workflow summaries containing only job ID, status and creation time, not the former rich facility queues. `WorkflowJobsResource` implements `POST /workflow-jobs/{jobId}/review-decisions` for revision-checked escalation decisions. `DashboardApi` is specified but a corresponding resource was not found; verify availability.
- `workflow.service.ts` and `WorkflowPage.tsx` already implement current workflow operations. `App.tsx` routes to `/workflow-jobs/:jobId`, whereas `LandingPage.tsx` still navigates to `/workflow/:jobId`.
- `app-frontend/build.gradle` generates into `build/generated`; stale generated files or cached task outputs can conceal incompatibilities.

### Approach
- Diagnose and correct generation/incremental tracking in `app-frontend/build.gradle` so a clean generation from the current specification cannot retain obsolete APIs; do not edit generated files. Ensure build, tests and lint consume fresh output.
- Replace obsolete bindings and types in `services/api.ts`, `services/jobs.service.ts`, `models/landing.ts` and consumers with current generated contracts or explicit frontend-only sample models. Retain `workflow.service.ts` as the live workflow adapter.
- Add dedicated dashboard reads in `reconditioner-api-v1.yaml`, implemented through resource → service → `JobDao` query layers, without changing the existing workflow list contract. Use only persisted workflow jobs and fields actually available; derive queue classification from authoritative workflow state, not legacy job semantics.
- Preserve the existing landing components and role perspectives. Connect queues and supported statistics to the new reads; retain explicitly labeled sample state and local-only actions only for unsupported features. Use the existing review-decisions endpoint for authorized real jobs. Never route a sample job to a real workflow or merge sample counts with live counts without labeling.
- Connect quick intake to `workflowService.start` with `deviceTypeId`, `deviceIdentifier` and an idempotency token; retain the same token and identical parameters for an uncertain retry, and navigate successful real jobs to `/workflow-jobs/:jobId`. Reconcile administrator organization selection with the actual current request and authorization contract instead of sending obsolete fields. Preserve existing workflow conflict and error handling patterns.
- Maintain `tasks.md` for completed work, linking any new or modified checklist items to existing applicable user stories and plan items.

### Dashboard contracts and authorization
- Define `GET /workflow-jobs/queue?view=active|escalated|completed&offset=0&limit=25` returning paginated workflow summaries, including job ID, status, timestamps and available device and escalation details; validate pagination and use stable ordering. Specify which fields are nullable based on actual persisted data.
- Define `GET /dashboard/workflow-stats` for supported counts using the same authorized job scope and explicit lifecycle predicates; do not invent time windows or metrics unsupported by the authoritative requirements or stored data. Leave unresolved metrics labeled as demo until defined.
- The active queue includes all open jobs, including escalations; the completed view includes all closed outcomes and is labeled closed in the UI. Keep the historical escalation count labeled as demo until further specification and implementation; daily aggregation may be considered later.
- All workflow roles may read dashboards within their authorized scope; administrator reads default to all organizations.
- Enforce verified identity, assigned-operator and organization scoping in the backend; retain the administrator cross-organization read-only exception. Never permit a cross-organization mutation through a dashboard action. Use current authorization services and verify exact role behavior against the authoritative requirements.
- Review decisions use `POST /workflow-jobs/{jobId}/review-decisions` with revision, decision and justification; on `409`, reload instead of silently retrying an old revision.

### Interaction
```mermaid
graph LR
Landing --> DashboardReads --> DashboardResource --> DashboardService --> JobDao
Landing --> WorkflowService --> WorkflowAPI
Landing --> SampleDashboardState
WorkflowService --> WorkflowPage
```

### Risks
The authoritative workflow model describes functionality beyond the current endpoints. Sample interactions are demonstrations only, not implementations of those transitions; avoid inventing live workflow semantics.

# Testing

### Validation
- Test dedicated queue and statistics reads at resource, service and database layers, including role/organization isolation, administrator read-only access, pagination, status classification and consistency of counts. Use disposable PostgreSQL where persistence behavior matters.
- Regenerate from a clean output and verify obsolete generated API files cannot survive; run frontend build, tests and lint, including a repeat incremental run after a specification change.
- Update service and landing Vitest coverage for live assigned jobs, real intake request and retry token, route navigation, loading/auth/error handling, sample labels and local-only actions.
- Verify sample IDs never reach live workflow endpoints and that switching between real and sample UI does not misrepresent persistence. Test administrator intake against the actual contract.

# Delivery Steps

### ✓ Step 1: Correct generated API and service bindings
Frontend generation and service contracts match the current OpenAPI specification.

- Diagnose stale output and cache behavior in `app-frontend/build.gradle` and ensure clean, correctly tracked generation.
- Remove obsolete `JobsApi` bindings and migrate affected service and model references to current contracts or explicitly frontend-only sample types.
- Update service tests and verify clean regeneration and incremental invalidation.

### ✓ Step 2: Connect landing workflow intake and navigation
Real landing-page workflow operations use the existing workflow API and routes.

- Reuse `workflow.service.ts` for assigned jobs and intake, including safe idempotent retry handling; connect real review decisions to the existing revision-checked endpoint when accessible.
- Reconcile intake fields and administrator behavior with the current contract and preserve existing visual styling.
- Route real job actions to `/workflow-jobs/:jobId` and test success, failures, permissions and navigation.

### ✓ Step 3: Implement dedicated dashboard reads
Authorized dashboard queues and supported counts are available from the backend.

- Define dedicated queue and statistics operations in `reconditioner-api-v1.yaml` and regenerate clients; preserve the existing workflow list contract.
- Implement resource, service and `JobDao` reads using persisted workflow state, explicit scope, stable pagination and supported metric definitions.
- Test role and organization isolation, administrator read-only access, queue classification and counts at the appropriate backend and database layers.

### ✓ Step 4: Connect dashboard and isolate remaining demos
The existing landing design displays real dashboard data and labels any unsupported demos.

- Adapt `LandingPage.tsx`, queue and escalation components, and `jobs-fallback.ts` to use dedicated reads while isolating unsupported sample features and local-only actions.
- Prevent sample actions and IDs from reaching real workflow APIs; surface live errors rather than disguising them as sample results.
- Update landing tests, run frontend verification, and reconcile applicable `tasks.md` entries, including Current 1.4b, with existing story and plan references.