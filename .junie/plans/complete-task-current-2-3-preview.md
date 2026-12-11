---
sessionId: session-261210-215256-x4jv
---

# Requirements

### Overview & Goals
Task **Current 5.2c** ("Evidence retention and corrections") and its parent task **Current 5.2** ("History and evidence retention") in `tasks.md` correspond to **[DP 5.3]** in `development-plan.md` and satisfy user stories **[US-2.2]**, **[US-5.2]**, **[US-9.2]**, and **[US-11.1]**. The goal is to verify that:
1. Authorized users can make traceable evidence corrections in non-terminal states, preserving original evidence records and recording actor/reason history.
2. Closed jobs are locked against non-technician modification until an authorized `UNDO` reopens them.
3. Evidence (intake, defect, and final photos), waivers, and workflow history are retained indefinitely across all workflow resets (`HOLD`/`RESUME`, `GO_BACK`, `REPAIR`/`REPAIR_DONE`, and `UNDO`/`RESUME`).
4. Reopened jobs generate fresh final evidence requirements for new dispositions while preserving all prior evidence and corrections.
5. In deployed WildFly environments, database schema, workflow history, evidence requirements, associations, waivers, and corrections survive container restarts without data loss, now that Flyway startup cleaning is non-destructive (`cleanDisabled(true)`).

### Current Status & Verification
In `tasks.md`, **Current 5.2c** and **Current 5.2** are currently marked **unchecked `[ ]`**.
- *What is already implemented and verified:*
  - Non-destructive Flyway migrations: `MigratingPersistenceProvider.java` sets `cleanDisabled(true)` and removed `flyway.clean()`, ensuring database history is not wiped on startup.
  - Backend evidence and correction models: `WorkflowEvidenceCorrection`, `WorkflowEvidenceAssociation`, `WorkflowEvidenceRequirement`, `WorkflowEvidenceWaiver`, and their corresponding table DAOs (`WorkflowEvidenceCorrectionDao`, etc.) are implemented with database triggers preventing unauthorized mutation/deletion.
  - Job workflow orchestration: `JobWorkflowApplicationService.correctEvidence()` enforces non-terminal state checking, optimistic revision locking, idempotent request caching, and immutable audit event emission (`EVIDENCE_CORRECTED`).
  - Frontend evidence interface: `EvidenceLinks.tsx` and `EvidenceRequirements.tsx` support viewing evidence history, staging replacements, submitting non-blank reasons, handling stale revision conflicts, and offline recovery.
  - Disposable PostgreSQL tests (`WorkflowEvidencePersistencePostgresTest`, `WorkflowEvidenceResolutionPostgresTest`, `WorkflowEvidenceAssociationPostgresTest`) verify correction chains, waiver persistence, and retention across resets.
- *Recorded Blocker / Remaining Item in `tasks.md`:*
  - *"Remaining: Verification of indefinite retention of database history and evidence across deployed WildFly restarts remains open. Files are stored under the configured filesystem root; generic file update/delete methods exist, but no evidence-specific deletion route was identified. Cross-tab locks are separate across mutation types; server-side locking and revisions resolve competing writes. No deployed transaction-interceptor test was run."*
  - In `Current 6.3f`: *"1. Deployed WildFly restart retention verification: Startup DB clearing disabled (`cleanDisabled(true)`), preserving schema and data across restarts; physical container restart test remains open under Current 5.2c."*

### Scope
- **In Scope:**
  - Create and execute an automated, isolated WildFly 40 and PostgreSQL 17 container restart harness (`app-server/src/test/wildfly/restart-retention-test.cjs`) that populates jobs, workflow events, evidence associations, waivers, and corrections, restarts the deployed WildFly container, and verifies 100% data retention.
  - Execute PostgreSQL 17 integration suites verifying authorized evidence corrections, terminal closed-job locking, stale revision rejections, and indefinite retention across all reset types (`HOLD`/`RESUME`, `GO_BACK`, `REPAIR`/`REPAIR_DONE`, and `UNDO`/`RESUME`).
  - Execute React frontend test suites verifying evidence history presentation, replacement staging, authorization enforcement, and conflict resolution (`EvidenceLinks.test.tsx`).
  - Run full regression tests, production builds, and static code quality checks (`spotlessCheck`, `qualityCheck`).
  - Update `tasks.md` to check off `Current 5.2` and `Current 5.2c`, record detailed verification evidence, and reconcile `Current 6.3f`.
- **Out of Scope:**
  - Modifying the underlying Flyway migration philosophy (clean is permanently disabled for development and production to guarantee retention).
  - External S3 cloud blob storage integration (local filesystem root satisfies the MVP storage model).
  - Post-MVP deferred features (automatic eligibility checks, finishing checklists, in-application configuration approval).

