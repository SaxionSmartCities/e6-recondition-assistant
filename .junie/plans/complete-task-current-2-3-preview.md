---
sessionId: session-261210-215256-x4jv
---

# Requirements

### Overview & Goals
Task **Current 6.3f** ("Gap and post-MVP scope tracking") in `tasks.md` corresponds to **[DP 6.5]** and **[DP 7.1]** in `development-plan.md` and supports user stories **[US-2.3]**, **[US-3.2]**, **[US-6.4]**, **[US-9.1]**, **[US-10.1]**, and **[US-11.5]**. The purpose of this task is to track, audit, and verify all non-blocking deployment checks and explicitly document the agreed post-MVP deferred scope according to product-owner decisions, establishing official MVP release readiness.

With the recent completion and verification of:
1. Deployed WildFly container restart retention verification under Current 5.2c (`restart-retention-test.cjs`),
2. Frontend draft configuration authoring for mixed rule types, weights, cutoffs, and status instructions under Current 5.3 / 5.3a / 5.3b (`ConfigurationPages.tsx`, `RulesPage.tsx`),
3. Isolated full-workflow preview simulation for repair, evidence resolution, and safety handling instructions under Current 2.3 / 2.3a (`WorkflowPreviewReplay.java`, `WorkflowPreviewPage.tsx`), and
4. Comprehensive reconciliation of all deferred features in `docs/requirements/User_Stories.md` and the Product-owner Decision Register,

all non-blocking deployment and authoring items tracked under Current 6.3f are now complete. Task Current 6.3f can be formally reconciled, verified, and checked off `[x]`, concluding Iteration 6 and achieving full MVP release verification.

### Current Status
In `tasks.md`:
- All Must-have user stories (`US-1.1`, `US-1.2`, `US-2.1`, `US-2.2`, `US-3.1`, `US-4.1`, `US-4.2`, `US-5.1`, `US-5.2`, `US-6.1`, `US-6.2`, `US-7.1`, `US-8.1`, `US-8.2`, `US-10.2`, `US-10.3`, `US-11.2`, `US-11.3`, `US-11.4`) and supporting stories (`US-8.3`, `US-9.2`, `US-11.1`) are fully implemented and verified.
- All tasks in Iterations 1 through 5 and subtasks `Current 6.1`–`Current 6.3e` are marked completed `[x]`.
- Task `Current 6.3f` is currently marked unchecked `[ ]`, tracking four specific items:
  1. *Deployed WildFly restart retention verification:* Verified via `restart-retention-test.cjs` with 100% schema and operational data retention across container restarts.
  2. *Frontend draft configuration authoring UI:* Implemented and verified in `ConfigurationPages.test.tsx` and `RulesPage.test.tsx`.
  3. *Isolated full-workflow preview simulation:* Implemented and verified in `WorkflowPreviewReplayTest.java`, `WorkflowPreviewServicePostgresTest.java`, and `WorkflowPreviewPage.test.tsx`.
  4. *Agreed deferred features:* Reconciled in Decision Register (items 1–7), `User_Stories.md`, and mapped to Iteration 7 (`Current 7.1`).

