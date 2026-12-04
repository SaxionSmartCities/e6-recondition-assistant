---
sessionId: session-261204-215754-17u0
---

# Requirements

### Scope
Complete Current 2.1c by exposing authorized draft snapshot selection and verifying its transaction guarantees. Leave full workflow simulation and UI to Current 2.3a.

- Supervisors preview their own organization using its latest applicable draft or published fallback and published global configuration; administrators in their own organization may also use a global draft with published fallback. Apply type-first, family-fallback separately to each layer as specified in functional requirements §17.4.
- Return a clearly identified preview snapshot and source provenance; reject unauthorized, missing or invalid configurations. Selection must not create operational jobs or affect devices, history, escalations, lists or statistics.
- Concurrent writes or publication must yield a complete consistent snapshot, never a mixture; later changes must not alter pinned content.

# Technical Design

### Approach
`WorkflowSnapshotResolver.previewAndPersist` already authorizes, resolves, validates and persists a snapshot; `ConfigurationVersionDao.lockPublicationGate` serializes selection with cooperating writers. `PublicationGatePostgresTest` currently tests the gate through DAO operations, not the complete application transaction.

Extend the OpenAPI contract with a distinct authenticated `POST /device-types/{deviceTypeId}/preview-snapshots` operation. Derive organization from the verified identity, never from a caller-selected organization. Return a preview marker, snapshot identifier, immutable snapshot content and source provenance; document appropriate forbidden, not-found and invalid-configuration responses. Follow the generated API and `DeviceTypesResource` delegation pattern, but preserve authorization exceptions rather than converting them to generic server errors. Regenerate clients, not generated sources by hand.

Review every mutation affecting selected configuration content, applicability or referenced data against the gate and transaction boundary; fix uncovered paths and consistent lock ordering where necessary. Use `WorkflowSnapshotResolver.previewAndPersist` within one transaction through selection, validation and persistence; expose the stored snapshot rather than independently resolving it again. Keep existing published job selection unchanged.

### Files
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, `app-server/src/main/java/nl/saxion/e6/recondition/resource/v1/DeviceTypesResource.java`: preview contract and resource delegation.
- `app-server/src/main/java/nl/saxion/e6/recondition/service/WorkflowSnapshotResolver.java`, configuration authoring services and repositories: transaction and locking corrections where required.
- Existing backend resource, resolver and PostgreSQL integration tests; `tasks.md`: test evidence and status.

### Interaction
```mermaid
graph LR
Client --> Resource --> Resolver
Resolver --> Gate[Publication gate]
Resolver --> Sources[Configuration sources]
Resolver --> Snapshot[Immutable snapshot store]
Writers --> Gate
```

# Testing

### Validation
- Test API role and organization enforcement, invalid identities, missing device or layers, invalid merge, and safe error mapping; verify no operational records are created.
- Exercise supervisor and administrator draft/published combinations, type/family precedence, missing layers and provenance; confirm existing published selection remains unchanged.
- Use real PostgreSQL transactions and production service paths with deterministic synchronization for preview versus draft creation, content edit and publication in both orders, including rollback. Assert pinned payload and provenance are entirely before or after each competing commit, and remain immutable after subsequent edits; verify actual blocking and no deadlocks.
- Run targeted backend tests and generated-client/build checks. Mark 2.1c complete only with passing non-skipped integration evidence; otherwise retain it open with explicit blockers.

# Delivery Steps

### ✓ Step 1: Verify and secure snapshot transactions
Draft snapshot selection is consistently serialized with relevant configuration mutations.
- Audit `WorkflowSnapshotResolver`, authoring services and `ConfigurationVersionDao` for gate coverage and lock ordering.
- Correct transaction or locking gaps without changing published job behavior.
- Add PostgreSQL service-level race and rollback tests using actual write paths and verify immutable snapshot provenance.

### ✓ Step 2: Expose authorized preview snapshot selection
Authorized clients can request a pinned draft-preview snapshot without creating an operational job.
- Define the preview operation and response in `reconditioner-api-v1.yaml`, regenerate clients and implement resource delegation.
- Derive the organization from verified identity and preserve meaningful error responses.
- Add API and selection tests for permissions, fallback, validation and absence of operational effects.
- Run relevant checks and update `tasks.md` with evidence or remaining blockers.