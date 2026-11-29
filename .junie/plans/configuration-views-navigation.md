---
sessionId: session-261123-163744-1woz
---

# Requirements

### Overview
Provide a Configurations entry point with route-based Device types, Rules, and Effective configuration views. Use progressive drill-down, overview tables, master-detail panes and separate set/version pages.

### Behavior
- Browse device types and families, search and filter, select a type to inspect assigned sets, and navigate to set versions and version sections. Show scope, organization and version status without implying assignments are effective.
- Browse and filter the rule catalog and inspect rule details. Only show usage links where supported; edit rules through a dedicated draft editor.
- Resolve effective configuration by device type: administrators select an organization; supervisors see their own organization only. Clearly label context and show source information only when returned by the API.
- Support breadcrumbs, direct links, browser Back, URL-backed search/filter/selection state, mobile layouts, loading, empty and error states, and existing unsaved-edit warnings.
- Replace the existing inline version editing workflow with a dedicated draft editor for sections and rules, retaining supported creation and editing capabilities, conflict recovery and unsaved-change protection.
- Administrators see and may edit global and any organization's elements; supervisors see global and their own organization's elements, may edit only their own, and cannot edit global or other organizations' elements. Apply ownership to individual elements, not just their containing set; published versions remain read-only.
- Comparison and new rule-usage capabilities are out of scope.

# Technical Design

### Existing foundation
`ConfigurationPages.tsx` implements `SetsPage`, `VersionsPage` and `VersionPage`, including mutation and conflict handling; `App.tsx` defines their routes. `device-types.service.ts` and `device-families.service.ts` expose type/family queries; `configurations.service.ts` exposes configuration and rule clients. `ConfigurationReadService` and `ConfigurationAuthorization` enforce existing visibility. `DeviceTypesResource` currently resolves against the user's organization via `ConfigurationService`.

### Design and contracts
- Add a shared configurations shell with route navigation and reusable Mantine breadcrumbs, responsive master-detail layout, status/scope badges and request-state presentation. Use `Table`, `ScrollArea`, `Grid`, `Accordion` and `Drawer` as appropriate; retain keyboard-accessible links and controls.
- Keep `/configurations` as the device-type overview and retain existing `/configurations/sets/:setId` and `/configurations/versions/:versionId` links. Add `/configurations/rules` and `/configurations/effective`; use query parameters for filters, selected type and section, merging rather than replacing unrelated parameters. Derive breadcrumbs from loaded entities, not navigation history.
- Extend the existing OpenAPI effective endpoint with optional `organizationId`; absent means the caller's organization. A supplied ID is accepted only for an active administrator; supervisors cannot select another organization, including by manipulating the URL. Reject invalid or nonexistent organizations and anonymous or unauthorized callers explicitly; do not convert authorization failures to HTTP 500. Preserve existing behavior for authorized callers without a parameter and pass the resolved organization to the existing resolver.
- Add an administrator-only organization listing endpoint returning IDs and display names for a real selector; validate access on the server. Regenerate API clients using the project conventions. Enforce the stated role and ownership visibility policy server-side.
- Rule catalog uses existing filtered list API and a selected-rule detail pane; no invented rule detail or usage endpoint. Resolved values are displayed as returned, without inventing provenance or device-specific resolution.
- Make version detail an inspection page; add `/configurations/versions/:versionId/edit` for editable drafts. The Mantine editor offers a section navigator and focused section/rule forms, validation, ordered rule assignment and explicit save/cancel. Preserve draft creation/copy, set creation/rename, compatible rule selection and partial rule-creation/link retry; guard unsaved changes and reconcile 409 conflicts against reloaded records. Reuse shared layout and request-state components.
- Centralize UI capability checks using role, owning organization, scope and draft status; enforce identical rules independently in `ConfigurationAuthorization`, `ConfigurationReadService` and `ConfigurationWriteService`, including direct API calls. Distinguish organization ownership from the rule `global` applicability flag. A supervisor may reference a visible global rule in an owned draft but cannot edit the global rule itself. Preserve the existing copy-on-write behavior for authorized rule edits; do not silently treat global-rule editing as an organization-owned copy. Audit section definitions, linked rules, draft visibility and every create/update path for cross-organization leaks or privilege escalation.

