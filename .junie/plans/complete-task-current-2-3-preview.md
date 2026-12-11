---
sessionId: session-261210-215256-x4jv
---

# Requirements

### Overview & Goals
Task **Current 2.4** ("Family configuration authoring") in `tasks.md` corresponds to **[DP 2.3]**, **[DP 5.4]**, **[US-11.2]**, and **[US-11.4]**. Under the revised layered configuration model defined in **Functional Requirements §17.4**, an organization may author at most one configuration set per device family as a shared base. A type configuration may inherit from its organization's family configuration (with section `MERGE` or `REPLACE` overrides) or work alone.

The goal of this task is to provide complete, authorized end-to-end support for organization-local family configuration authoring, draft settings management, draft editing, and manual publication review in the application, ensuring supervisors can manage shared family workflows seamlessly alongside type configurations.

### Current Status & Verification
In `tasks.md`, task **Current 2.4** is currently unchecked `[ ]`.

A detailed verification of the codebase reveals that the backend foundations are already implemented, tested, and active:
1. **Database & Entity Layer:**
   - `ConfigurationSet` supports both `deviceTypeId` and `deviceFamilyId`.
   - Single family set uniqueness constraint is enforced in PostgreSQL (`V000__baseline.sql`): `UNIQUE (organization_id, device_family_id)` and `UNIQUE (device_family_id) WHERE scope_type = 'GLOBAL'`.
   - `ConfigurationVersion` contains versioned draft flags: `familyOnlyStart` (default `true` on family versions) and `typeUsesFamily` (default `true` on type versions).
2. **Backend REST & Business Services:**
   - `ConfigurationWriteService.createConfigurationSet(...)` creates family configuration sets, rejecting invalid scopes or duplicate family sets per organization.
   - `ConfigurationVersionsResource.updateConfigurationVersionSettings(...)` implements `PATCH /configuration-versions/{versionId}/settings` to update `familyOnlyStart` or `typeUsesFamily` with optimistic locking (`recordVersion`).
   - `PublicationImpactService.calculate(versionId)` calculates the publication impact report for family draft versions by identifying all affected device types belonging to the family within the organization, comparing before/after effective workflows, and computing availability and prospective gaps.
   - `ConfigurationWriteService.publish(...)` verifies report fingerprints and confirmation of newly unavailable types before atomically activating the published version.
3. **Subtasks Status in `tasks.md`:**
   - `Current 2.4a` (*Version family applicability*): Marked `[x]`; historical applicability lists were replaced by the single-family-set model.
   - `Current 2.4b` (*Prevent ambiguous family fallback*): Marked `[ ]`; superseded by the single family set per organization constraint.
   - `Current 2.4c` (*Publication impact and preview conflicts*): Marked `[x]`; backend impact reporting and conflict detection verified against PostgreSQL.
   - `Current 2.4d` (*Optional guided type move*): Marked `[ ]`; superseded because there are no multiple family sets to move between.
   - `Current 2.5b`, `2.5c`, `2.5d`: Marked `[x]`; storage, published selection, and transactional publication verified.

### Gap Analysis: What Remains to Be Done
Despite the backend capabilities, **Current 2.4 remains incomplete because the React frontend lacks the interface for supervisors to author and manage family configurations**:
1. **Configuration Sets Navigation & Browsing (`SetsPage.tsx` / `ConfigurationShell.tsx`):**
   - `SetsPage` only displays and searches `DeviceType`s. It does not provide an interface to browse, filter, or select `DeviceFamily` items.
   - Configuration set creation only sends `deviceTypeId`. There is no UI path to create a configuration set for a `deviceFamilyId`.
   - `ConfigurationShell` navigation only links to "Device types", omitting "Device families".
2. **Draft Version Settings Authoring (`familyOnlyStart` & `typeUsesFamily`):**
   - The backend `PATCH /configuration-versions/{versionId}/settings` endpoint is never called from the frontend.
   - `VersionsPage`, `VersionPage`, and `DraftEditor` do not display or allow authoring `familyOnlyStart` (for family configuration sets) or `typeUsesFamily` (for type configuration sets).
3. **Family Draft Editor Experience (`DraftEditor`):**
   - `DraftEditor` assumes `set.deviceTypeId` is present and attempts `deviceTypesService.getDeviceType(set.deviceTypeId!)`, which fails/returns empty for family sets.
   - Rule catalog filtering relies on `device.data?.deviceFamily?.id`, which is null for family sets; it must use `set.deviceFamilyId` directly.
   - Section override mode (`MERGE` vs `REPLACE`) is meaningless for family configurations (since family configurations are base layers, not overrides). The override mode selector should be hidden or locked for family sets.