### User Stories
- **US-2.2 (Capture "as received" condition):** Initial intake photo mandatory when configured; photo or waiver is linked to the job and intake event and retained indefinitely across workflow resets.
- **US-5.2 (Rule outcome evidence):** Configured rule outcome photos linked to job and rule outcome; retained indefinitely; clearing an outcome via reset unblocks completion without deleting the evidence; new outcomes require fresh evidence.
- **US-9.2 (Final evidence capture & corrections):** Photo mandatory before completion or scrapping if configured; corrections change which photo satisfies a requirement with recorded actor and reason without deleting originals; closed jobs locked against modification until reopened via `UNDO`.
- **US-11.1 (Audit logging & indefinite retention):** All actions, observations, and evidence are persistently logged and survive server restarts and resets in an immutable audit trail.

---

# Technical Design

### Current Implementation
- **Data Model & Schema:**
  - `file_descriptor`: Stores metadata (SHA-256, MIME type, size, storage path, owning organization).
  - `staged_workflow_evidence`: Staged upload records tied to actor, organization, and optional job.
  - `workflow_evidence_association`: Immutable link connecting `evidence_id`, `job_id`, `event_id`, `context` (`INTAKE`, `DEFECT`, `FINAL`), `occurrence_id`, `rule_id`, and `disposition`.
  - `workflow_evidence_requirement`: Mandatory photo requirement generated during intake, defect answers, or pending final disposition.
  - `workflow_evidence_waiver`: Authorized waiver record with mandatory justification.
  - `workflow_evidence_correction`: Immutable correction record linking root association, previous correction (if chained), replacement association, actor, reason, and timestamp.
  - Database triggers in PostgreSQL enforce that `workflow_evidence_association`, `workflow_evidence_waiver`, and `workflow_evidence_correction` cannot be updated or deleted.
- **Business Logic & Enforcement:**
  - `JobWorkflowApplicationService.correctEvidence()`: Requires non-terminal state, validates user organization and role, checks optimistic revision, retrieves current designation via `WorkflowEvidenceCorrectionDao.findCurrentDesignation()`, persists new `WorkflowEvidenceCorrection`, increments job revision, and logs `EVIDENCE_CORRECTED` audit event.
  - `JobWorkflowAnswerOrchestrator.command(UNDO)`: Reopens completed/scrapped job to `ON_HOLD`. Subsequent operator `RESUME` returns job to `IN_PROGRESS`, retaining all prior associations and corrections in history while opening a new evidence requirement when reaching final disposition again.
- **Server Startup & Retention:**
  - `MigratingPersistenceProvider.java`: Flyway configuration uses `cleanDisabled(true)` and runs `flyway.migrate()` non-destructively on the JTA datasource before Hibernate initializes.

### Key Decisions
1. **Container-Based WildFly Restart Retention Harness:**
   - *Chosen Approach:* Create an isolated Node.js test script `app-server/src/test/wildfly/restart-retention-test.cjs` that uses Docker to spin up loopback-bound `postgres:17` and `wildfly:40.0.0.Final-jdk21`, deploys `ra.war`, populates complete workflow and evidence records (job, event, association, waiver, correction), restarts the WildFly container via `docker restart`, and asserts that all tables and rows remain intact and readable through SQL and WildFly management.
   - *Rationale:* Directly resolves the open question in `tasks.md` Current 5.2c and Current 6.3f regarding physical WildFly container restart retention.
2. **Comprehensive Reset Retention Verification:**
   - *Chosen Approach:* Use `JobWorkflowApplicationServicePostgresTest` and `WorkflowEvidenceResolutionPostgresTest` to verify retention across every supported lifecycle reset: `HOLD`/`RESUME`, `GO_BACK`, `REPAIR`/`REPAIR_DONE`, and `UNDO`/`RESUME`.
   - *Rationale:* Guarantees that evidence records and waiver audit trails are never purged or invalidated by reset mechanics.
3. **Immutable Verification Harness:**
   - *Chosen Approach:* The verification harness runs against disposable test containers created and torn down in the test script, avoiding side effects on host development databases.

### Architecture Diagram
```mermaid
graph TD
    subgraph Deployed Runtime Environment
        WF[WildFly 40 Container] -->|JTA / JDBC| PG[(PostgreSQL 17 Database)]
        WF -->|Bootstraps| MPP[MigratingPersistenceProvider]
        MPP -->|cleanDisabled: true| FW[Flyway Non-Destructive Migrate]
        FW -->|Preserves| Tables[job, job_event, evidence_*, audit]
    end

    subgraph Evidence Lifecycle & Retention Boundary
        Op[Operator / Technician] -->|Correct Evidence| AppService[JobWorkflowApplicationService]
        AppService -->|Lock Check| State[Job State Non-Terminal]
        AppService -->|Immutable Append| CorrDao[WorkflowEvidenceCorrectionDao]
        CorrDao -->|Never Update/Delete| DB[(workflow_evidence_correction)]
        AppService -->|Two-Stage Reopening| Undo[UNDO -> ON_HOLD -> RESUME]
        Undo -->|Preserves Prior Evidence| Retained[Indefinite Evidence Retention]
    end

    subgraph Restart Verification
        Test[restart-retention-test.cjs] -->|1. Seed Evidence Data| PG
        Test -->|2. Restart Container| WF
        Test -->|3. Query Post-Restart| PG
        Test -->|4. Assert All Rows Preserved| Pass[Verification Confirmed]
    end
```