### Scope
- **In Scope:**
  - Audit and validate the completion of all four items tracked under Current 6.3f against concrete test suites and documentation.
  - Reconcile `tasks.md` to mark `Current 6.3f` as completed `[x]`, record full verification evidence, and mark Iteration 6 as 100% complete.
  - Run full regression test suites across backend (`:app-server:test`) and frontend (`:app-frontend:npmTest`).
  - Run production builds (`:app-frontend:npmBuild`, `:app-server:war`) and root code quality checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain qualityCheck`).
- **Out of Scope:**
  - Implementing post-MVP deferred features (automatic eligibility decision tree, adaptive risk profiling, dedicated finishing checklists, automated repeat testing comparison, in-application approval workflows, and automatic classification grading), which remain deferred to Iteration 7 (`Current 7.1`).
  - Modifying existing production database schema or business logic (all Must-have MVP requirements are already complete and verified).

### User Stories
- **Must-Have MVP Scope (Verified Complete):**
  - `US-1.1` & `US-1.2`: Central OIDC authentication, RBAC role mapping, tenant isolation, and administrator cross-organization read-only inspection.
  - `US-2.1` & `US-3.1`: Scanned/manual intake, device type selection, and atomic job creation with pinned immutable snapshots.
  - `US-2.2`, `US-5.2`, `US-9.2`, `US-11.1`: Multi-point evidence requirements (intake, defect, final disposition), authorized waivers, traceable corrections, and indefinite audit retention across resets and container restarts.
  - `US-4.1` & `US-4.2`: Observation-only safety screening, hazardous answer mapping to `FAIL`, direct `scrapOnFailure` hard-stops, and accessible physical handling instructions.
  - `US-5.1`, `US-6.1`, `US-7.1`: Step-by-step visual inspection, basic functional testing, and guided corrective actions mapped to `PASS`/`FAIL` with operator assistance controls (`TECH_REVIEW`).
  - `US-8.1`, `US-8.2`, `US-8.3`: Automatic failure escalation, technician review decisions (`RESUME`, `REPAIR`, `SCRAP_DEVICE`, `TERMINATE`), mandatory justification logging, two-way `RESUME` resets, and technician repair decisions (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`).
  - `US-10.2` & `US-10.3`: Automatic job closure/scrapping, closed-job locking, and technician two-stage reopening (`UNDO` -> `ON_HOLD` -> operator `RESUME` -> `IN_PROGRESS`).
  - `US-11.2`, `US-11.3`, `US-11.4`: Layered configuration management (`MERGE` and `REPLACE`), single-family-set per organization, version draft settings (`familyOnlyStart`, `typeUsesFamily`), manual publication impact review, and runtime snapshot resolution.
- **Post-MVP Deferred Scope (Cataloged under Decision Register & Iteration 7):**
  - `US-2.3`: Automatic eligibility decision tree.
  - `US-3.2`: Adaptive risk profiling.
  - `US-6.4`: Automated repeat functional test comparison.
  - `US-9.1`: Dedicated configurable finishing checklist.
  - `US-10.1`: Automatic outcome classification grading.
  - `US-11.5`: In-application configuration approval workflow.

---

# Technical Design

### Current Implementation
- **Status of Iteration 6 Tasks in `tasks.md`:**
  - `Current 6.1` / `6.1a` / `6.1b`: Repair lifecycle, termination, and terminal `UNDO` verified with PostgreSQL tests and frontend actions.
  - `Current 6.2` / `6.2a` / `6.2b`: Guarded `REQUIRES_NEW` failure recording, expected rejection filtering, optimistic revision checking, and pessimistic row locking verified.
  - `Current 6.3` / `6.3a`–`6.3e`: Core execution, safety enforcement, reopening/evidence retention, tenant isolation/concurrency, and layered configuration resolution verified.
  - `Current 6.3f`: Remained open as the tracking mechanism for non-blocking deployment verification items.

### Key Decisions
1. **Formal Closure of Current 6.3f:**
   - *Chosen Approach:* Reconcile and check off `Current 6.3f` `[x]` with explicit cross-references to the verified implementation evidence from Current 5.2c, Current 5.3/5.3a/5.3b, and Current 2.3/2.3a, and link deferred items to Iteration 7 (`Current 7.1`).
   - *Rationale:* All three non-blocking deployment and UI authoring items that were previously outstanding have now been fully implemented, tested, and verified. Marking Current 6.3f complete accurately reflects that Iterations 1 through 6 are 100% complete and verified.
2. **Post-MVP Governance Mapping:**
   - *Chosen Approach:* Explicitly verify that all deferred user stories (`US-2.3`, `US-3.2`, `US-6.4`, `US-9.1`, `US-10.1`, `US-11.5`) are accounted for in `docs/requirements/User_Stories.md`, `tasks.md` Decision Register, and `development-plan.md` Iteration 7 (`Current 7.1`).
   - *Rationale:* Ensures complete traceability between requirements, product-owner decisions, and future backlog items without blurring MVP scope boundaries.

