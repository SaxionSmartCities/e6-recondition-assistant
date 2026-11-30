---
sessionId: session-261130-114321-1e72
---

# Requirements

### Outcome
Store and return an `EffectiveConfiguration` containing the merged executable `WorkflowConfig` and source descriptions. `JobService` reads that same record and executes its workflow.

- Source descriptions are mapped with MapStruct from the versions selected for the completed merge; preserve the existing override-first merge order. They contain set attributes plus source version ID and number, not sections.
- Remove `sourceConfigurations` from the configuration-version entity and API model. Preserve section `required` in authoring classes and the database, but keep execution mandatory; optional behavior remains future work.
- Omit authoring-only section sort order and override mode from the executable snapshot; ordered lists convey execution order.
- No legacy snapshot migration or compatibility decoder is needed.

# Technical Design

### Snapshot and validation
Introduce `service.dto.EffectiveConfiguration(WorkflowConfig workflowConfig, List<SourceConfiguration> sourceConfigurations)` and a compact `SourceConfiguration` record with version ID and number, set ID, display name and scope. Keep source version IDs already present in `WorkflowConfig` for existing consumers, deriving them from the same selected sources.

In `ConfigurationService`, select the source versions locally, merge as today, then map their descriptions after the merge in the same override-first order. Remove transient source tracking from `domain.entity.ConfigurationVersion` and adjust callers of `createEffectiveConfigurationVersion` as needed. A dedicated MapStruct mapper maps sources directly to the restricted record; another domain-to-workflow mapping replaces the current API-model intermediary.

Extract the execution checks from `WorkflowConfigMapper` into a separate validator. Validate the full merged domain input, including unique keys, sort orders, rule types and execution settings, before fields are discarded; validate the mapped result before checksum lookup or insertion. Handle invalid or null ordering before merge sorting, rather than allowing an incidental null failure. Preserve defaults and sorting. Canonicalize map serialization and preserve list order for stable checksums; retain the existing payload collision/schema checks. Source-description changes deliberately affect snapshot identity.

`JobService` deserializes `EffectiveConfiguration` and extracts its workflow for startup, submissions and escalation, retaining authorization, replay order, pinned payload selection and shared transaction semantics. Reject malformed or structurally invalid snapshots at load; do not silently accept unsupported snapshot formats.

Remove `sortOrder` and `required` from `WorkflowSectionConfig`, updating `ReconditionerTransitions.action` to emit mandatory actions explicitly; keep `ConfigurationSection.required` unchanged. Update constructors and tests throughout the project.

### API and files
- Define explicit `EffectiveConfiguration`, source and workflow schemas in `app-server/src/main/api-spec/reconditioner-api-v1.yaml`; change both effective and stored-payload response schemas to match the serialized record exactly. Regenerate clients and models rather than editing generated code.
- Update `DeviceTypesResource` and `ConfigurationPayloadsResource` as needed while preserving authorization and raw stored JSON behavior; update `app-frontend/src/services/device-types.service.ts` and `app-frontend/src/pages/configurations/EffectiveConfigurationPage.tsx` to show source descriptions and ordered workflow fields, omitting unavailable authoring details.
- Update `tasks.md` to reflect completed effective-validation work and keep optional sections as future work.

### Flow
```mermaid
graph LR
Sources --> Merge --> Validator --> WorkflowMapper
Sources --> SourceMapper
WorkflowMapper --> Snapshot
SourceMapper --> Snapshot
Snapshot --> Payload
Payload --> JobService
Payload --> InspectionAPI
```

# Testing

### Validation
- Extend `ConfigurationServiceTest` and mapper/validator tests for merge precedence, restricted source fields, mandatory sections, ordering and invalid merged rules; verify invalid results never reach checksum lookup or insertion.
- Verify deterministic serialization, reuse, collision handling, JSON round trips and immutable source descriptions after source changes.
- Update `JobServiceSnapshotTest` and submission/escalation tests for the new format, malformed payloads, pinned behavior and authorization/replay order; cover rollback via a CDI/database-backed test where available.
- Update resource and frontend tests for both API responses, source rendering and omitted fields; run relevant backend tests, frontend tests and build checks, reporting any environment blockers.

# Delivery Steps

### ✓ Step 1: Build validated executable snapshots
Effective configurations are built from validated merged domain data with explicit source descriptions.

- Add the service records and MapStruct source and workflow mappings.
- Extract merged-input and executable-result validation; preserve ordered merge behavior and remove entity source tracking.
- Adjust workflow section representation and mandatory action behavior without changing stored authoring fields.
- Cover mapping, validation, merge ordering and malformed input in focused tests.

### ✓ Step 2: Persist and consume symmetric snapshots
Snapshots store the new record and jobs execute the workflow decoded from their pinned payload.

- Serialize deterministically and validate before checksum lookup or insertion in `ConfigurationService`.
- Decode and structurally validate the new record in `JobService`, preserving authorization, replay and transaction boundaries.
- Test round trips, reuse, pinned execution, invalid snapshots and transaction behavior where supported.

### ✓ Step 3: Expose and inspect the new contract
Both snapshot endpoints and the inspection page use the new effective-configuration shape.

- Update the OpenAPI schemas and regenerate generated types.
- Adapt resource handling, frontend service and inspection page while retaining existing access controls.
- Update API and frontend tests, run relevant checks and update `tasks.md`.