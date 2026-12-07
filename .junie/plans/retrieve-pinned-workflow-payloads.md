---
sessionId: session-261207-231536-8c5z
---

# Requirements

### Outcome
Replace escaped snapshots in job-state responses with the ID of the immutable pinned configuration payload. The workflow page retrieves the JSON payload when starting or reopening a job and continues to use the pinned configuration for rendering and navigation.

Any verified member of an organization may retrieve a payload associated with that organization, regardless of job ownership. Preserve administrators' existing cross-organization workflow-read capability. Anonymous and unverified users cannot retrieve payloads.

Update `tasks.md` with linked checklist entries; do not mark them complete before implementation and verification.

# Technical Design

### Design
`WorkflowSnapshotResolver` persists content-addressed snapshots; `Job` retains the pinned payload ID and organization. `WorkflowJobsResource.map` currently emits `state.snapshot()`, while `ConfigurationPayloadsResource` restricts JSON retrieval to administrators.

- Change `WorkflowJobState` in `app-server/src/main/api-spec/reconditioner-api-v1.yaml` to require `configurationPayloadId` instead of `snapshot`; propagate the ID through `JobWorkflowApplicationService.Result` from the persisted job for every state response, including idempotent starts and commands. Regenerate API models rather than editing generated code. Keep the internal snapshot and replay logic unchanged.
- Allow verified organization members to read payloads associated with their organization through a job-to-payload lookup in the job DAO, with authorization in the service layer; do not require individual job ownership. Retain administrator cross-organization access and avoid exposing other organizations' payload existence. Handle shared, deduplicated payloads correctly and retain 404 for inaccessible or missing IDs. Update endpoint security and OpenAPI documentation.
- In `app-frontend/src/services/workflow.service.ts` and `app-frontend/src/pages/workflow/WorkflowPage.tsx`, fetch and validate JSON by ID, including on reopen, and use it in place of string parsing. Default to an active-page, ID-keyed cache, cleared on identity/organization change or unmount; guard against stale asynchronous responses. Show loading and retryable failure states and disable actions that require the payload until it is valid.
- Update `tasks.md` within existing phases, linking entries to applicable workflow and identity user stories and development-plan items. The attached `RestApplication` already registers both relevant resources; no registration change is needed.

```mermaid
graph LR
  Page -->|start or reopen| Jobs
  Jobs -->|payload ID| Page
  Page -->|fetch JSON| PayloadResource
  PayloadResource --> Authorization
  Authorization --> JobDAO
  JobDAO --> PayloadStore
```

### Scope note
The job association establishes organization access for pinned payloads; do not alter payload creation, persistence, or workflow execution semantics. Cache scope is a default because no preference was selected.

# Testing

### Validation
- Backend tests cover same-organization members without job ownership, administrators reading across organizations, unverified and anonymous callers, missing and inaccessible IDs, and a payload shared by multiple organizations.
- Verify start, reopen and every state-producing command return the persisted ID without an escaped snapshot; backend replay remains pinned after configuration changes.
- Frontend Vitest scenarios cover initial fetch, reuse, reopening, payload/identity changes, stale responses, invalid JSON, failure and retry, and existing workflow controls.
- Run targeted backend tests and frontend tests and build; report any infrastructure limitations.

# Delivery Steps

### ✓ Step 1: Expose organization-readable pinned payloads
Authorized users can retrieve pinned payload JSON by ID.

- Update `ConfigurationPayloadsResource`, service authorization, job DAO queries, and the OpenAPI endpoint contract.
- Support organization-wide access without ownership checks, shared payloads and administrator cross-organization reads.
- Add backend authorization and lookup tests.

### ✓ Step 2: Return payload IDs in workflow states
Every workflow state response identifies its pinned payload without embedding escaped JSON.

- Update the OpenAPI model and regenerate API sources.
- Propagate the persisted ID through `JobWorkflowApplicationService.Result` and `WorkflowJobsResource.map` while retaining internal snapshots.
- Test start, reopen, idempotent retries and state-changing responses.

### ✓ Step 3: Load pinned payloads in the workflow page
The workflow page displays and operates on the fetched pinned configuration.

- Extend `workflow.service.ts` and `WorkflowPage.tsx` with validated loading, active-page caching, stale-response protection and retryable failures.
- Update frontend tests for retrieval, cache lifecycle and workflow behavior.
- Run applicable frontend and backend checks.

### ✓ Step 4: Record implementation tasks
The current checklist accurately tracks the payload-contract and frontend work.

- Add appropriately linked entries in the existing `tasks.md` phases.
- Mark completed entries only after the relevant implementation and checks succeed.