### Verification Matrix for Current 6.3f Items

| Item | Tracked Scope | Implementation & Evidence | Status |
|---|---|---|---|
| **1. Deployed Restart Retention** | Database schema, workflow history, evidence requirements, associations, waivers, and corrections survive WildFly container restart | `restart-retention-test.cjs` executes against loopback WildFly 40 and PostgreSQL 17; verifies non-destructive Flyway migrations (`cleanDisabled(true)`) and 100% data retention across physical container restarts (`docker restart`). Verified under `Current 5.2c`. | **VERIFIED** |
| **2. Configuration Authoring UI** | Draft configuration editing for section cutoffs, custom rule weights, new-model rule attributes, and status instructions | `DraftEditor` and `RulesPage` support scoring cutoffs, `scrapOnAllScoredRulesFail`, per-rule `scoreWeight`, `scrapOnFailure`, `handlingInstructions`, `hazardousAnswer`, and status instructions. Verified in `ConfigurationPages.test.tsx` and `RulesPage.test.tsx` under `Current 5.3 / 5.3a / 5.3b`. | **VERIFIED** |
| **3. Full-Workflow Preview** | Isolated simulation of repair decisions, evidence resolution, and handling instructions | `WorkflowPreviewReplay` and `WorkflowPreviewPage` simulate `REPAIR`, `REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`, `RESOLVE_EVIDENCE` (`ATTACH`/`WAIVE`), and `RESUME` with zero mutations to operational tables. Verified in `WorkflowPreviewServicePostgresTest` and `WorkflowPreviewPage.test.tsx` under `Current 2.3 / 2.3a`. | **VERIFIED** |
| **4. Post-MVP Scope Tracking** | Governance and scope tracking for deferred features | Reconciled in Product-owner Decision Register (items 1–7), `User_Stories.md` scope notes, and mapped to post-MVP Iteration 7 (`Current 7.1`). | **VERIFIED** |

### Architecture Diagram
```mermaid
graph TD
    subgraph Iteration 6: MVP Release Verification [100% Complete]
        Core[Current 6.3a: Core Execution & Closure]
        Safety[Current 6.3b: Safety Hard-Stops & Review]
        Evidence[Current 6.3c: Reopening & Evidence Retention]
        Tenant[Current 6.3d: Tenant Isolation & Concurrency]
        Config[Current 6.3e: Layered Configuration Resolution]
        Gap[Current 6.3f: Gap & Post-MVP Scope Tracking]
    end

    subgraph Verification Evidence Pillars
        P1[Restart Retention: restart-retention-test.cjs] --> Gap
        P2[Configuration Authoring: Current 5.3a/b] --> Gap
        P3[Preview Simulation: Current 2.3a] --> Gap
        P4[Decision Register: Decisions 1-7] --> Gap
    end

    Gap -->|Reconciled & Checked Off| Release[MVP Release Ready]
    Release -.->|Deferred Scope Handover| Iteration7[Iteration 7: Current 7.1 Post-MVP Enhancements]
```

### Risks & Mitigations
- **Risk:** Unintended regressions in existing backend or frontend suites during verification.
  - *Mitigation:* Execute the complete suite of 735 backend tests and 344 frontend tests, and validate production builds and static quality checks.
- **Risk:** Scope creep from deferred post-MVP features into the MVP release checklist.
  - *Mitigation:* Keep deferred features strictly cataloged under `Current 7.1` and the Product-owner Decision Register, maintaining clean separation from the verified Must-have MVP scope.

---

# Testing

