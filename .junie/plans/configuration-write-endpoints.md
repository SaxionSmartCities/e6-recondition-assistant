---
sessionId: session-261122-211024-1kw2
---

# Requirements

### Scope
- Add create/update APIs for configuration sets, draft sections, and rules, plus draft-version creation and ordered rule links.
- Sections can be changed only in `DRAFT` versions. Rule edits must not change production configurations: create a clone and repoint links in the current draft.
- Proposed defaults pending confirmation: individual resource endpoints; clone and repoint all matching links in the current draft, leaving all other versions untouched. Editing a shared rule never mutates its original.
- Draft creation supports an empty draft or copying sections and links from a version of the same set. Publishing, approval, deletion and frontend changes are out of scope.
- Protect write operations: restrict global changes to system administrators and organization changes to system administrators or active users with a supervisor role from their security identity in that organization; deny access by default.
- Apply schema changes using automated migrations rather than manual deployment steps.

# Technical Design

### Existing architecture
`ConfigurationService` resolves and caches effective published configurations; `DeviceTypesResource` implements generated OpenAPI interfaces. `ConfigurationVersionDao` extends `AbstractDao`. `ConfigurationSection` belongs to a version, and `ConfigSectionRule` links reusable `Rule` entities with per-link ordering. Rule, section and version use `@Version`; `ConfigurationSet` does not.

### Contracts
Extend `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and regenerate interfaces and models through the existing build:
- `POST /configuration-sets`, `PUT /configuration-sets/{setId}`: create a set or update its display name; keep device type, organization and scope immutable after creation to avoid changing published resolution.
- `POST /configuration-sets/{setId}/versions`: create a draft with an optional same-set source version; assign a unique version number transactionally and copy sections and links if requested.
- `POST /configuration-versions/{versionId}/sections`, `PUT /configuration-versions/{versionId}/sections/{sectionId}`: create/update section fields and replace its ordered rule references, validating ownership and duplicate links.
- `POST /configuration-versions/{versionId}/rules`: create a rule for a draft; `PUT /configuration-versions/{versionId}/rules/{ruleId}`: clone and edit a referenced rule, repointing all its links in that draft and returning the new ID. Link creation is explicit through section updates; shared rules can be linked to multiple sections.
- Return `201` with IDs for creates, `200` for updates, `400` for invalid input, `403` for forbidden writes, `404` for missing references, and `409` for lifecycle, uniqueness or concurrency conflicts. Require record-version tokens for section and rule changes; protect set updates with a new optimistic-lock version and migration. Serialize draft edits using a lock on the version so link replacement, cloning and lifecycle checks cannot race.

### Implementation
Add generated-interface implementations under `resource/v1`, request validation and mapping under `mapping`, and transactional write methods in `ConfigurationService` or a dedicated configuration write service. Add `ConfigurationSetDao`, `ConfigurationSectionDao`, `RuleDao` and `ConfigSectionRuleDao` following `ConfigurationVersionDao`/`AbstractDao`; extend the version DAO for draft locking and numbering. Resolve referenced entities and validate scope, tenant ownership, section definitions, duplicate rule IDs, and parent-child relationships before persistence. Copy rule fields and metadata without sharing mutable objects; retain `ruleKey`, assign a new ID, and preserve each link's `sortOrder`. Verify schema uniqueness permits rule clones and add a migration if required. Updates to set identity are prohibited and published rule data never changes, so cached production payloads remain valid.

```mermaid
graph LR
Client --> Resource --> WriteService
WriteService --> DAOs --> Database
WriteService --> DraftClone
```

### Risks
Check database constraints and existing role/identity conventions before implementing authorization and clone persistence; reject unsupported scope combinations rather than assuming site support. Draft creation and edits must be atomic, including rollback on conflicts.

# Testing

### Validation
- Add service and resource tests for creates, updates, validation, authorization, missing references and expected HTTP statuses.
- Verify draft-only enforcement, same-set source copying, ordering, duplicate links and rule reuse across sections.
- Verify cloning preserves the published rule and other versions, moves all matching links in the target draft, returns the clone ID and rolls back on failure.
- Test stale versions, concurrent draft edits and version-number conflicts against the persistence layer, including migration and clone uniqueness constraints.
- Run relevant server tests and applicable Gradle quality checks; maintain `tasks.md` entries linked to existing user stories and plan items.

# Delivery Steps

### ✓ Step 1: Create and update configuration sets
Authorized clients can create sets and update their display names safely.
- Extend the OpenAPI contract and implement generated-resource delegation and mapping.
- Add `ConfigurationSetDao` and transactional service methods with scope and ownership checks.
- Add optimistic locking and any required migration; test validation, authorization and conflicts.

### ✓ Step 2: Create draft configuration versions
Clients can create an empty draft or copy a same-set version into a new draft.
- Extend `ConfigurationVersionDao` and the write service for locked, unique version numbering.
- Copy section and rule-link records transactionally without altering the source.
- Test draft creation, copying, isolation and concurrent numbering.

### ✓ Step 3: Manage draft sections and rule links
Draft sections can be created or updated with ordered reusable rule references.
- Add section and link DAOs, OpenAPI operations, mappings and transactional validation.
- Enforce parent ownership, draft state, duplicate prevention and optimistic concurrency.
- Test ordering, reuse, invalid references, authorization and non-draft rejection.

### ✓ Step 4: Create and safely edit draft rules
Draft rules can be created and edited without changing rules used by production.
- Add rule DAO and draft-scoped API and service operations.
- Clone edited rules and atomically repoint all links within the current draft, preserving link order and returning the new ID.
- Verify schema constraints and add a migration if needed; test cloning, isolation, races and rollback.
- Update linked `tasks.md` checklist entries and run relevant server quality checks.