4. **End-to-End Publication Flow Verification:**
   - Supervisors must be able to view family publication impact reports (showing affected device types in the family, availability changes, and gap warnings) and publish family drafts directly in the UI.
5. **Task Tracking & Test Coverage:**
   - Frontend unit/integration tests must cover family set creation, family draft version settings updates (`familyOnlyStart`), and family draft editing.
   - Reconcile `tasks.md` to mark `Current 2.4` completed `[x]`, clarify that `Current 2.4b` and `Current 2.4d` are superseded by the single-family-set model, and record complete verification evidence.

### Scope
- **In Scope:**
  - Frontend UI in `ConfigurationPages.tsx` (or dedicated components) to browse device families, list family configuration sets, and create new organization-local or global family configuration sets.
  - Controls in `VersionsPage`, `VersionPage`, and `DraftEditor` to view and toggle `familyOnlyStart` (for family configurations) and `typeUsesFamily` (for type configurations).
  - Updating `DraftEditor` to support family sets (loading family details, filtering family rules, hiding unnecessary section override modes).
  - Frontend API service method in `configurations.service.ts` for `updateConfigurationVersionSettings`.
  - Frontend Vitest tests in `ConfigurationPages.test.tsx` for family set authoring and version settings.
  - Localization keys in `translation.json` (English and Dutch).
  - Updating `tasks.md` with verification evidence.
- **Out of Scope:**
  - Multiple family sets per organization (strictly prohibited by §17.4 and DB schema).
  - In-application configuration approval workflows (`[US-11.5]`) and scheduled activation (deferred beyond MVP).
  - Site-specific configuration layers (future enhancement).

### User Stories
- **As a supervisor**, I want to browse and create configuration sets for device families in my organization, **so that** I can establish shared baseline workflows for all device types within a family.
- **As a supervisor**, I want to configure whether a family configuration permits starting a job without a type configuration (`familyOnlyStart`), and whether a type configuration inherits from its family (`typeUsesFamily`), **so that** I have full control over workflow composition.
- **As a supervisor**, I want to review publication impact across all affected device types before publishing a family configuration, **so that** I do not inadvertently break active device type workflows.

# Technical Design

### Current Implementation
- **Backend Model & REST API:**
  - `ConfigurationSet`: Contains `deviceType` (`DeviceType`) and `deviceFamily` (`DeviceFamily`). Uniqueness enforced by PostgreSQL.
  - `ConfigurationVersion`: Contains `familyOnlyStart` (boolean) and `typeUsesFamily` (boolean).
  - `ConfigurationSetsResource`: `POST /configuration-sets` accepts `ConfigurationSetCreate` with `deviceFamilyId` or `deviceTypeId`.
  - `ConfigurationVersionsResource`: `PATCH /configuration-versions/{versionId}/settings` accepts `UpdateVersionSettingsRequest` (`familyOnlyStart`, `typeUsesFamily`, `recordVersion`).
  - `PublicationImpactService`: Calculates impact across all `DeviceType`s where `type.deviceFamily == set.deviceFamily`.
- **Frontend State:**
  - `configurations.service.ts`: Exports `configurationSets`, `configurationVersions`, `publicationImpact`, `publishVersion`.
  - `SetsPage`: Only renders device types table and creates type sets.
  - `DraftEditor`: Loads `deviceTypesService.getDeviceType(set.deviceTypeId!)` and expects `deviceTypeId`.

### Key Decisions
1. **Unified Configuration Sets View with Family/Type Segmented Selector:**
   - *Chosen Approach:* Enhance `/configurations` (`SetsPage`) with a segmented view control or tabs allowing the supervisor to toggle between "Device Types" and "Device Families".
   - *Rationale:* Keeps configuration set management unified in one intuitive workspace while reusing the search, scope, organization filtering, and set listing layout.
2. **First-Class Version Settings Management:**
   - *Chosen Approach:* Expose a dedicated settings card in `VersionPage` and `DraftEditor` (or draft creation in `VersionsPage`):
     - For family sets: Checkbox for `familyOnlyStart` ("Allow starting jobs with family configuration only", default `true`).
     - For type sets: Checkbox for `typeUsesFamily` ("Inherit rules from device family configuration", default `true`).
     - Wire changes to `appServerApi.configurationVersions.updateConfigurationVersionSettings(...)` with optimistic `recordVersion` handling.
   - *Rationale:* Directly satisfies [US-11.3] and §17.4 requirements with minimal cognitive overhead.
