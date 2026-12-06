---
sessionId: session-261206-102422-18gb
---

# Requirements

### Scope
Implement only Current 2.5’s configuration storage and authoring slice: at most one family-targeted set per organization and family; remove family applicability modes and lists; add family-only-start and type-uses-family flags, both defaulting to `true`.

Flags are authored on drafts and become effective only when published. Supervisors remain restricted to their organization; administrators retain authorized cross-organization management.

### Boundary
Published selection, job-start snapshot behavior and publication/start races remain follow-up work under Current 2.5. Draft preview, publication impact/warnings and library copying remain undecided under Current 2.5a. Proposed interim safeguard: fail closed on affected selection, preview and publication paths rather than apply obsolete rules; this temporarily makes affected job starts and publication unavailable. This is a proposed implementation boundary, not a product-owner policy decision.

# Technical Design

### Current implementation
`ConfigurationSet` targets a family or type and currently permits global sets. `ConfigurationVersion` stores applicability mode and type associations; `ConfigurationWriteService` copies and edits them, `ConfigurationVersionDao` filters on them, and `WorkflowSnapshotResolver` and publication checks depend on them. `ConfigurationWriteService.publish` requires the existing impact report. These mechanisms implement the previous model.

### Changes
- Use version-level booleans for the two flags so draft edits cannot mutate a published decision. New versions default to `true`; copied drafts retain their source values. Expose only the flag relevant to the set target and reject updates to published versions, wrong-target fields and stale revisions.
- Enforce uniqueness for organization-owned family sets with a PostgreSQL partial unique index on `(organization_id, device_family_id)`; retain global examples without treating them as organization fallbacks. Translate duplicate creation into a conflict and retain existing authorization and transaction conventions.
- Remove applicability columns, join table, entity associations, API endpoint and request/read fields. Adjust seed SQL and all references, including old resolver and impact dependencies, so the build does not depend on deleted storage. Gate affected entry points before any old resolution, impact computation or publication mutation; existing pinned-job execution remains available.
- Update the OpenAPI source and regenerate clients; expose draft flag reads and optimistic-lock-protected writes through existing resource/service/DAO layers. Do not edit generated sources. Update any consuming configuration views as needed, without implementing the larger editor.
- Record a linked subtask and evidence in `tasks.md`; leave Current 2.5 and 2.5a open.

### Files
- `app-server/src/main/resources/db/migration/V000__baseline.sql` and affected seed migrations; `domain/entity/ConfigurationSet.java`, `ConfigurationVersion.java`, and `domain/ApplicabilityModeType.java`.
- `repository/ConfigurationVersionDao.java`, `service/ConfigurationWriteService.java`, `ConfigurationReadService.java`, `WorkflowSnapshotResolver.java`, `PublishedAssignmentValidator.java` and affected publication-impact services.
- `resource/v1/ConfigurationVersionsResource.java`, relevant mappers, `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, frontend consumers and related tests.

### Architecture
```mermaid
graph LR
  UI[Authoring client] --> API[Configuration resources]
  API --> S[Authoring services]
  S --> DB[Configuration DAOs and PostgreSQL]
  Resolver[Selection and publication] --> Gate[Temporarily unavailable]
  Runtime[Pinned jobs] --> Snapshots[Existing snapshots]
```

### Risk
The temporary gate is an explicit availability regression; ensure no alternate selection or publication entry point bypasses it. Development databases are recreated at startup, so update existing migrations rather than adding a compatibility migration.

# Testing

### Validation
- Test same-family duplicates within an organization, concurrent duplicate creation against disposable PostgreSQL, and permitted sets across different families and organizations.
- Test both flag defaults, explicit false values, target validation, copied drafts, published immutability, optimistic conflicts and organization authorization through authoring and persistence layers.
- Verify removed applicability contract and seed migration chain, regenerated clients, backend WAR and frontend build.
- Verify affected selection, availability, preview and publication paths reject safely without writes; existing pinned jobs remain readable/executable. Keep tests for the future selection model tracked as follow-up rather than claiming completion.

# Delivery Steps

### ✓ Step 1: Implement versioned configuration storage
Family uniqueness and draft flags are persisted without applicability lists.

- Update baseline, affected seeds and JPA entities with the partial uniqueness constraint and version-level defaults.
- Remove obsolete applicability storage and adjust draft copying.
- Remove dependent backend references and apply fail-closed guards as needed to compile and verify storage; adjust affected tests and API dependencies as necessary.
- Verify schema, defaults, uniqueness and concurrent inserts using focused persistence and PostgreSQL tests.

### ✓ Step 2: Expose authorized draft authoring
Authorized clients can read and modify the relevant draft flag with revision protection.

- Update configuration services, resources, mappers and OpenAPI contracts; remove applicability authoring and regenerate clients.
- Preserve role and organization enforcement, reject wrong-target and published edits, and handle stale revisions and duplicate sets.
- Update affected frontend consumers and exercise authoring success and failure cases.

### ✓ Step 3: Guard obsolete selection paths
Old selection and publication behavior cannot silently operate against the new storage.

- Remove obsolete applicability references and fail affected selection, availability, preview and publication paths closed without modifying pinned jobs.
- Verify safe failures, pinned-job regression behavior and backend and frontend builds.
- Add a linked checklist subtask with evidence, retaining the remaining Current 2.5 and 2.5a work as open.