### Risks & Mitigations
- **Risk:** Docker execution timing out during WildFly boot in CI/test environments.
  - *Mitigation:* The local Docker environment already has both `postgres:17` and `quay.io/wildfly/wildfly:40.0.0.Final-jdk21` cached. The script uses polling with generous timeouts (120s) and detailed error diagnostics.
- **Risk:** Filesystem storage path cleanup during restart.
  - *Mitigation:* File descriptors in `file_descriptor` point to persistent filesystem storage roots; neither Flyway nor WildFly touches files outside temporary directories.

---

# Testing

### Validation Approach
1. **Physical Deployed WildFly Container Restart Retention:**
   - Execute a dedicated containerized test (`restart-retention-test.cjs`) with `postgres:17` and `quay.io/wildfly/wildfly:40.0.0.Final-jdk21`.
   - Seed a job, workflow event, evidence association, waiver, and correction.
   - Restart the WildFly container and verify that after redeployment, Flyway runs non-destructively and all seeded records remain intact.
2. **PostgreSQL Integration Tests (Persistence & Lifecycle):**
   - Run `WorkflowEvidencePersistencePostgresTest`: verifies immutable correction chains, scoped requirements, and trigger-enforced protection against UPDATE and DELETE on evidence tables.
   - Run `WorkflowEvidenceResolutionPostgresTest`: verifies pending disposition waivers, rollback on failure, retry idempotency, competing writes, closed-job rejection, and post-`UNDO` evidence retention with fresh final requirements.
   - Run `WorkflowEvidenceAssociationPostgresTest`: verifies single-consumption of staged evidence, tenant authorization, and administrator cross-organization read access.
   - Run `JobWorkflowApplicationServicePostgresTest`: verifies evidence retention through `HOLD`/`RESUME`, `REPAIR`/`REPAIR_DONE`, and `TERMINATE`.
3. **React Frontend Tests:**
   - Run `EvidenceLinks.test.tsx` and `WorkflowPage.test.tsx`: verifies display of associated evidence, correction UI, permission checks, non-blank reasons, retry handling, and conflict detection.
4. **Build & Quality Verification:**
   - Execute `:app-frontend:npmTest`, `:app-frontend:npmBuild`, `:app-server:war`, and root quality tasks (`spotlessCheck`, `qualityCheck`).

---

# Delivery Steps

### ✓ Step 1: Verify evidence corrections, closed-job locking, reset retention, and stale-request protection in PostgreSQL integration tests
All core evidence correction mechanisms, closed-job locking, stale revision rejections, and retention across resets are verified against PostgreSQL 17.

- Run `WorkflowEvidencePersistencePostgresTest` to verify that evidence requirements, waivers, associations, and correction chains cannot be modified or deleted via SQL triggers, and that current designations resolve accurately.
- Run `WorkflowEvidenceResolutionPostgresTest` to verify transactional rollback of failing corrections, optimistic revision checking under competing writes, rejection of corrections on closed (terminal) jobs, and retention of prior evidence and corrections after `UNDO` with fresh requirement generation upon subsequent closure.
- Run `WorkflowEvidenceAssociationPostgresTest` and `JobEvidenceServiceTest` to verify role/tenant access boundaries and single consumption of staged files.
- Run `EvidenceLinks.test.tsx` to verify frontend presentation of correction history, non-blank reason validation, retry handling, and conflict recovery.

### ✓ Step 2: Implement and execute deployed WildFly container restart retention verification against PostgreSQL 17
Physical deployed WildFly container restart is executed against PostgreSQL 17, proving that schema, history, and evidence survive container restarts without data loss.

- Create `app-server/src/test/wildfly/restart-retention-test.cjs` modeling the isolated Docker setup used in `preview-test.cjs` and `migration-test.cjs`.
- Seed comprehensive records into PostgreSQL: an organization, user, device, configuration, job, workflow events, evidence association, waiver, and correction.
- Restart the WildFly container (`docker restart`), wait for server readiness and deployment reload, and confirm Flyway migration succeeds non-destructively (`cleanDisabled(true)`).
- Query PostgreSQL to assert that all pre-restart records (`job`, `job_workflow_event`, `workflow_evidence_association`, `workflow_evidence_requirement`, `workflow_evidence_waiver`, `workflow_evidence_correction`) remain 100% intact.
- Clean up test containers and networks.

### ✓ Step 3: Full regression testing, quality checks, and task tracking reconciliation
Complete verification across backend and frontend suites is performed, and project tracking in `tasks.md` is updated.

- Run the full backend test suite (`:app-server:test`) and frontend test suite (`:app-frontend:npmTest`).
- Run production builds (`:app-frontend:npmBuild`, `:app-server:war`) and code quality tasks (`spotlessCheck`, `qualityCheck`).
- Update `tasks.md` to check off `Current 5.2` and `Current 5.2c`, record comprehensive verification evidence (PostgreSQL tests, frontend tests, WildFly container restart retention), and reconcile `Current 6.3f` to close the open deployment check.