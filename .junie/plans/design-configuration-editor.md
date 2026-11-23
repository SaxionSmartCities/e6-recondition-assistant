---
sessionId: session-261123-133649-12a6
---

# Requirements

### Goal
Implement an `app-frontend` experience for browsing and creating configuration sets, creating empty or copied versions, and creating and editing draft sections and rules.

### Scope
- Provide an authenticated, role-aware workspace with device type and scope selection, set and version navigation, draft editing, ordered rule assignment, and read-only views of non-drafts.
- Support rule metadata, rule applicability, section ordering, override mode, and required flags. Clearly explain that rule edits create a replacement rule.
- Preserve unsaved form input on errors and give actionable validation, authorization, missing-resource and conflict feedback.
- Publishing, approval, deletion and site-scope editing are out of scope unless supported separately; do not imply they exist.

# Technical Design

### Existing foundation
`app-frontend/src/App.tsx` provides routing; `pages/landing/LandingPage.tsx` has a configuration quick action; `services/api.ts` supplies the authenticated generated `DefaultApi`. Follow `services/device-types.service.ts` and existing Mantine/i18n patterns. `ConfigurationWriteService` restricts edits to drafts, validates organization, rule type and device family, copies rule revisions on update, and uses optimistic locking. `ConfigurationAuthorization` allows administrator writes and supervisors' own-organization writes; the server remains authoritative.

### Architecture trade-off
| Option | Benefits | Costs |
| --- | --- | --- |
| Version workspace **(recommended)** | One coherent section/rule hierarchy; re-fetch after each successful write keeps replacement IDs and lock tokens current. | More coordinated UI state and network reads. |
| Independent screens | Simpler isolated forms and routes. | More navigation and stale cross-entity data; harder to understand rule assignment. |
| Local draft buffer | Review multiple changes before saving. | Existing per-entity endpoints cannot atomically commit the buffer; partial failures and stale tokens complicate recovery. |

Use a version workspace with explicit per-entity saves, local form state and authoritative tree reloads; warn about unsaved edits before navigation or reload. Do not promise transactional multi-entity saves.

```mermaid
graph LR
Landing --> Sets
Sets --> Versions
Versions --> Workspace
Workspace --> Forms
Forms --> Service
Service --> API
API --> Server
Server --> Service
```

### Proposed design
- Sets page: search/select device type, browse visible sets, create a global or organization set as permitted, and rename using its record version. Organization selection must use an actually available authorized source, not a hard-coded list.
- Version page: list versions and create an empty draft or copy a version from the same set. Display state and make non-drafts read-only.
- Workspace: list ordered sections, edit one section at a time, select compatible rules and reorder them. Rule creation saves a rule first and then links it through a section save; make the two-step nature and potential orphan explicit. Rule edits require an existing version reference; re-fetch the version tree after successful writes because copy-on-write replaces IDs and changes section lock tokens.
- Forms validate inputs locally but defer authorization and applicability to the server. On `409`, preserve local values and offer reload/reconciliation rather than silently overwrite. On `400`, `403`, `404` and network failures show appropriate recoverable errors. Handle loading, empty and unsaved-change states accessibly.
- The current API lacks a discoverable section-definition catalog; propose an authorized read endpoint exposing key, display name, rule type and ownership, with global and relevant organization definitions. Extend the OpenAPI contract and generated client if implementing. Confirm rule catalog filtering and available organization/device-family data against actual endpoints before fixing selectors; avoid invented client-only catalogs. Approval/publish and definition authoring remain separate future work.

### File boundaries
- Add configuration pages/components and a typed configuration service under `app-frontend/src/pages/` and `app-frontend/src/services/`; wire routes and quick action in existing frontend files.
- Add localized strings in existing locale resources. If catalog support is implemented, extend `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and the existing server resource/read-service pattern, with generated client regeneration.
- Capture the agreed design in `docs/` and link any new checklist items in `tasks.md` to actual user stories and development-plan items.

# Testing

### Validation approach
Add frontend tests for role-dependent controls, form validation, empty/copy drafts, ordered rule linking, read-only versions, unsaved input, errors and conflict recovery. Verify rule replacement refreshes IDs and section record versions, and that a failed linking step is clearly surfaced. Add server/API tests for authorized definition visibility if the catalog is implemented. Run relevant frontend checks and server tests.

# Delivery Steps

### ✓ Step 1: Define configuration navigation and lifecycle
The design describes how users find sets and create or inspect versions.
- Document routes, role-aware actions, device and organization selection, set creation and renaming.
- Specify empty and copied drafts, read-only states, and unsupported lifecycle actions.
- Map designs to existing API contracts and identify selection-data gaps.

### ✓ Step 2: Design the version editing workspace
The design specifies section and rule editing and compares the viable architectures.
- Compare workspace, independent screens and buffered edits; document the recommended per-entity save approach.
- Specify validation, ordering, rule linking and copy-on-write refresh behavior.
- Describe error handling, unsaved input, optimistic conflicts and the section-definition catalog contract.

### ! Step 3: Implement and verify the editor
Implement the agreed design across frontend and any necessary authorized catalog support.
- Implement routes, services, components, localization, and necessary API contract and catalog support.
- Add and run relevant tests; update checklist items with valid user-story and development-plan links.
- Document the design and record publishing, deletion and site scope as separate future work.