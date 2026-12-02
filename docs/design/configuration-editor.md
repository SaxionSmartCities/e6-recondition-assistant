# Configuration editor

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

## Navigation and lifecycle

The authenticated landing-page configuration action opens `/configurations`. Search device types using the existing device type API, then filter the visible set list by the selected type. Each set links to `/configurations/sets/:setId`, whose versions link to `/configurations/versions/:versionId`. Preserve the selection in navigation and expose loading, empty and access-denied states.

`GET /configuration-sets` returns visible sets; it is not a device-type-filtered endpoint, so filter its response locally. In the target role model, administrators are system-wide superusers managing global and organization configuration; supervisors manage configuration only for their own organization and include Technician capabilities. Technicians review escalations in their own organization, and operators execute the basic workflow; neither role is granted configuration writes here. Operators and Technicians may browse authorized content. The server remains authoritative. Create with `POST /configuration-sets`; rename using `PUT /configuration-sets/{setId}` and the current `recordVersion`. Scope, device type and organization are immutable. Never invent organization options: an authorized organization source is required for administrator selection; use verified identity only when actually available for supervisors.

`GET /configuration-sets/{setId}/versions` lists visible versions. Create a draft using `POST` to the same path, either empty or copying a version from that set. Display state prominently; only drafts that the current user can write expose editing controls. Other versions are read-only. Global drafts are not visible to ordinary users. Publishing, approval, deletion and site-scope editing are separate future capabilities and must not be presented as working actions.

Device types and device families have search endpoints; the contract does not expose a section-definition catalog or an organization catalog. Rule selector filtering and identity organization data must be verified before wiring those selectors; do not assume arbitrary identifiers are authorized.

## Version workspace

| Architecture | Advantages | Costs |
| --- | --- | --- |
| Version workspace (chosen) | One ordered hierarchy; authoritative reload after each save handles changed IDs and lock tokens. | Coordinated form state and additional reads. |
| Independent screens | Isolated forms and simpler individual routes. | More navigation and stale cross-entity data. |
| Local draft buffer | Review multiple edits before saving. | Existing individual writes cannot guarantee atomic saves; partial failures complicate recovery. |

Show the version tree with ordered sections and an editor for one section at a time. Save each entity explicitly; no multi-entity transactional save is promised. A section form selects an authorized definition and edits its ordering, required flag, override mode and ordered rule links. Reordering controls must be keyboard accessible. Rule forms cover key, type, text, metadata and device-family applicability; validate required fields and JSON locally while the server validates ownership, types and applicability.

Rule creation and section linking are separate writes: explain that creation can succeed while linking fails, retain the returned rule ID, and offer retry without creating another rule. Editing an existing rule requires a version reference and creates a replacement revision; refresh the tree after success to pick up replacement rule IDs and section record versions. Never discard other dirty forms during a refresh without confirmation.

Preserve inputs on all failures. Explain `400` validation, `403` authorization, `404` missing resources and network failures with a retry path. For `409`, keep local values, fetch the latest server state only after confirmation, and let the user reconcile before retrying with a fresh token. Warn before navigation, browser unload or destructive reload while dirty; avoid claiming an unsaved change has been persisted.

Add an authenticated read-only section-definition catalog exposing key, display name, rule type and ownership. It must return global definitions and only definitions applicable to an authorized target organization, with server-side authorization; extend the OpenAPI contract and regenerate clients. A rule catalog must similarly respect server visibility and type/family applicability; do not fabricate selector data. Publishing, approval, definition authoring and deletion remain outside this editor.

## Implementation and verification

Place routed pages and editor components in `app-frontend/src/pages/`, a typed API facade in `app-frontend/src/services/`, and translated messages in the existing locale resources. Route the landing quick action through `App.tsx`. The catalog belongs in the server configuration read service and resource, with its contract in `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and generated clients kept in sync.

Test role-aware controls, device and organization selection, validation, empty and copied drafts, ordered links, read-only versions and unsaved navigation. Exercise `400`, `403`, `404`, `409` and network failures, including preservation and reconciliation of dirty fields. Verify copy-on-write refreshes rule IDs and section record versions, and a failed second-step link preserves the created rule for retry. Server tests must cover global and organization definition visibility, cross-organization denial and unauthenticated access. Run frontend checks and targeted server tests when implementing.

## Current implementation limitations

The current UI restricts writes to administrators: organization and supervisor writes need a verified numeric organization source. Existing-rule selection excludes family-specific rules; family applicability entry is currently an ID rather than a searchable selector. Conflict review requires manual reconciliation, and a rule awaiting linking is retained only while the editor remains open. Additional tests are needed for rename conflicts, rule editing and full authorization and navigation scenarios. The design above describes the intended complete experience, not a claim that these capabilities are finished.