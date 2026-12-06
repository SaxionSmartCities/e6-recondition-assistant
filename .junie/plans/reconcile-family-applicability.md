---
sessionId: session-261205-203735-14y9
---

# Requirements

### Outcome
Complete Current 2.4c: before publishing, show affected device types, lost layers and newly unavailable type/organization combinations; require explicit confirmation of gaps. Gaps are allowed, ambiguous family fallback is not. Preserve type overrides, independent layers, authorization and pinned snapshots.

Authorized previews substitute each permitted set's latest draft before applicability filtering and reject ambiguous family fallback with conflicting set identities. Guided moves and the complete family editor remain separate tasks.

# Technical Design

### Current implementation
`ConfigurationWriteService.publish` holds the publication gate, validates prospective assignments and blocks family publication. `PublishedAssignmentValidator` checks distinct family sets with type precedence. `WorkflowSnapshotResolver.selectPreview` already substitutes drafts per set and rejects ambiguity; verify rather than duplicate it. No publication REST endpoint or editor action currently invokes `publish`.

### Design
- Add an authorized impact calculation comparing current and prospective published assignments for affected types, layers and relevant organizations, accounting for type overrides, fallback and both layers. Distinguish a lost layer from a type with neither layer; do not imply that layer presence guarantees a valid merged workflow. Reuse table-focused DAOs and the existing prospective validator.
- Default to an explicit report-then-publish flow: produce a deterministic impact fingerprint bound to the candidate version and relevant report contents. At publication, acquire the existing gate before entity locks, check authorization and draft revision, recompute impact and reject stale fingerprints; require explicit confirmation when the recomputed report contains gaps. Validate ambiguity and configuration before changing state. Only then remove the family publication block. This approach is a planning default, not a user-confirmed design choice.
- Apply the same review and revalidation to type-specific publication; its replacement can also change assignment impact. Scope report visibility to authorized publishers: global administrators can inspect affected organizations; organization supervisors only see their own organization. Never expose other organizations' configuration details.
- Expose impact and publication through `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, `ConfigurationVersionsResource` or the appropriate existing set resource, and generated clients. Return structured conflicts and stale-report errors; do not rely on frontend confirmation for enforcement.
- Add a publication review and confirmation action in `app-frontend/src/pages/configurations/ConfigurationPages.tsx` using `configurations.service.ts`, existing capability/error patterns and translations. Refresh the report on staleness and preserve draft state on failure.
- Verify preview permission, per-set substitution, ambiguous IDs and isolation through existing resolver and resource tests. Update `tasks.md` with actual evidence and remaining 2.4b/2.4 and 2.3a scope; do not claim unsupported membership mutation coverage.

### Contract
Impact response includes candidate revision, deterministic report fingerprint, affected type and layer identities, lost layers, newly unavailable type/organization contexts and conflict details. Publication request carries candidate revision, report fingerprint and explicit gap confirmation. Recalculation and fingerprint comparison occur inside the publication transaction; stale or conflicting requests do not publish.

### Interaction
```mermaid
graph LR
 Editor --> API[Impact and publish API]
 API --> Service[Configuration services]
 Service --> Gate[Publication gate]
 Gate --> Impact[Prospective impact and invariant]
 Impact --> DAO[Version and type repositories]
 Gate --> Resolver[Preview resolver]
```

### Risks
Global changes can affect many organizations; include their published layers in impact computation without disclosing them to unauthorized callers. Impact and conflict checks must use the same prospective state and lock protocol; concurrent changes must invalidate confirmation rather than silently broaden its scope.

# Testing

### Validation
- Unit and PostgreSQL tests for both applicability modes, overrides, independent organizations, layer loss versus unavailability, unaffected and already-gapped types, replacement, conflicts and removal-first transfers.
- Verify authorization, explicit gap confirmation, stale report and draft revisions, rollback and competing actual service publication transactions under the gate; distinguish resource-local tests from deployed HTTP coverage.
- Exercise preview draft substitution before filtering, fallback, conflict identities, permission boundaries, snapshot pinning and no operational side effects using existing test patterns.
- Test React impact display, confirmation, stale recovery and denied/error states. Run targeted backend and PostgreSQL tests, WAR and frontend tests/build; record skipped checks and blockers.

# Delivery Steps

### ✓ Step 1: Calculate prospective publication impact
Authors can inspect affected types and gaps without changing published assignments.

- Add impact calculation alongside `PublishedAssignmentValidator`, using table-focused repositories and independent layer resolution.
- Compare published and prospective assignments for relevant organizations, including overrides and conflicts.
- Add focused unit and PostgreSQL tests for applicability, layer loss, unavailability and permission-scoped reporting.

### ✓ Step 2: Publish against a confirmed impact report
Authorized publication rechecks impact and rejects ambiguity or stale confirmation transactionally.

- Extend `ConfigurationWriteService` and the OpenAPI contract and resource with impact and publication operations.
- Validate the candidate revision and report fingerprint under the publication gate; require gap confirmation and preserve conflict checks before lifting the family publication block.
- Test authorization, stale reports, sequential transfers, rollback and concurrent service-level publications on PostgreSQL.

### ✓ Step 3: Add publication review to configuration pages
Authors can review impact and explicitly confirm gaps before publishing a draft.

- Connect `ConfigurationPages.tsx` and `configurations.service.ts` to regenerated clients and add localized impact, confirmation and conflict recovery UI.
- Test authorized actions, gap confirmation, stale report refresh and errors with frontend tests.

### ✓ Step 4: Verify preview conflicts and record evidence
Authorized previews preserve draft substitution, ambiguity rejection and isolation.

- Extend existing `WorkflowSnapshotResolver` and resource tests where coverage is missing for permissions, fallback, conflicting identities and concurrent publication.
- Run targeted backend, PostgreSQL and frontend checks and builds; update `tasks.md` with evidence and remaining scope.