### File Structure
- Update `app-frontend/src/App.tsx`, `src/components/layout/header/Header.tsx`, `src/pages/configurations/ConfigurationPages.tsx`, configuration/device-type services and localization resources; add configuration shell, dedicated draft editor, reusable components and rule/effective view files under `src/pages/configurations/`.
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, `resource/v1/device-typesResource.java`, `service/ConfigurationAuthorization.java`, `service/ConfigurationReadService.java`, `service/ConfigurationWriteService.java` and related organization resource and service code; regenerate clients when contracts change and update frontend and server tests.
- Update `tasks.md`, linking checklist entries to relevant user stories and plan items using existing conventions.

### Architecture
```mermaid
graph LR
  Header --> Configurations
  Configurations --> Types --> Set --> Version --> DraftEditor
  DraftEditor --> WriteAPI --> Authorization
  Configurations --> Rules --> CatalogAPI
  Configurations --> Effective --> EffectiveAPI
  EffectiveAPI --> Authorization
  EffectiveAPI --> Resolver
  Effective --> OrganizationAPI
```

# Testing

### Validation
- Extend `ConfigurationPages.test.tsx` and add frontend tests for responsive navigation, URL restoration, direct links, filters, empty/error states, catalog selection and effective view role behavior.
- Test administrator selection, supervisor own-organization access and cross-organization denial, anonymous and invalid requests, and unchanged omitted-parameter behavior at the server boundary; verify resolver receives the intended organization.
- Test administrator and supervisor read/write access across global, own-organization and other-organization sets, drafts, sections, definitions and rules, including direct API attempts and shared global rules linked into organization drafts. Verify rule applicability is not confused with ownership.
- Test the replacement editor's set/draft creation, section/rule editing and ordering, failed create/link retry, conflict recovery and unsaved-change protection on route and selection changes. Run relevant frontend checks and server tests/quality checks.

# Delivery Steps

### ✓ Step 1: Build configuration navigation and device overview
Users can navigate to a searchable device-type overview and inspect assigned sets.
- Add the shared route-based shell and header entry, URL-backed state, responsive master-detail components and reusable status and request-state presentation.
- Update `SetsPage` with family filtering, scope and organization information while preserving set creation and direct links.
- Add translations and focused navigation, filtering and empty/error tests.

### ✓ Step 2: Upgrade set and version drill-down
Users can traverse sets and inspect version sections without entering an editing form.
- Add data-derived breadcrumbs and version status tables to `VersionsPage`.
- Organize `VersionPage` as a responsive inspection view and link eligible drafts to the dedicated editor.
- Test deep links, back navigation, section selection and read-only views.

### ✓ Step 3: Enforce ownership across configuration operations
Administrators and supervisors can access and modify only the configuration elements permitted by their roles.
- Audit and update read and write authorization for sets, versions, sections, definitions and rules, distinguishing ownership from rule applicability.
- Allow authorized global references in organization drafts without allowing supervisors to edit global rules; retain copy-on-write and published-version protections.
- Test role and organization access at API boundaries, including direct requests and linked global rules.

### ✓ Step 4: Build the dedicated draft editor
Authorized users can edit drafts in a focused workspace with safe recovery from interrupted or conflicting changes.
- Implement the editor route, reusable section and rule forms, ordering and compatible rule selection using existing write APIs.
- Enable role-appropriate set and draft creation and rename; apply ownership checks to each editable element.
- Preserve validation, partial create/link retry, conflict reconciliation and unsaved-change warnings; test editing, permissions and failure recovery.

### ✓ Step 5: Add rule catalog view
Users can independently search and inspect visible configuration rules.
- Add the Rules route, filters and master-detail presentation using `rulesCatalog.listRules` and existing authorization.
- Display returned scope, family, organization and metadata without inventing usage links.
- Test filter behavior, selection and request states.

### ! Step 6: Enable organization-aware effective configuration
Administrators can inspect a selected organization's resolved configuration while supervisors are confined to their own.
- Extend the API and generated clients with administrator-only organization listing and optional authorized organization selection on effective resolution.
- Build the Effective configuration route with type and role-appropriate organization selection, context labels and resolved sections/rules.
- Test authorization, invalid inputs, compatibility and frontend rendering; run relevant quality checks and update the linked `tasks.md` checklist.
- Permit the service-worker container role to resolve configuration through the existing device-types endpoint using supplied organization and device-type IDs, using standard role checks and explicit service-identity handling without creating an application user or granting administrator access; preserve workflow replay compatibility and fail closed. Track immutable deduplicated configuration snapshots as future work.