---
name: remove-old-workflow-runtime
---

# Requirements

### Scope and user actions
Remove the old workflow execution path and its consumers, retaining the existing restricted new-model workflow as the sole development workflow. Old-model development jobs and history may be discarded, as confirmed by the user; no conversion or backward compatibility is required. The dashboard should use available new-model data and explicitly indicate unavailable views, not fabricated data.

**User action before implementation:** confirm any development data that must be retained has been saved elsewhere; the database is normally recreated at startup. The user has already accepted discarding old jobs and the temporary loss of legacy-only features. **User action for development use:** choose whether to enable the currently disabled workflow API in the local deployment configuration. Do not silently enable it for production.

Assistance, review, hold, evidence, linked media and other unsupported lifecycle features remain unavailable; an escalated job cannot yet be resolved through the new API. This cleanup is not MVP release approval. Continue with assistance and review as the next separately planned slice.

# Technical Design

### Current implementation and approach
`JobsResource`, `JobService` and `ReconditionerTransitions` implement the old operations; `WorkflowJobsResource`, `WorkflowApplicationService`, `WorkflowExecution` and `WorkflowRuntimePersistence` provide the restricted replacement. Inventory all callers, generated contract references and shared entity, repository, history, configuration and evidence dependencies before removing old-only code. Preserve infrastructure used by the new runtime or needed by independently retained features; do not treat legacy operations as new-model capabilities.

`App.tsx` routes both `/workflow/:jobId` and `/workflow-jobs`; replace the old route and its callers with the restricted flow. `jobs.service.ts` uses old dashboard endpoints and fabricated fallbacks. Adapt `LandingPage` and its components to the supported new-workflow list, honoring its actual authorization and response contract; clearly disable or label unsupported queues and metrics. Do not add a new dashboard subsystem or infer organization-wide reviewer access.

Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, regenerate clients, and remove old-only resource/service/mapper/test code only after checking remaining uses, including audit and evidence endpoints. Update schema and persistence mappings only where demonstrably old-only; avoid deleting shared data structures. Keep the existing new API gate and clearly report when disabled.

```mermaid
graph LR
 Dashboard --> WorkflowAPI[Restricted workflow API]
 WorkflowUI[Workflow screen] --> WorkflowAPI
 Dashboard --> Unavailable[Unsupported views]
 WorkflowAPI --> Service[Workflow application service]
 Service --> Core[Workflow execution]
 Service --> Store[(Persistence)]
```

### Validation and tracking
Test the restricted start, availability, answer, reload, stale-request and authorization paths, including PostgreSQL persistence; check old routes and mutations are no longer reachable and generated contracts compile. Test dashboard empty, disabled, unavailable and real error states without mock success. Run backend and frontend tests and builds; report skipped environment-dependent tests. Update `tasks.md` with linked cleanup work and mark only verified scope complete; leave deferred requirements open. Resolve authoritative specification conflicts with the user rather than guessing.

# Delivery Steps

### Step 1: Identify and retire old execution contracts
The old workflow API and execution engine are removed without deleting dependencies of the restricted runtime.
- **User action:** ensure disposable development data has been saved if needed; user already approved discarding old jobs.
- Inventory `JobsResource`, `JobService`, `ReconditionerTransitions`, API operations, audit/evidence consumers and shared persistence references.
- Remove old-only execution operations and implementation; retain or explicitly disable other endpoints as their actual dependencies require.
- Update the OpenAPI specification, regenerate clients and adjust backend tests; verify that no old mutation path remains reachable.

### Step 2: Connect navigation and honest dashboard views
Navigation and dashboard use only supported new-model information and show unavailable features honestly.
- Replace old workflow links and `/workflow/:jobId` in `App.tsx` and landing components with the restricted routes.
- Adapt `jobs.service.ts` and dashboard consumers to the supported `workflow.service.ts` list contract; remove fabricated fallbacks and distinguish failures from empty results.
- Mark unsupported metrics, escalations and review actions unavailable unless actually supported; update Vitest coverage.

### Step 3: Verify the development workflow and track remaining work
The restricted development workflow is verified end to end and deferred features remain explicitly open.
- **User action:** decide whether to enable the existing workflow API feature gate in the local environment; keep the default disabled unless explicitly changed.
- Exercise availability, start, answer, reload, terminal and escalation states, authorization and stale requests using applicable PostgreSQL, API and frontend tests; report unavailable infrastructure and skipped tests.
- Run relevant builds and update linked `tasks.md` entries based on demonstrated results; leave assistance, review, evidence, broader authorization and release verification open.
- Plan the assistance and review slice separately after cleanup rather than expanding this cleanup into an MVP implementation.