3. **Adaptive `DraftEditor` for Base Family Layers:**
   - *Chosen Approach:* When `set.deviceFamilyId != null`, load the family metadata via `deviceFamiliesService.getDeviceFamily(set.deviceFamilyId)`, filter rules by `item.deviceFamilyId === set.deviceFamilyId || item.global`, and omit the section override mode selector (`MERGE` vs `REPLACE`) since family sections are base definitions, not overrides.
   - *Rationale:* Prevents runtime errors when `set.deviceTypeId` is missing and eliminates confusing override selectors on base layers.

### Proposed Changes

#### 1. Frontend Configuration Service (`configurations.service.ts`)
- Add helper function:
  ```typescript
  export async function updateVersionSettings(versionId: number, request: UpdateVersionSettingsRequest) {
    return (await configurationVersions.updateConfigurationVersionSettings(versionId, request)).data;
  }
  ```

#### 2. React Components (`ConfigurationPages.tsx`, `ConfigurationShell.tsx`)
- **`ConfigurationShell.tsx`:**
  - Update navigation labels or add clear tabs for `Device types` and `Device families`.
- **`SetsPage` (`ConfigurationPages.tsx`):**
  - Add view state: `'TYPES' | 'FAMILIES'`.
  - When in `'FAMILIES'` mode:
    - Load device families via `deviceFamiliesService.searchDeviceFamilies()`.
    - Render family list (with name, code/description).
    - When a family is selected, filter `sets.data?.filter(s => s.deviceFamilyId === Number(selectedFamily))`.
    - Allow creating a family configuration set (`deviceFamilyId: Number(selectedFamily)`).
    - Enforce single family set rule: if an organization set already exists for that family, disable creation with an explanatory message.
- **`VersionsPage` & `VersionPage` (`ConfigurationPages.tsx`):**
  - Display whether the set is a Family or Type configuration set (with family/type name badge).
  - Display current `familyOnlyStart` (for family sets) or `typeUsesFamily` (for type sets).
- **`DraftEditor` (`ConfigurationPages.tsx`):**
  - Check `set.deviceFamilyId`:
    - If set has `deviceFamilyId`, load family details via `deviceFamiliesService.getDeviceFamily(...)` instead of calling `getDeviceType`.
    - Filter rule catalog by matching `deviceFamilyId` or `global`.
    - Hide section `OverrideMode` (`MERGE`/`REPLACE`) dropdown for family configurations, or display it as "Base Section" (since override mode only applies to type overrides).
  - Add version settings section to inspect and toggle `familyOnlyStart` (family versions) or `typeUsesFamily` (type versions) with instant save via `updateVersionSettings`.

#### 3. Localization Bundles (`translation.json`)
- Add English and Dutch translation keys for:
  - `configuration.deviceFamilies`, `configuration.selectFamily`, `configuration.emptyFamilies`.
  - `configuration.familyOnlyStart`, `configuration.familyOnlyStartDesc`.
  - `configuration.typeUsesFamily`, `configuration.typeUsesFamilyDesc`.
  - `configuration.familySetExists`, `configuration.baseSection`.

### Architecture Diagram
```mermaid
graph TD
    Supervisor[Supervisor / Admin UI] -->|1. Select View: Type vs Family| SetsPage[SetsPage]
    SetsPage -->|2a. Create Type Set| SetService[ConfigurationSetsResource]
    SetsPage -->|2b. Create Family Set| SetService
    SetService -->|3. Enforce Unique Family Set| DB[(PostgreSQL ConfigurationSet)]

    SetsPage -->|4. Navigate to Versions| VersionsPage[VersionsPage]
    VersionsPage -->|5. Create Draft & Set Settings| DraftEditor[DraftEditor]
    DraftEditor -->|6. updateVersionSettings familyOnlyStart / typeUsesFamily| VersionResource[ConfigurationVersionsResource]
    DraftEditor -->|7. Author Base Sections & Rules| SectionResource[ConfigurationSectionsResource]

    VersionsPage -->|8. Request Publication Impact| ImpactService[PublicationImpactService]
    ImpactService -->|9. Check All Types in Family| Resolver[WorkflowSnapshotResolver]
    VersionsPage -->|10. Confirm Gaps & Publish| VersionResource
```

### Risks & Mitigations
- **Risk:** Concurrency race when publishing a family configuration affecting multiple device types.
  - *Mitigation:* `PublicationImpactService` fingerprints prospective impact under `lockPublicationGate()`. If any type or family configuration changes between review and publication, the backend rejects with `STALE_REPORT`, prompting an automatic review refresh.
