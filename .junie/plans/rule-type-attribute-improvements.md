# Implementation Plan: Rule Type Attribute Alignment and Fail-Fast Validation

## Overview
This plan implements the improvements identified during the investigation of `RuleType.java` and rule attribute usages across `SAFETY_GATE`, `INSPECTION_POINT`, and `APPROVED_ACTION`. It establishes clear domain boundaries per rule type, prevents invalid combinations at authoring time, exposes risk characteristic association for safety gates, cleans up redundant attributes, and aligns frontend authoring controls.

---

## Improvements & Scope

### 1. Fail-Fast Validation in `ConfigurationWriteService`
Enforce rule attribute integrity rules in `createRule` and `updateRule` matching `WorkflowConfigValidator`:
- **`SAFETY_GATE`**:
  - `hazardousAnswer` is mandatory (`YES` or `NO`); throw `BadRequestException` if omitted.
  - `fixable` and `correctiveAction` are strictly forbidden; throw `BadRequestException` if provided.
  - `photoRequired` is strictly forbidden; throw `BadRequestException` if set to true.
  - `safetyRelated` is automatically set to `true`.
  - `riskCharacteristicId` is permitted and validated against existing `RiskCharacteristic` entities.
- **`INSPECTION_POINT`**:
  - `hazardousAnswer`, `safetyPriority`, and `scrapOnFailure` are strictly forbidden; throw `BadRequestException` if provided.
  - `riskCharacteristicId` is strictly forbidden; throw `BadRequestException` if provided.
  - `correctiveAction` is only permitted if `fixable == true`; throw `BadRequestException` otherwise.
  - `safetyRelated` is automatically set to `false`.
  - `photoRequired` is permitted (default `false`).
- **`APPROVED_ACTION`**:
  - `hazardousAnswer`, `safetyPriority`, and `scrapOnFailure` are strictly forbidden.
  - `fixable` and `correctiveAction` are strictly forbidden.
  - `photoRequired` is strictly forbidden.
  - `riskCharacteristicId` is strictly forbidden.
  - `safetyRelated` is automatically set to `false`.

### 2. Expose `riskCharacteristic` in REST API and Data Mappings
- **OpenAPI (`reconditioner-api-v1.yaml`)**:
  - `CreateRuleRequest`: Add optional `riskCharacteristicId` (`integer`, `int64`, nullable).
  - `UpdateRuleRequest`: Add optional `riskCharacteristicId` (`integer`, `int64`, nullable) and `resetRiskCharacteristic` (`boolean`).
  - `ConfigurationRuleRead`: Add `riskCharacteristicId` (`integer`, `int64`, nullable).
- **Backend Services**:
  - In `ConfigurationWriteService`: Inject `RiskCharacteristicDao`, validate existence, and attach or clear `RiskCharacteristic` on `Rule`.
  - In `ConfigurationReadService.mapRule`: Expose `rule.getRiskCharacteristic().getId()`.

### 3. Retire and Reconcile Redundant Fields
- **`safetyRelated`**:
  - Automatically derived from `rule.getRuleType() == RuleType.SAFETY_GATE` in backend persistence and updates.
  - Removed from manual user toggling in the frontend draft editor modal.
- **`lockJobOnUnacceptableOutcome` & `lockedOutcomeMessage`**:
  - Superseded by the workflow model (escalations and terminal states are governed by safety gates or section cutoffs; guidance messages are handled via section/version `statusInstructions`).
  - Kept in API and database for schema compatibility, but removed from frontend rule authoring forms. Defaulted to `false` and `null`.