### Validation Approach
1. **Verification of Non-Blocking Deployment Artifacts:**
   - Confirm existence and passing execution of `app-server/src/test/wildfly/restart-retention-test.cjs`.
   - Confirm coverage of draft scoring cutoffs, weights, and status instructions in `app-frontend/src/pages/configurations/ConfigurationPages.test.tsx`.
   - Confirm coverage of full-workflow preview simulation and operational isolation in `WorkflowPreviewServicePostgresTest.java` and `WorkflowPreviewPage.test.tsx`.
2. **Full Backend Test Suite Execution:**
   - Run `:app-server:test` (all unit and PostgreSQL integration tests).
3. **Full Frontend Test Suite Execution:**
   - Run `:app-frontend:npmTest` (all Vitest unit and component tests).
4. **Production Builds & Quality Checks:**
   - Run `:app-frontend:npmBuild` and `:app-server:war`.
   - Run `spotlessCheck checkstyleMain checkstyleTest spotbugsMain qualityCheck`.

### Key Scenarios
- **Complete Test Matrix:** 100% pass rate across all backend and frontend tests with zero failures or skips.
- **Task List Consistency:** All tasks from Iteration 1 through Iteration 6 are marked `[x]` with comprehensive verification evidence; only Iteration 7 (`Current 7.1`) remains open as post-MVP.

### Edge Cases
- Ensuring no unmerged or modified project source files exist outside tracking documentation.
- Validating that Flyway migration baseline (`cleanDisabled(true)`) and schema history integrity are preserved.

### Test Changes
- No test modifications needed; existing test suites provide complete automated verification for all MVP requirements.

---

# Delivery Steps

### ✓ Step 1: Verification audit of non-blocking items and post-MVP scope tracking
All four tracked items under Current 6.3f are verified against their automated test suites, documentation, and the Product-owner Decision Register.

- Audit the restart retention verification harness in `app-server/src/test/wildfly/restart-retention-test.cjs` and its test documentation in `app-server/src/test/wildfly/README.md`.
- Audit frontend configuration authoring coverage in `ConfigurationPages.test.tsx` and `RulesPage.test.tsx` for scoring cutoffs, custom weights, new-model rule attributes, and status instructions.
- Audit full-workflow preview simulation and operational isolation tests in `WorkflowPreviewServicePostgresTest.java` and `WorkflowPreviewPage.test.tsx`.
- Audit `docs/requirements/User_Stories.md` and `tasks.md` Decision Register to confirm all deferred features (`US-2.3`, `US-3.2`, `US-6.4`, `US-9.1`, `US-10.1`, `US-11.5`) are properly mapped to Iteration 7 (`Current 7.1`).

### ✓ Step 2: Reconcile and check off task Current 6.3f in tasks.md with full verification evidence
Task Current 6.3f is marked completed [x] in tasks.md with comprehensive verification evidence, concluding Iteration 6.

- Update `tasks.md` to check off `Current 6.3f: Gap and post-MVP scope tracking` (`[x]`).
- Expand the verification evidence under `Current 6.3f` summarizing:
  - Deployed WildFly container restart retention verification under Current 5.2c (`restart-retention-test.cjs`).
  - Draft configuration authoring UI for mixed rules, scoring cutoffs, weights, and status instructions under Current 5.3 / 5.3a / 5.3b.
  - Isolated full-workflow preview simulation for repair, evidence, and handling instructions under Current 2.3 / 2.3a.
  - Formal deferral record of post-MVP features per Decision Register and `development-plan.md` mapped to `Current 7.1`.
- Confirm that all tasks in Iterations 1 through 6 are now marked `[x]`, demonstrating 100% completion of the MVP scope.

### ✓ Step 3: Full regression testing, production build, and code quality verification
The complete project build and automated test suites are executed, verifying zero regressions across backend, frontend, and static code quality tools.

- Execute the full backend test suite (`:app-server:test`).
- Execute the full frontend test suite (`:app-frontend:npmTest`).
- Execute production builds (`:app-frontend:npmBuild`, `:app-server:war`).
- Execute Java code formatting and quality analysis checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain qualityCheck`).