- **Risk:** Creating duplicate family configuration sets for an organization.
  - *Mitigation:* Enforced at DB level with unique constraints, validated in `ConfigurationWriteService`, and proactively guarded in the UI by disabling creation when an organization family set exists.

# Testing

### Validation Approach
1. **Frontend Vitest Tests:**
   - Test family set listing and creation in `SetsPage`.
   - Test `familyOnlyStart` and `typeUsesFamily` toggles and persistence in `DraftEditor` / `VersionPage`.
   - Test rule catalog filtering for family sets.
   - Test family publication review report display and publication confirmation.
2. **Backend Regression Verification:**
   - Execute `:app-server:test` covering `ConfigurationAuthoringPostgresTest`, `ConfigurationSetPostgresTest`, `PublicationImpactServiceTest`, and `WorkflowSnapshotResolverTest`.
3. **Full Build & Quality Checks:**
   - Execute `:app-frontend:npmTest`, `:app-frontend:npmBuild`, `:app-server:war`, and root code quality checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain`).

### Key Scenarios
1. **Create and Manage Family Configuration Set:**
   - Navigate to Configuration workspace -> switch to Device Families.
   - Select a device family without an existing configuration set.
   - Create organization family set -> verify created set appears in list.
   - Attempt to create a second set for the same family -> verify blocked/rejected.
2. **Draft Authoring and Version Settings:**
   - Create a draft version in the family configuration set.
   - Open `DraftEditor` -> verify family details load properly without `deviceTypeId`.
   - Toggle `familyOnlyStart` -> verify `updateConfigurationVersionSettings` call succeeds.
   - Add sections and rules -> verify section override mode is disabled or hidden.
3. **Family Publication Impact Review:**
   - Click Review Publication on a family draft.
   - Verify impact report displays all affected device types in the family.
   - If newly unavailable types exist, require gap confirmation checkbox.
   - Publish version -> verify status updates to `PUBLISHED`.
4. **Type Configuration with `typeUsesFamily`:**
   - Open a type configuration draft -> verify `typeUsesFamily` checkbox is available.
   - Toggle `typeUsesFamily` to false (standalone type) or true (inheriting from family).

# Delivery Steps

### ✓ Step 1: Implement family configuration set authoring and navigation in React UI
The React frontend allows supervisors to switch between device types and device families, browse existing family sets, and create organization-local or global family configuration sets with duplicate protection.

- Add helper API call in `configurations.service.ts` for `updateVersionSettings`.
- Update `SetsPage` in `ConfigurationPages.tsx` with a view mode selector (`Device Types` vs `Device Families`).
- In family mode, fetch device families via `deviceFamiliesService.searchDeviceFamilies()`, list existing sets for the selected family, and provide a creation form for family sets (`deviceFamilyId`).
- Guard against duplicate family sets per organization in the UI.
- Update `ConfigurationShell.tsx` and navigation breadcrumbs for seamless family switching.
- Add translation strings in `app-frontend/public/locales/en/translation.json` and `nl/translation.json`.

### ✓ Step 2: Implement version settings authoring and family draft editing in DraftEditor
Supervisors can view and edit `familyOnlyStart` on family versions, `typeUsesFamily` on type versions, and author family draft sections and rules without device-type errors.

- Update `DraftEditor` and `VersionPage` in `ConfigurationPages.tsx` to display and edit `familyOnlyStart` (for family sets) and `typeUsesFamily` (for type sets) with optimistic locking.
- Adapt `DraftEditor` to load `deviceFamiliesService.getDeviceFamily` when editing family configurations, preventing errors from null `deviceTypeId`.
- Update rule catalog filtering in `DraftEditor` to match `set.deviceFamilyId` directly.
- Hide or adapt section override modes (`MERGE` vs `REPLACE`) for family configurations since family sections serve as base definitions.
- Ensure `PublicationReview` works cleanly when publishing family versions from the UI.

### ✓ Step 3: Frontend test suite expansion, regression verification, and task list reconciliation
Comprehensive unit tests cover family configuration authoring and version settings in the frontend, full backend and frontend regression suites pass, and tasks.md is reconciled.

- Add frontend component and workflow tests in `ConfigurationPages.test.tsx` verifying family set creation, duplicate prevention, `familyOnlyStart` toggle, family draft editing, and family publication review.
- Execute frontend test suite (`:app-frontend:npmTest`), backend PostgreSQL tests (`:app-server:test`), WAR build, and quality checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain`).
- Update `tasks.md` to check off `Current 2.4`, record detailed verification evidence, and clarify that superseded subtasks `Current 2.4b` and `Current 2.4d` are fulfilled by the single-family-set model.