### 4. Dynamic UI Controls in `ConfigurationPages.tsx` & `RulesPage.tsx`
- **Dynamic Form Visibility**:
  - In `DraftEditor` rule modal:
    - When `SAFETY_GATE`: Display only `ruleKey`, `displayName`, `description`, `family`, `riskCharacteristicId`, `hazardousAnswer`, `safetyPriority`, `scrapOnFailure`, and `handlingInstructions`. Hide `fixable`, `correctiveAction`, `photoRequired`, `safetyRelated`, and `lockJobOnUnacceptableOutcome`.
    - When `INSPECTION_POINT`: Display only `ruleKey`, `displayName`, `description`, `family`, `photoRequired`, `fixable`, and (when fixable) `correctiveAction`. Hide all safety-specific fields.
    - When `APPROVED_ACTION`: Display only `ruleKey`, `displayName`, `description`, and `family`. Hide all defect and safety fields.
  - Reset / clean up inapplicable fields when switching `ruleType` in the modal to avoid leaking invalid properties into the payload.
- **Risk Characteristic Selector**:
  - Fetch available risk characteristics from `appServerApi.riskCharacteristics.listRiskCharacteristics()` and provide a select dropdown for `SAFETY_GATE` rules.
- **Detail View in `RulesPage.tsx`**:
  - Show associated `riskCharacteristic` when present.

### 5. Architectural Evaluation of Polymorphic DTOs
- Evaluate polymorphic schemas (`discriminator: ruleType`) vs unified DTO with server-side discriminated validation.
- Retain the unified DTO approach for the MVP to maintain API backward compatibility and avoid complex Jackson polymorphic deserialization overhead in Jakarta EE, backed by complete compile-time type safety in the UI and fail-fast validation in `ConfigurationWriteService`.

---

## Delivery Status: Completed

### Step 1: OpenAPI Specification & Model Regeneration [Completed]
- Updated `app-server/src/main/api-spec/reconditioner-api-v1.yaml` with `riskCharacteristicId` on `CreateRuleRequest`, `UpdateRuleRequest`, and `ConfigurationRuleRead`.
- Added `resetRiskCharacteristic` on `UpdateRuleRequest`.
- Aligned `RiskCharacteristic` object schema properties (`id`, `code`, `characteristic`).
- Regenerated OpenAPI models for backend and frontend.

### Step 2: Backend Implementation & Fail-Fast Validation [Completed]
- Injected `RiskCharacteristicDao` into `ConfigurationWriteService`.
- Implemented `validateRuleAttributes` method enforcing attribute constraints per `RuleType` (`SAFETY_GATE`, `INSPECTION_POINT`, `APPROVED_ACTION`).
- Handled `riskCharacteristicId` and `resetRiskCharacteristic` in `createRule` and `updateRule`.
- Updated `ConfigurationReadService.mapRule` to return `riskCharacteristicId`.
- Added comprehensive test coverage in `ConfigurationWriteServiceTest`, `ConfigurationReadServiceTest`, `ConfigurationAuthoringPostgresTest`, and `DraftCopyPostgresTest`.

### Step 3: Frontend UI Alignment [Completed]
- In `ConfigurationPages.tsx`:
  - Dynamically rendered form controls based on selected `ruleType`.
  - Added risk characteristics loading hook and dropdown for `SAFETY_GATE` rules.
  - Constructed payloads in `saveRule` containing only valid attributes for the active `ruleType`.
  - Removed redundant manual checkboxes for `safetyRelated` and `lockJobOnUnacceptableOutcome`.
- In `RulesPage.tsx`:
  - Loaded risk characteristics and displayed associated name and code in rule detail view.
- Updated frontend tests in `ConfigurationPages.test.tsx`, `RulesPage.test.tsx`, and `configurations.service.test.ts`.

### Step 4: Verification & Task Tracking [Completed]
- Backend unit and PostgreSQL tests passed.
- Frontend test suite (all 370 tests) passed (`:app-frontend:npmTest`).
- Production builds (`:app-frontend:npmBuild`, `:app-server:war`) succeeded.
- Java quality check (`spotlessCheck`) succeeded.
- Marked task `Current 2.2c` as completed in `tasks.md`.
