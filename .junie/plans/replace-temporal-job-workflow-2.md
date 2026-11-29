---
sessionId: session-261129-092153-1ds1
---

# Requirements

### Outcome
Continue the existing Temporal-removal plan, using serialized effective-configuration snapshots and preparing configuration in `JobsResource`. Snapshot creation can commit before job creation; unused snapshots are acceptable. No existing data or Temporal execution migration is required.

Preserve guided transitions, safety, escalation, attempts, audit, evidence, organization authorization, revision checks and idempotent retries. Retain the agreed domain-based queue filters and remove Temporal and all workers.
Pass configured approved-action instructions to the client in `StepAction` and require human confirmation of each instruction.

# Technical Design

### Configuration flow
- In `JobsResource.startJob`, resolve and authorize the target organization and device type using existing services, pin the effective configuration through `JobConfigurationSnapshotService`, load the committed payload and decode it as the generated API `ConfigurationVersion`. Map that model into a typed domain `WorkflowConfig`; pass the snapshot ID and typed configuration to `JobService.startJob`, which rechecks authorization, persists the ID and invokes `ReconditionerTransitions.start`.
- In `submitStepAction` and `resolveEscalation`, obtain the job's pinned payload ID through an authorized service lookup, load that exact payload, decode and map it in the resource, and pass the ID and typed configuration to the service method. Under the job lock the service reauthorizes and checks the supplied ID against the immutable ID on the job before applying transitions. Do not fetch the current effective configuration for existing jobs.
- Keep an authorized idempotency replay check ahead of resource-side decoding for submissions; repeat the check inside the locked submission transaction to handle races. A matching replay returns the original response without requiring snapshot decoding, and a conflicting request fails.

### Mapping and contracts
`ConfigurationVersionMapper` currently maps domain to API only. Add an API-to-workflow-domain mapper in `app-server/.../mapping`, following existing MapStruct conventions where suitable; use Jackson to deserialize the stored payload into the generated API model. Map ordered sections, rules, source IDs, version and all execution-relevant metadata, and validate supported rule types, safety requirements and ordering using `workers/worker-reconditioner/.../WorkflowConfigMapper` as a reference. If the generated API schema or serialization omits rule metadata, extend the OpenAPI model and snapshot mapping so safety metadata survives the full round trip; do not silently substitute empty metadata.

Update `JobService` method signatures to accept the pinned ID and `WorkflowConfig`; `ReconditionerTransitions` receives the typed configuration through its existing static operations, replacing `parseConfiguration`. Treat the resource-to-service pair as an internal trusted contract: the ID check alone cannot prove a caller's configuration was decoded from that ID. Restrict and document callers accordingly, and test the resource flow. Preserve failure mapping for missing or invalid configurations and authorized lookup failures.

### Remaining migration
Continue the existing database-backed design: atomic locked job transitions, immutable history, audit and idempotency results; database queue queries with organization scoping and open/closed domain filters; OpenAPI and frontend updates; removal of Temporal dependencies, worker examples and deployment assets; updates to the workflow ADR and `tasks.md`.

```mermaid
graph LR
Client --> JobsResource
JobsResource --> SnapshotService
SnapshotService --> Database
JobsResource --> Mapper
JobsResource --> JobService
JobService --> TransitionRules
JobService --> Database
```

# Testing

### Validation
- Test snapshot pinning, API deserialization and domain mapping including section/rule order, all supported metadata, safety gates and invalid payloads; confirm source edits do not change a pinned job.
- Test all three resource flows, authorization before payload access, ID mismatch rejection, separate snapshot commit and unused snapshot after failed start.
- Test replay without decoding, conflicting keys and concurrent submissions; retain transition, escalation, evidence, audit, rollback and restart tests.
- Validate queue filters, client contracts and removal of Temporal through relevant Gradle tests and quality checks.

# Delivery Steps

### ✓ Step 1: Map pinned configurations into workflow domain
Serialized snapshots can be decoded and mapped without losing execution rules.
- Add API-to-`WorkflowConfig` mapping and validation using existing mapping conventions and worker behavior.
- Accept configured approved-action sections and preserve their instructions.
- Extend API snapshot representation if needed to preserve rule metadata.
- Test ordering, safety metadata and malformed payloads.

### ✓ Step 2: Prepare snapshots in job resource
Job resource methods provide the pinned configuration to synchronous service operations.
- Pin and decode the snapshot before `JobService.startJob`, allowing a separately committed unused snapshot.
- Load and decode the authorized job's pinned snapshot for submissions and escalation resolution; pass its ID and typed configuration to the service.
- Implement authorized early idempotency replay and test resource error and authorization behavior.
- Update the service signatures, verify supplied snapshot IDs under lock, and use the supplied typed configuration in transitions so resource changes are safe and functional.

### ✓ Step 3: Complete transactional workflow transitions
JobService applies typed configuration to durable, authorized job transitions.
- Remove the remaining custom configuration decoder and complete pure `ReconditionerTransitions` operations.
- Complete atomic history, audit, evidence, revision and idempotency handling; repeat replay checks under lock.
- Require confirmation of each configured approved action before advancing.
- Test concurrency, escalation, rollback and restart recovery.

### ! Step 4: Finish database queues and remove Temporal
The application operates without Temporal using domain-based queue filters.
- Complete database queue queries and update OpenAPI and frontend consumers.
- Remove Temporal workers, dependencies and runtime assets; update documentation, ADR and `tasks.md`.
- Run relevant tests and quality checks, including startup without Temporal.