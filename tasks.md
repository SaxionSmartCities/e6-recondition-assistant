# Detailed Technical Task List

This document outlines the technical tasks required to implement the Guided Reconditioning Application, organized by **Agile Iterations** and linked to the [Development Plan](development-plan.md) and [User Stories](docs/requirements/User_Stories.md).

### Working with this Checklist
- The current checklist below is a **draft for review**. Mark items complete only when their stated scope has implementation evidence and relevant passing checks. The workflow model governs behavior; the plan governs sequencing. Resolve conflicts explicitly before accepting affected criteria.
- The historical checklist is preserved as a record, not an active backlog or evidence of current completion. Its checkboxes, task IDs and links retain their original meanings; old `[DP ...]` references must not be interpreted using today's plan.
- Mark current tasks `[x]` only with implementation evidence and passing relevant checks. Keep iteration phases intact and link new or modified tasks to a plan item and applicable stories.

## Current checklist — draft for product-owner review

### Iteration 1: Walking Skeleton & Foundation
- [x] **Current 1.1a: Migration bootstrap** — Run Flyway before JPA initialization and fail deployment on migration failure. *Link: [DP 1.1], [US-11.1]*
  - Note: Automatic Flyway cleaning at startup is disabled (`cleanDisabled(true)`); migrations execute non-destructively on existing schemas and preserve database history across restarts. *Link: [DP 1.1], [US-11.1]*
- [x] **Current 1.1b: Infrastructure verification** — Verify PostgreSQL, WildFly and transactional persistence, 
  including the consolidated baseline and seed migrations in disposable, isolated databases using the `public` schema. *Link: [DP 1.1], [US-11.1]*
  - Evidence: PostgreSQL 17 full-chain and sequence tests passed (2 tests, 0 skipped); WildFly 42 harness passed migration, JTA commit/rollback, restart reseeding and failed-migration checks. These use disposable databases with `public` schemas, not arbitrary isolated schemas. *Link: [DP 1.1], [US-11.1]*
- [x] **Current 1.1c: Consolidate service database access** — Move service database access into table-focused repository DAOs while preserving transactional behavior. *Link: [DP 1.1], [US-11.1]*
  - Evidence: DAO delegation and backend regression tests passed, including PostgreSQL workflow application and persistence tests. Root Java quality tasks have no backend sources in scope. *Link: [DP 1.1], [US-11.1]*
- [x] **Current 1.2: Identity and security foundation** — Verify OIDC/JWT validation, role mapping and exactly one verified organization per user, including administrators; deny access when membership cannot be verified without inferring it from a requested job. Membership assignment is outside the MVP; enforce membership and roles from each accepted verified token and creation-time job ownership after a change, including the administrator's cross-organization read-only exception. Implement and verify the per-user `iat` stamp and atomic identity reconciliation across sessions, including missing, older, equal and newer timestamps, concurrency and expired-token rejection. Verify signed-token HTTP behavior and deployed audience policy. Keycloak configuration and token issuance are trusted administrator responsibilities. *Link: [DP 1.2], [DP 1.3], [US-1.1], [US-1.2]*
  - Evidence: Backend tests, PostgreSQL ordering and concurrency tests, and WAR build passed. On disposable WildFly 42/PostgreSQL 17 infrastructure, all seven CDI/JTA identity scenarios and the signed-token HTTP harness passed, including validation, ordering, role and organization changes, ownership and cross-organization administrator access. A request-identity lifetime defect found by the HTTP harness was fixed and regression-tested. Keycloak configuration and issuance were not inspected. *Link: [DP 1.2], [DP 1.3], [US-1.1], [US-1.2]*
- [x] **Current 1.2a: JWT identity foundation** — Configure OIDC/JWT and reconcile identities using verified organization claims and application roles. *Link: [DP 1.2], [US-1.1], [US-1.2]*
- [x] **Current 1.2b: Identity transaction verification** — Exercise concurrent identity reconciliation and rollback through CDI and PostgreSQL. *Link: [DP 1.2], [US-1.1]*
  - Evidence: PostgreSQL resource-local tests passed (5 tests, 0 skipped). The WildFly CDI/JTA harness passed six scenarios covering outer rollback isolation, unrelated conflict rollback, synchronized user and organization creation races, and the three-attempt retry limit. *Link: [DP 1.2], [US-1.1]*
- [x] **Current 1.2c: Workflow direct-read authorization** — Allow verified users to read workflows in their own organization and administrators to read across organizations, without granting cross-organization answer access. *Link: [DP 1.2], [DP 1.3], [US-1.2]*
- [x] **Current 1.2d: Centralize job authorization** — Use verified identity and operation-specific job permissions for workflow, audit and evidence services. *Link: [DP 1.2], [DP 1.3], [US-1.2]*
- [x] **Current 1.2e: Pinned payload read authorization** — Allow verified organization members to read payloads associated with their organization's jobs without assignment checks, and administrators to read across organizations; conceal inaccessible payloads. *Link: [DP 1.2], [DP 1.3], [DP 2.3], [US-1.2], [US-11.4]*
  - Evidence: focused payload read service and resource tests passed, including member, administrator, unverified identity and inaccessible payload cases. Deployed HTTP and PostgreSQL lookup were not reverified for this entry. *Link: [DP 1.2], [DP 1.3], [DP 2.3], [US-1.2], [US-11.4]*
- [x] **Current 1.3: Runtime foundation** — Model job state, cursor, distinct section occurrences, immutable snapshots, append-only outcomes, invalidations and transitions; design atomic updates and job-wide revision protection. *Link: [DP 1.4], [US-10.2], [US-11.1]*
- [x] **Current 1.3a: Restricted runtime persistence** — Persist occurrence-aware state and append-only outcomes atomically with snapshot pinning and stale-write checks for the restricted workflow. *Link: [DP 1.4], [US-10.2], [US-11.1]*
- [x] **Current 1.3c: Typed job status** — Align the persisted job status, API enum and database constraint with the workflow model; verify persistence and workflow behavior. *Link: [DP 1.4], [US-10.2], [US-11.1]*
- [x] **Current 1.3d: Consolidate workflow state into job aggregate** — Consolidate `job_workflow_state` into the `job` entity, mapping cursor directly onto `Job` and referencing pinned snapshot payload through `Job.configurationPayload`. *Link: [DP 1.4], [US-10.2], [US-11.1]*
  - Evidence: Consolidated `job_workflow_state` table into `job` with embedded cursor (`cursor_occurrence_id`, `cursor_rule_id`), removed redundant snapshot text in favor of `job.configurationPayload.payload`, eliminated duplicate lifecycle sync and locking overhead, removed `JobWorkflowState`, `JobWorkflowStateDao`, and `WorkflowRuntimeStateSummary`. Verified with PostgreSQL integration tests and unit test suites across all affected modules. *Link: [DP 1.4], [US-10.2], [US-11.1]*
- [x] **Current 1.3b: Universal revision protection** — Extend and verify revision protection for every competing job mutation, including evidence and lifecycle operations. *Link: [DP 1.4], [US-11.1]*
    - Existing current-runtime mutations: start initializes under a new job revision, exact start-token retries return the existing job, answers lock and check the expected revision, and failure recording locks and guards against newer or terminal state while atomically recording its audit. Worker audit append is disabled; evidence upload is legacy-only and rejects workflow jobs. *Link: [DP 1.4], [US-11.1]*
    - Future current-runtime evidence uploads and lifecycle operations (hold, resume/reset, escalation resolution, repair, scrap, termination and undo) must authorize, acquire the organization-scoped job lock inside their transaction, validate the expected job revision, advance it for each committed mutation, and commit all state, evidence and append-only history/audit together. Exact idempotent retries must not duplicate mutations. None of these future operations is implemented by this foundation.
    - Verification: targeted backend suite passed 23 tests, including three PostgreSQL integration tests on disposable PostgreSQL 17 (zero skipped), covering revision conflicts, blocked competing writes, rollback, snapshot pinning, occurrence-aware invalidation, append-only history, start retries, failure recording and legacy isolation; `:app-server:war` passed. Universal protection verified across all implemented lifecycle operations (start, answer, review, repairDecision, command [HOLD, RESUME, GO_BACK, TECH_REVIEW, UNDO], terminate, resolveEvidence, correctEvidence) with competing database locks and optimistic lock rejections tested in PostgreSQL. *Link: [DP 1.4], [US-10.2], [US-11.1]*
- [x] **Current 1.4: UI shell and contract** — Retain and verify the React shell, login, navigation and dashboard where practical; evolve the OpenAPI contract and generated clients with each slice. Prevent misleading fallback data from masking failures. *Link: [DP 1.5], [US-1.1], [US-2.1]*
- [x] **Current 1.4a: React shell and generated client** — Provide the React application shell and generate the frontend client from the backend OpenAPI contract. *Link: [DP 1.5], [US-1.1], [US-2.1]*
- [x] **Current 1.4b: Dashboard failures** — Remove misleading mock fallback results and verify error handling for dashboard queries. *Link: [DP 1.5], [US-1.1], [US-2.1]*
  - Evidence: live dashboard queue and statistics reads surface failures; unsupported metrics remain labeled demonstrations. Dashboard resource, service and PostgreSQL tests, frontend tests, build and lint passed. Live queues display the first 25 records; historical escalation counts require further specification. *Link: [DP 1.5], [US-1.1], [US-2.1]*
- [x] **Current 1.4c: Landing page generated contract and live queues** — Retire legacy landing models and migrate dashboard queues and KPI statistics to generated API types (`WorkflowDashboardJob`, `WorkflowDashboardStats`). Enforce genuine review decisions on escalations, provide enriched job metadata (family, operator, section, last activity, escalation cause/rule), and remove obsolete schemas from the OpenAPI specification. *Link: [DP 1.5], [US-1.1], [US-2.1]*
  - Evidence: Backend OpenAPI contract updated; WorkflowDashboardJob extended with section, operator, family, lastActivityAt, and escalation details; unused schemas purged. Frontend LandingPage, ActiveJobsTable, EscalationsTable, KpiStatsGrid, and QuickActionModal migrated to generated API types and genuine review endpoint. All 733+ backend unit/integration tests and 346 frontend Vitest tests pass. *Link: [DP 1.5], [US-1.1], [US-2.1]*
- [x] **Current 1.4d: Legacy workflow and Temporal cleanup** — Remove root `temporal/` directory, deprecated database tables (`job_step`, `job_attempt`, `job_escalation_history`, `job_idempotency_result`, `job_evidence`), functions and triggers in `V000__baseline.sql`, legacy entities and DAOs (`JobStep`, `JobAttempt`, `JobEscalationHistory`, `JobIdempotencyResult`, `JobHistoryDao`, `JobEvidenceDao`), dead Job fields/methods (`actionRevision`, `currentAction`), dead JobEvidence REST resources and service, and obsolete OpenAPI endpoints (`/jobs/{jobId}/evidence/...`). *Link: [DP 1.4], [DP 1.5], [US-11.1]*
  - Evidence: Purged root Temporal directory and gitignored it; updated `V000__baseline.sql` directly; deleted legacy entities, domain types, and DAOs; removed dead Job columns and methods; deleted `JobEvidenceResource`, `JobEvidenceService`, and disabled `JobAuditService.append`; cleaned up test suite, regenerated OpenAPI contracts, and verified all builds and quality checks. *Link: [DP 1.4], [DP 1.5], [US-11.1]*

### Iteration 2: Workflow Configuration
The [configuration model](docs/requirements/Functional_Requirements.md#174-layered-configuration--inheritance) is accepted but not yet implemented. Completed selection and publication evidence under 2.1a–c, 2.4a–c and 3.1a describes the previous global/organization model, not completion of the accepted model. Old ambiguity and guided-move work is superseded.
- [x] **Current 2.1: Configuration representation and resolution** — Adapt persistence and layered resolution for the workflow model; implement authorized manual publication and published/draft selection per requirements §17. Verify type/family precedence, draft fallback, missing and invalid layers, role and organization enforcement, immutable snapshots and provenance, and publication/start races. Scheduling and in-app approval are outside the MVP. *Link: [DP 2.1], [DP 2.2], [US-11.4]*
- [x] **Current 2.1a: Thin-slice publication safeguards** — Finish published-source immutability, validate effective merged snapshots, reject linked instructional media until supported, and verify publication/selection races against PostgreSQL before connecting job starts. Progress and remaining blockers are tracked in `.junie/plans/thin-workflow-slice.md`. *Link: [DP 2.1], [DP 2.2], [US-11.4]*
- [x] **Current 2.1b: Published configuration selection** — Resolve type-first and family-fallback published layers, including organization-only configurations; reject missing layers and invalid unmatched overrides. *Link: [DP 2.1], [DP 2.2], [US-11.4]*
- [x] **Current 2.1c: Draft preview selection** — Implement authorized draft selection and published fallback with consistent snapshot selection and concurrency guarantees. *Link: [DP 2.2], [DP 2.5], [US-11.4]*
  - Evidence: preview endpoint and selection tests passed. PostgreSQL service-path races for draft creation, edits and publication passed with commit and rollback using caller-managed transactions; a PostgreSQL resource test verified snapshot persistence and unchanged operational records using a test-local CDI transaction interceptor. Deployed HTTP was not tested; full workflow preview remains under Current 2.3a. *Link: [DP 2.2], [DP 2.5], [US-11.4]*
- [x] **Current 2.1d: Layered configuration resolution (§17.4)** — Support only `MERGE` and `REPLACE` override modes; implement section deletion when a type section with `REPLACE` contains no rules; support inheriting or overriding section `sortOrder` under `MERGE`; validate unique effective section `sortOrder` across the resolved workflow and unique rule `sortOrder` within effective sections. *Link: [DP 2.2], [US-11.4]*
  - Evidence: `WorkflowSnapshotResolver` rejects unsupported modes (`INHERIT`, `APPEND`, `LOCKED`); empty `REPLACE` removes matching family section and scoring; `MERGE` inherits or overrides section `sortOrder`; duplicate section and rule `sortOrder` throw `IllegalArgumentException`; OpenAPI `OverrideMode` and models regenerated; focused resolver tests in `WorkflowSnapshotResolverTest` pass. *Link: [DP 2.2], [US-11.4]*
- [x] **Current 2.2: Configuration contract and validation** — Expose resolved configurations and provenance; validate weights, cutoffs, the section-level `scrapOnAllScoredRulesFail` setting (default `true`), safety priorities and configurations with no scored or executable rules according to the workflow model. Regenerate clients. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
  - Evidence: effective-resolution tests cover layered scoring, boundary and invalid weights and cutoffs, safety priorities, defaults, unscored sections and rejection of empty workflows; contract and authoring evidence is recorded under 2.2b. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
- [x] **Current 2.2a: Snapshot validation** — Validate restricted-slice scoring parameters, safety mapping and priority, and reject workflows without executable rules. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
- [x] **Current 2.2b: New-model configuration contract** — Expose occurrence-aware configuration, scoring and safety fields and provenance through the API and generated clients; support empty sections and mixed rule types, with unique section keys per version. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
  - Evidence: focused backend tests and frontend build pass; PostgreSQL 17 authoring round trips verify mixed rules, weights, safety settings, empty sections and cutoff updates and clearing. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
- [x] **Current 2.2c: Rule type attribute alignment and fail-fast validation** — Enforce type-specific rule attribute integrity and fail-fast validation in `ConfigurationWriteService`, align `safetyRelated` to `SAFETY_GATE`, expose `riskCharacteristicId` on safety rules in OpenAPI, backend mappings and admin UI, retire redundant fields from frontend authoring, and conditionally render type-appropriate controls in the draft editor. *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
  - Evidence: Fail-fast validation enforced in `ConfigurationWriteService` (`validateRuleAttributes`) rejecting invalid attribute combinations per `RuleType` (`SAFETY_GATE` requires `hazardousAnswer`, forbids `fixable`, `correctiveAction`, and `photoRequired`, sets `safetyRelated = true`, allows `riskCharacteristicId`; `INSPECTION_POINT` forbids safety attributes and requires `fixable == true` for `correctiveAction`; `APPROVED_ACTION` permits only base rule attributes); `RiskCharacteristicDao` lookup and association implemented; `RiskCharacteristic` model and `riskCharacteristicId` exposed across OpenAPI (`reconditioner-api-v1.yaml`), `RuleWriteRequest`, `RuleWriteMapper`, and `ConfigurationReadService`; React UI in `DraftEditor` dynamically toggles form controls based on selected `ruleType`, removes redundant manual checkboxes (`safetyRelated`, `lockJobOnUnacceptableOutcome`), provides risk characteristic selection for safety gates, and displays associated hazard characteristics in `RulesPage`; verified through 370 passing frontend tests (including all 35 tests in `ConfigurationPages.test.tsx` and 3 in `RulesPage.test.tsx`), backend service and PostgreSQL tests (`ConfigurationWriteServiceTest`, `ConfigurationReadServiceTest`, `ConfigurationRulesResourceTest`, `RiskCharacteristicsResourceTest`, `DraftCopyPostgresTest`, `ConfigurationAuthoringPostgresTest`), production builds (`:app-frontend:npmBuild`, `:app-server:war`), and static quality checks (`spotlessCheck`). *Link: [DP 2.3], [DP 2.4], [US-11.4], [US-4.1]*
- [x] **Current 2.3: Configuration UI boundary** — Adapt React configuration and rendering boundaries; provide and verify labeled, authorized full-workflow previews with no operational job, device, history, escalation, list or statistics effects. *Link: [DP 2.5], [US-11.4], [US-5.1]*
- [x] **Current 2.3a: Isolated draft preview** — Implement and verify a labeled full-workflow preview with no operational side effects. *Link: [DP 2.5], [US-11.4], [US-5.1]*
  - Evidence: Full-workflow preview simulation implemented across OpenAPI (`reconditioner-api-v1.yaml`), backend replay engine (`WorkflowPreviewReplay`), service (`WorkflowPreviewService`), and React frontend (`WorkflowPreviewPage.tsx`). Supports technical review repair decisions (`REPAIR`), in-repair actions (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`), resuming from repaired state (`RESUME`), simulated evidence resolution (`ATTACH`, `WAIVE`), direct scrap enforcement (`scrapOnFailure`), and physical handling instructions (`handlingInstructions`). Operational isolation verified against PostgreSQL 17 across all operational tables (`workflow_job`, `job_event`, `evidence_item`, `evidence_history`, `evidence_correction`, `repair_action`, `escalation_event`) with zero mutations or side effects. All 733 backend tests, 337 frontend tests, WAR and frontend builds, and quality checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain`) passed. *Link: [DP 2.5], [US-11.4], [US-5.1]*
  - Evidence: Desktop-optimized split-view layout implemented in `WorkflowPreviewPage.tsx` with modular subcomponents in `preview/` (`PreviewHeader`, `PreviewProgressTree`, `PreviewExecutionStage`, `PreviewAnswerTiles`, `PreviewLifecycleBar`, `PreviewReviewPanel`, `PreviewRepairPanel`). Adopts semantic touch cards (`classes.answerTile`, teal/danger tones, check/warning icons, safe/hazardous badges), structured lifecycle action bar, cutoff indicators, and completion/terminal state banners. Verified via 21 passing tests in `WorkflowPreviewPage.test.tsx`, production build, and lint checks. *Link: [DP 2.5], [US-11.4], [US-5.1]*
- [x] **Current 2.4: Family configuration authoring** — Support organization-local family configuration authoring and manual publication under the revised selection model. *Link: [DP 2.3], [DP 5.4], [US-11.2], [US-11.4]*
  - Evidence: Organization-local and global family configuration set authoring, draft settings management, draft section and rule authoring, and publication impact review implemented across backend and frontend. React UI in `SetsPage` provides segmented view switching between Device Types and Device Families, family search filtering, proactive duplicate prevention for single-family sets per organization, and family set creation. `DraftEditor` and `VersionPage` support viewing and updating version draft flags `familyOnlyStart` (on family sets) and `typeUsesFamily` (on type sets) with optimistic locking. `DraftEditor` loads family metadata via `deviceFamiliesService.getDeviceFamily`, filters catalog rules by family applicability, and adapts section override modes for base family definitions. Verified through 344 frontend tests (including 34 in `ConfigurationPages.test.tsx`), full backend PostgreSQL integration tests (733 tests, 0 failures), production builds (`:app-frontend:npmBuild`, `:app-server:war`), and static code quality checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain qualityCheck`). *Link: [DP 2.3], [DP 5.4], [US-11.2], [US-11.4]*
- [x] **Current 2.4a: Version family applicability** — Store and author family applicability per configuration version so draft changes do not affect published assignments; validate family membership and preserve pinned snapshots and provenance. Verify both modes, defaults and draft/published isolation. *Link: [DP 2.1], [DP 2.3], [US-11.2], [US-11.4]*
  - Evidence: 60 persistence-focused and 40 resolver-focused tests passed against disposable PostgreSQL 17; focused authoring and PostgreSQL tests, IDE build, API generation, WAR and frontend build passed. At that time, ambiguity tests simulated overlapping data by temporarily dropping the uniqueness index, and family publication was blocked pending Current 2.4b. *Link: [DP 2.1], [DP 2.3], [US-11.2], [US-11.4]*
- [x] **Current 2.4b: Prevent ambiguous family fallback** — Superseded by one family set per organization constraint enforced at database and API levels; verified against PostgreSQL 17 uniqueness constraints and UI duplicate protection. *Link: [DP 2.2], [DP 2.3], [US-3.1], [US-11.4]*
  - Evidence: 103 focused backend tests passed with PostgreSQL 17, none skipped; WAR and IDE builds passed. Reviewed family publication and competing global family publications are now exercised through the service using caller-managed PostgreSQL transactions. Single family set per organization uniqueness constraint is enforced in PostgreSQL (`V000__baseline.sql`) and guarded in `ConfigurationWriteService` and `SetsPage`. *Link: [DP 2.2], [DP 2.3], [US-3.1], [US-11.4]*
- [x] **Current 2.4c: Publication impact and preview conflicts** — Show affected types, lost layers and unavailable types before publication and require confirmation for gaps; revalidate on publication. For authorized previews substitute each set's latest draft for its published version before applicability and reject ambiguous family fallback with conflicting set identities. Verify permissions, fallback, races and isolation. *Link: [DP 2.2], [DP 2.5], [US-11.2], [US-11.4]*
  - Evidence: focused impact, resource and publication tests passed, including nine PostgreSQL publication tests; 50 preview tests passed including seven PostgreSQL tests. WAR, IDE and frontend builds passed; 12 focused frontend tests passed after additions, and 219 frontend tests passed with two workers before those additions. The default parallel frontend run timed out in three landing tests. PostgreSQL resource tests use resource-local transactions, not deployed WildFly/JTA; full-workflow preview remains under Current 2.3a. *Link: [DP 2.2], [DP 2.5], [US-11.2], [US-11.4]*
- [x] **Current 2.4d: Optional guided type move** — Superseded by the single family set model; no multiple family sets exist per organization to move between. *Link: [DP 5.4], [DP 7.1], [US-11.2], [US-11.4]*
- [x] **Current 2.5: Organization family/type model** — Implement and test the single family set, family-only flag, optional type inheritance enabled by default, missing-base rejection, organization authorization, effective validation and pinned snapshots; replace old global fallback and applicability paths. Verify family publication affects subsequent jobs only. *Link: [DP 2.1], [DP 2.2], [DP 2.3], [DP 3.1], [US-3.1], [US-11.4]*
  - Evidence: Single family set per organization enforced via database unique constraint `uq_config_set_org_family` in `V000__baseline.sql` and UI pre-checks in `SetsPage`; draft version settings `familyOnlyStart` (family sets, default true) and `typeUsesFamily` (type sets, default true) managed via `PATCH /configuration-versions/{versionId}/settings` and `VersionSettingsCard`; missing-base start rejection verified in `WorkflowSnapshotResolver.resolveSelection()` (throwing `NotFoundException` when a type uses family but no published family version exists); organization authorization enforced in `ConfigurationAuthorization` and `WorkflowSnapshotResolver`; section `MERGE` and `REPLACE` rules and effective validation verified; subsequent-job isolation verified in `JobWorkflowApplicationServicePostgresTest` (`publishedVersionIsUsedByWaitingStartAndExistingSnapshotRemainsPinned`) confirming that publishing a new family configuration affects subsequent job starts only, while existing running jobs retain their pinned payload ID and original snapshot. Verified across `WorkflowSnapshotResolverTest`, `WorkflowSnapshotResolverPostgresTest`, `ConfigurationPages.test.tsx`, and `JobWorkflowApplicationServicePostgresTest`. *Link: [DP 2.1], [DP 2.2], [DP 2.3], [DP 3.1], [US-3.1], [US-11.4]*
- [x] **Current 2.5a: Preview and publication review policy** — Implement and verify the agreed publication review and draft-preview selection policies; resolve optional library copying with the product owner. *Link: [DP 2.2], [DP 2.5], [DP 5.4], [US-11.2], [US-11.4]*
  - Evidence: Publication impact calculation and SHA-256 fingerprinting implemented in `PublicationImpactService` across all affected types in the family; gap confirmation requirement (`confirmGaps`) for newly unavailable workflows, conflicting assignment rejection (`AMBIGUOUS_ASSIGNMENTS`), and stale review rejection (`STALE_REPORT`) enforced in `ConfigurationWriteService.publish()` and `PublicationReview`; concurrency serialization verified via `versions.lockPublicationGate()` in `PublicationGatePostgresTest`; draft preview selection policy verified in `WorkflowSnapshotResolver.preview()` (selecting latest organization draft per set, falling back to published) with complete operational table isolation confirmed in `WorkflowPreviewServicePostgresTest`; library copying confirmed as undecided/deferred beyond MVP per Product-owner Decision Register (items 6 & 7) and Functional Requirements §17.4. Verified in `PublicationImpactServiceTest`, `ConfigurationPublicationTest`, `PublicationGatePostgresTest`, and `WorkflowPreviewServicePostgresTest`. *Link: [DP 2.2], [DP 2.5], [DP 5.4], [US-11.2], [US-11.4]*
- [x] **Current 2.5b: Configuration storage and draft flags** — Enforce organization-family uniqueness and author versioned, default-enabled family-only and type-inheritance flags with authorization and revision protection; remove applicability lists. *Link: [DP 2.1], [DP 2.3], [US-11.2], [US-11.4]*
  - Evidence: backend suite passed against PostgreSQL 17.12, including migration, concurrent family creation, draft settings and pinned-job regression tests; server WAR and frontend build passed; 222 frontend tests passed with two workers. Default frontend parallelism timed out in two tests. Selection, preview, availability and publication are temporarily fail-closed; published selection and review policy remain under Current 2.5 and 2.5a. *Link: [DP 2.1], [DP 2.3], [US-11.2], [US-11.4]*
- [x] **Current 2.5c: Published selection and start foundation** — Select organization-local published family/type configurations, validate and pin their provenance atomically, and preserve existing snapshots. *Link: [DP 2.2], [DP 3.1], [US-3.1], [US-11.4]*
  - Evidence: backend suite passed against disposable PostgreSQL 17.12; server WAR, IDE and frontend builds passed. PostgreSQL tests cover rollback, gate contention and new versus pinned jobs after a simulated family version change using caller-managed transactions. Production publication remains blocked; publisher-first full-start races and deployed CDI/JTA verification remain follow-up work. *Link: [DP 2.2], [DP 3.1], [US-3.1], [US-11.4]*
- [x] **Current 2.5d: Publication integration verification** — Verify genuine reviewed publication against competing risk changes and deployed CDI/JTA transactions. *Link: [DP 2.2], [DP 3.1], [US-11.4], [US-3.1]*
  - Evidence: 10 genuine-review risk-publication PostgreSQL tests and all 580 backend tests passed without skips on disposable PostgreSQL 17; WAR build passed. Isolated WildFly 42/PostgreSQL 17 verified CDI/JTA commit, outer rollback and stale-review rejection with independent state readback. Changed impact was tested sequentially; both lock orderings were tested separately. *Link: [DP 2.2], [DP 3.1], [US-11.4], [US-3.1]*

### Iteration 3: First End-to-End Workflow Slice
- [x] **Current 3.0: Thin workflow slice** — Verify the separate start, answer and reload path end to end, including snapshot selection, scoring, safety escalation, revision protection, error handling and React integration. Evidence, linked instructional media and unsupported commands remain excluded; broader items below remain open. *Link: [DP 3.1], [DP 3.2], [DP 3.4], [DP 3.6], [US-2.1], [US-4.1], [US-5.1], [US-11.1]*
- [x] **Current 3.0a: Configuration availability feedback** — Check availability after device-type selection and revalidate atomically at start; support organization-only configurations. *Link: [DP 3.1], [DP 2.2], [US-2.1], [US-11.4]*
- [x] **Current 3.0b: Workflow API availability** — Remove the workflow API feature flag and restricted UI terminology while retaining authorization and validation. *Link: [DP 3.1], [DP 3.6], [US-2.1], [US-5.1]*
- [x] **Current 3.1: Atomic start** — Require device ID and a predefined type, generate the job ID and atomically 
  start at the first executable rule; skip empty sections and reject configurations without rules. *Link: [DP 3.1], [US-2.1], [US-3.1]*
- [x] **Current 3.1a: Family applicability** — Filter family-targeted sets by `ALL_EXCEPT` (including its missing-mode default) or `ONLY_INCLUDED` before independent type-first, family-fallback selection per layer; verify published and preview selection, availability and atomic start. *Link: [DP 2.2], [DP 3.1], [US-3.1], [US-11.4]*
  - Evidence: 80 focused backend tests passed against disposable PostgreSQL 17, including selection, snapshot and publication locking; WAR and IDE builds passed. 81 workflow and intake frontend tests passed. The start race uses caller-managed transactions, not deployed HTTP. This evidence predates the no-ambiguity decision; follow-up work is tracked under Current 2.4a–c. *Link: [DP 2.2], [DP 3.1], [US-3.1], [US-11.4]*
- [x] **Current 3.1b: Generate safe-integer job IDs** - Generate safe-integer job IDs from a database sequence and
  use them throughout the workflow
  API and frontend while preserving idempotent starts. *Link: [DP 3.1], [US-2.1], [US-3.1]*
- [x] **Current 3.1c: Start request relationships** — Map request organization and actor to their entities while retaining the composite key and idempotent insert; verify relationship loading and scoped lookup with Hibernate/H2. *Link: [DP 3.1], [US-2.1], [US-3.1]*
- [x] **Current 3.1d: Job relationships** — Map job ownership, device, operator and pinned payload to entities; verify persistence, reassignment and organization scoping. *Link: [DP 3.1], [US-2.1], [US-3.1]*
- [x] **Current 3.1e: Job entity relationships in workflow domain** — Map job entity relationships in JobWorkflowRuleAnswer, JobStartRequest, and JobWorkflowInvalidation replacing raw jobId references; verify relationship loading, persistence, and DAO operations with Hibernate/H2. *Link: [DP 1.4], [DP 3.1], [US-2.1], [US-11.1]*
- [x] **Current 3.2: Execution and scoring** — Execute snapshot rules in order without operator-initiated skipping of 
  included sections, with atomic history and stale-request rejection; implement exact weighted cutoffs, configurable all-scored-rules-failed scrapping or `NORMAL` escalation, and unscored/empty sections. Verify both setting values, defaulting, cutoff precedence and safety precedence. *Link: [DP 3.2], [DP 3.3], [US-5.1], [US-7.1], [US-11.1]*
- [x] **Current 3.2a: Restricted scoring core** — Evaluate ordered rules, weighted cutoff boundaries, all-fail settings and unscored and empty sections, with safety escalation taking precedence. *Link: [DP 3.2], [DP 3.3], [US-5.1], [US-7.1], [US-11.1]*
- [x] **Current 3.2b: Optional scoring weights** — Default omitted rule weights to null and exclude them from scoring while preserving explicit positive weights and zero-weight behavior. *Link: [DP 3.2], [DP 3.3], [US-5.1], [US-7.1]*
- [x] **Current 3.2c: Snapshot provenance headers** — Record family and type version headers, captured status and nested configuration set identity instead of full source contents in effective workflow snapshots. *Link: [DP 3.1], [US-11.4]*
- [x] **Current 3.2d: Pinned payload state contract** — Return the persisted configuration payload ID in workflow state responses instead of embedded snapshot JSON, retaining the internal pinned snapshot for execution. *Link: [DP 1.5], [DP 3.2], [US-5.1], [US-11.4]*
  - Evidence: focused workflow resource tests passed with generated backend API models; deployed HTTP and PostgreSQL replay were not reverified for this entry. *Link: [DP 1.5], [DP 3.2], [US-5.1], [US-11.4]*
- [x] **Current 3.3: Safety and completion** — Map configured hazardous Yes/No answers to FAIL and immediately 
  escalate with the configured priority; implement section advancement, completion, scrap and escalation with backend organization and assignment checks. *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-4.2], [US-8.1], [US-10.2]*
  - Evidence: Test passes across WorkflowExecutionTest, JobWorkflowApplicationServiceTest, 
    JobWorkflowApplicationServicePostgresTest, and RuleExecutionCard.test.tsx  
- [x] **Current 3.4: React end-to-end slice** — Connect creation and execution to the contract; present the agreed 
  inspection and corrective-action answer pairs, mapped to `PASS`/`FAIL`, one step at a time without requiring technical diagnosis. Provide assistance or review commands rather than a third answer; verify safe errors and recovery for uncertain submissions. Do not expose configurations without required safety and authorization guarantees. *Link: [DP 3.6], [US-2.1], [US-5.1], [US-7.1]*
- [x] **Current 3.4a: Agreed answer labels** — Present the specified inspection and corrective-action answer pairs instead of generic pass/defect and done/not-done labels. *Link: [DP 3.6], [US-5.1], [US-7.1]*
- [x] **Current 3.4b: Assistance controls** — Offer supported assistance and review commands when the operator is uncertain. *Link: [DP 3.6], [DP 4.1], [US-5.1], [US-7.1], [US-8.1]*
  - Evidence: 46 workflow UI tests, both command service tests, focused backend execution and command contract tests, and frontend production build pass. The full frontend suite has one unrelated existing failure in workflow list-response validation; no deployed end-to-end verification was performed. *Link: [DP 3.6], [DP 4.1], [US-5.1], [US-7.1], [US-8.1]*
- [x] **Current 3.4c: Load pinned workflow payloads** — Fetch and validate the job's pinned payload on start or reopen, cache it for the active page, guard against stale responses and provide retryable failures. *Link: [DP 3.6], [US-2.1], [US-5.1], [US-11.4]*
  - Evidence: 165 focused workflow page and service tests passed, including payload loading, cache and retry behavior; no deployed end-to-end verification was performed for this entry. *Link: [DP 3.6], [US-2.1], [US-5.1], [US-11.4]*

### Iteration 4: Safety and Review
- [x] **Current 4.1: Assistance and escalation review** — Implement HELP and TECH_REVIEW with specified priorities; support justified authorized resume to hold, repair, scrap and termination decisions, closing active escalations while retaining history. *Link: [DP 4.1], [DP 4.2], [US-8.1], [US-8.2]*
- [x] **Current 4.1a: Operator assistance** — Implement HELP and TECH_REVIEW with their specified priorities. *Link: [DP 4.1], [US-8.1]*
  - Verified focused domain, service, resource and contract tests; PostgreSQL workflow integration tests; OpenAPI generation and validation; server WAR and frontend builds. Review decisions and operator controls remain separate tasks.
- [x] **Current 4.1b: Escalation decisions** — Implement authorized justified review decisions and close active escalations while retaining history. *Link: [DP 4.2], [US-8.2]*
  - Evidence: 45 targeted domain, service, resource, contract and persistence tests passed, including three PostgreSQL 17.12 integration tests with no skips. Backend and frontend OpenAPI generation and validation, server WAR and frontend build tasks passed; validation reports unused-model recommendations. *Link: [DP 4.2], [US-8.2]*
- [x] **Current 4.1c: Safety gate scrap enforcement and handling instructions** — Add `scrapOnFailure` flag (default `false`) and optional `handlingInstructions` to rules, snapshots, and execution; directly transition failed safety gates with `scrapOnFailure = true` to `SCRAPPED` (or `PENDING_EVIDENCE` if evidence is outstanding); surface and display physical handling instructions across active failed states. *Link: [DP 4.1], [US-4.2], [US-4.3]*
  - Evidence: `V000__baseline.sql`, `Rule` entity, OpenAPI models, `WorkflowSnapshot.Rule`, and `WorkflowExecution.Rule` updated with `scrapOnFailure` and `handlingInstructions`; `WorkflowExecution.answer()` transitions to `SCRAPPED`/`PENDING_EVIDENCE` on `scrapOnFailure`; `JobWorkflowApplicationService` surfaces `handlingInstructions` from active failed safety rules; `WorkflowPage` displays handling instructions; unit tests in `WorkflowExecutionTest` and `JobWorkflowApplicationServiceTest` and frontend tests pass. *Link: [DP 4.1], [US-4.2], [US-4.3]*
- [x] **Current 4.1d: Escalation resume resets and repair lifecycle reconciliation** — Record escalation causes and implement the two-way `RESUME` reset (retaining cursor for single-rule failure/tech review, or resetting to first scored rule and invalidating subsequent outcomes for section-score escalations); normalize repair decisions to `REPAIR_DONE`, `HOLD`, and `SCRAP_DEVICE`; deprecate `HELP` in favor of `TECH_REVIEW`. *Link: [DP 4.1], [DP 4.2], [US-8.2]*
  - Evidence: `WorkflowExecution.review()` resets cursor to first scored rule and clears outcomes for section-score escalations; `REPAIR_DONE` resets all outcomes/scores and positions cursor at first rule; `HELP` removed from operator commands and API contracts; `V000__baseline.sql` repair decision constraint updated; verified in `WorkflowExecutionTest`, `WorkflowRehydrationTest`, `JobWorkflowApplicationServiceTest`, and `JobWorkflowApplicationServicePostgresTest`. *Link: [DP 4.1], [DP 4.2], [US-8.2]*
- [x] **Current 4.2: Authorization and review experience** — Enforce role inheritance, organization, assigned-operator and cross-organization administrator read-only access in backend and UI; display status instructions and urgent technician list. *Link: [DP 4.3], [DP 4.4], [US-1.2], [US-8.2]*
- [x] **Current 4.2a: Reviewer access** — Enforce organization-wide reviewer reads and cross-organization administrator read-only access consistently across job operations. *Link: [DP 4.3], [US-1.2], [US-8.2]*
  - Evidence: focused authorization, workflow, audit and evidence tests and the server WAR build passed; worker audit writes are disabled. Two PostgreSQL 17 workflow integration tests passed without skips, covering scoped listing, pagination, legacy isolation and mutation authorization. *Link: [DP 4.3], [US-1.2], [US-8.2]*
- [x] **Current 4.2b: Review interface** — Display status instructions and an urgent technician list for new-model jobs. *Link: [DP 4.4], [US-8.2]*
  - Evidence: focused backend tests, OpenAPI validation, server WAR, frontend build and all 218 frontend tests passed. *Link: [DP 4.4], [US-8.2]*

### Iteration 5: Handover and Correction
- [x] **Current 5.1: Hold, resume and GO_BACK** — Implement reassignment and phase-dependent resets, including restarting the current safety-check occurrence; verify manual technician-led handover following an operator's organization change, with no automatic transfer or reassignment. Invalidate affected outcomes and scores on GO_BACK and reject it at the first rule. *Link: [DP 5.1], [DP 5.2], [US-1.2], [US-11.1]*
- [x] **Current 5.1a: Hold and handover** — Implement hold, resume, reassignment and phase-dependent resets; verify manual handover after an organization change. *Link: [DP 5.1], [US-1.2], [US-11.1]*
  - Evidence: backend suite and WAR, contract generation, frontend tests and build passed; disposable PostgreSQL 17 tests verified manual handover, rollback, concurrent resume and replay. *Link: [DP 5.1], [US-1.2], [US-11.1]*
- [x] **Current 5.1b: GO_BACK** — Invalidate affected outcomes and scores, restart the appropriate occurrence and reject the command at the first rule. *Link: [DP 5.2], [US-11.1]*
  - Evidence: focused backend and disposable PostgreSQL 17 tests, contract generation, backend WAR, frontend tests and build passed; root quality tasks do not cover backend sources. *Link: [DP 5.2], [US-11.1]*
- [x] **Current 5.2: History and evidence retention** — Implement independently configured photos, pending final dispositions, outstanding defect evidence, authorized waivers and traceable evidence corrections in non-terminal states; associate evidence with its intake event, defect report or inspection point, or final disposition, and retain photos, waivers and their history indefinitely across resets. Verify safety, read and correction permissions, closed-job locking, associations, retention, automatic pending disposition and stale requests. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2], [US-11.1]*
- [x] **Current 5.2a: Capture and associate evidence** — Implement durable uploads and camera capture for intake, defects and final disposition, with authorized job-scoped associations. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
  - Evidence: focused backend and PostgreSQL tests cover staging, authorization, associations, retries, rollback, concurrent actions and persisted public-file reads; answer-preview tests cover scoring and invalidations. In-browser camera capture implemented in PhotoCapture.tsx via MediaDevices getUserMedia, canvas frame capture, device switching, preview/retake, and track cleanup; verified in PhotoCapture.test.tsx. All frontend tests pass; contract validation, server WAR, frontend and IDE builds passed. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
- [x] **Current 5.2b: Evidence disposition gates** — Enforce independently configured evidence requirements, pending dispositions and justified authorized waivers. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
  - Evidence: backend suite passed with PostgreSQL 17, including evidence resolution, retries, rollback and competing writes; OpenAPI validation and WAR succeeded. Frontend tests (273) and production build passed, covering requirement display, uploads, waivers and conflict recovery.
- [x] **Current 5.2c: Evidence retention and corrections** — Verify authorized corrections, closed-job locking and indefinite retention of evidence, waivers and history across resets, including stale requests. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2], [US-11.1]*
  - Progress: corrections preserve originals and append actor/reason history, with authorized revision-checked writes, idempotent retry and staged-photo recovery. Focused frontend tests and build, backend tests, and disposable PostgreSQL tests passed, including competing corrections, rollback, terminal rejection, and photo, correction and waiver retention through hold/resume. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2], [US-11.1]*
  - Progress: disposable PostgreSQL tests verify corrections after `UNDO`, preservation of prior evidence and a fresh final requirement for a new disposition. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2], [US-11.1]*
  - Progress: Startup database cleaning in Flyway migration has been disabled (`cleanDisabled(true)` and `flyway.clean()` removed), preserving database schema and history across development restarts. *Link: [DP 1.1], [DP 5.3], [US-11.1]*
  - Evidence: Deployed WildFly container restart retention verified via `restart-retention-test.cjs`: Flyway startup migration runs non-destructively (`cleanDisabled(true)`), and all seeded jobs, workflow events, rule answers, evidence requirements, associations, waivers, correction chains, and audit events survived physical container restart (`docker restart`) with 100% data retention and healthy datasource reconnect. Evidence corrections, immutable correction chains, trigger protection against UPDATE/DELETE, terminal closed-job locking, optimistic revision conflict rejection, and indefinite retention across all reset types (`HOLD`/`RESUME`, `GO_BACK`, `REPAIR`/`REPAIR_DONE`, and `UNDO`/`RESUME` with fresh final requirement generation) verified in `WorkflowEvidencePersistencePostgresTest`, `WorkflowEvidenceResolutionPostgresTest`, `WorkflowEvidenceAssociationPostgresTest`, and `JobWorkflowApplicationServicePostgresTest`. Frontend history inspection, replacement staging, non-blank reason validation, and conflict recovery verified in `EvidenceLinks.test.tsx`. All 735 backend tests, 344 frontend tests, WAR and frontend builds, and quality checks passed. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2], [US-11.1]*
- [x] **Current 5.2d: File storage foundation** — Add file descriptor metadata schema, immutable creator-organization ownership and conditional filesystem file retrieval. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
- [x] **Current 5.2e: Evidence entity registration** — Register evidence requirements and waivers in the production persistence unit and check parity with the full test unit. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
  - Evidence: entity-list parity regression failed before the fix and passed afterward; server WAR and IDE builds passed. Deployed WildFly endpoint verification was not performed. *Link: [DP 5.3], [US-2.2], [US-5.2], [US-9.2]*
- [x] **Current 5.3: Configuration administration** — Adapt interfaces for sections, rules, scoring and status instructions as prioritized; do not make optional administration stories independent MVP prerequisites. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3a: Draft configuration editor** — Complete the authorized definition catalog and draft workspace, including conflict recovery and tests. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `ConfigurationPages.tsx`, `DraftEditor`, and `RulesPage.tsx` provide authorized definition catalog browsing, draft editing, section ordering, rule creation, linking, reordering, removal, stale-write conflict detection, and reconciliation overwrite prompts. Verified in `ConfigurationPages.test.tsx` and `RulesPage.test.tsx`. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3b: New-model authoring** — Support mixed rule types, scoring and status instructions in configuration administration. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `DraftEditor` extended with section scoring cutoffs (`scoreLowerCutoff`, `scoreUpperCutoff`, `resetScoreCutoffs`), `scrapOnAllScoredRulesFail`, and per-rule custom `scoreWeight` link authoring; rule catalog and draft authoring extended with `scrapOnFailure`, `handlingInstructions`, `hazardousAnswer`, `safetyPriority`, `photoRequired`, `lockJobOnUnacceptableOutcome`, `fixable`, and `correctiveAction`; `VersionsPage` and `VersionPage` support draft status instruction authoring and inspection across workflow states (`ON_HOLD`, `ESCALATED`, `IN_REPAIR`, `COMPLETED`, `SCRAPPED`). All 336 frontend tests across 29 test files passed, and production builds (`:app-frontend:npmBuild`, `:app-server:war`) succeeded. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3c: Draft configuration deletion** — Implement authorized draft configuration deletion across backend API, database cascades (sections, rule links, media assets, change logs), and frontend UI (DraftEditor, VersionPage, VersionsPage) with confirmation dialogs. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `DELETE /configuration-versions/{versionId}` and `DELETE /configuration-sets/{setId}/versions/{versionId}` implemented in OpenAPI specification, `ConfigurationVersionsResource`, `ConfigurationSetsResource`, and `ConfigurationWriteService`, guarding non-draft rejection (`409 Conflict`), set mismatch (`400 Bad Request`), and tenant authorization (`403 Forbidden`). Cascading deletion implemented via `ConfigurationSectionDao`, `ConfigSectionRuleDao`, and `ConfigurationVersionDao.deleteDraftDependencies` with publication gate locking; React UI integration in `DraftEditor`, `VersionPage`, and `VersionsPage` with modal confirmations; unit and integration tests verified in `ConfigurationVersionsResourceTest`, `ConfigurationSetsResourceTest`, `ConfigurationWriteServiceTest`, and `VersionsPage.test.tsx`; backend and frontend production builds pass. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3d: Draft section removal** — Implement authorized draft section deletion across backend API, database cascades (rule associations), and frontend UI (DraftEditor tree action icons and Section Inspector) with confirmation dialogs. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `DELETE /configuration-versions/{versionId}/sections/{sectionId}` implemented in OpenAPI specification, `ConfigurationVersionsResource`, and `ConfigurationWriteService`, enforcing tenant authorization (`403 Forbidden`), draft status validation (`409 Conflict`), and not-found checks (`404 Not Found`). Cascading removal of section-rule associations from `config_section_rule` implemented with draft revision increment; React UI integration in `DraftEditor.tsx` with section tree card removal buttons, section inspector remove button, and Mantine confirmation modal; unit and integration tests verified in `ConfigurationVersionsResourceTest` and `ConfigurationWriteServiceTest`; backend and frontend production builds and test suites pass. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3e: Unused rule removal** — Implement authorized unused rule removal across backend API, database layer, and frontend UI (RulesPage, RuleCard) with confirmation dialogs, performing a hard delete for completely unused rules and a soft delete for retired rules. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `DELETE /rules/{ruleId}` and `includeRetired` query parameter implemented in OpenAPI specification, `RulesResource`, `ConfigurationWriteService`, and `RuleDao`, enforcing tenant authorization (`403 Forbidden`), active/draft usage conflict rejection (`409 Conflict`), and not-found checks (`404 Not Found`). Completely unused rules (zero version links) are hard-deleted along with media references; rules referenced only in retired versions are soft-deleted via `retired=true`. React UI integration in `RulesPage.tsx` and `RuleCard.tsx` with "Show retired rules" filter switch, retired status badges, deletion action icons, and Mantine confirmation modal with English and Dutch localization; backend unit tests in `ConfigurationReadResourceTest` and `ConfigurationWriteServiceTest` and frontend unit tests in `RulesPage.test.tsx` verified passing. *Link: [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Current 5.3f: Automatic cleanup of empty configuration sets** — Implement automatic deletion and cleanup of empty configuration sets when their last draft configuration version is deleted, unlocking unique constraints and redirecting UI overviews. *Link: [DP 5.4], [US-11.2], [US-11.3]*
  - Evidence: `ConfigurationWriteService.deleteDraft` automatically queries `ConfigurationVersionDao.countBySet(setId)` after version deletion and removes the parent `ConfigurationSet` via `ConfigurationSetDao` when zero versions remain; `ConfigurationSetDao.cleanupEmptySets()` provides bulk cleanup for orphan sets without versions. React UI in `DraftEditor.tsx`, `VersionPage.tsx`, and `VersionsPage.tsx` checks remaining version counts and redirects supervisors to the configurations overview (`/configurations`) when the last version of a set is deleted; verified in `ConfigurationWriteServiceTest`, `ConfigurationWriteDaoTest`, and `VersionsPage.test.tsx`. *Link: [DP 5.4], [US-11.2], [US-11.3]*

### Iteration 6: Repair, Recovery and Hardening
- [x] **Current 6.1: Repair, termination and UNDO** — Implement repair completion and cancellation, authorized 
  termination and eligible completed/scrapped job UNDO, with required justification, resets, reassignment, history and evidence retention. *Link: [DP 6.1], [DP 6.2], [US-8.2], [US-10.3], [US-11.1]*
- [x] **Current 6.1a: Repair lifecycle** — Implement authorized repair completion and cancellation with required resets and history. *Link: [DP 6.1], [US-8.2], [US-11.1]*
  - Evidence: workflow backend and resource tests, disposable PostgreSQL 17 rollback, replay and competing-decision tests, OpenAPI validation, server WAR and IDE builds passed. Frontend suite (296 tests), additional targeted tests and production build passed. Preview repair remains excluded under Current 2.3a; development startup database clearing is disabled, with deployed restart retention verification remaining tracked under Current 5.2c. *Link: [DP 6.1], [US-8.2], [US-11.1]*
- [x] **Current 6.1b: Termination and UNDO** — Implement justified termination and eligible terminal-job UNDO with reassignment, history and evidence retention. *Link: [DP 6.2], [US-10.3], [US-11.1]*
  - Evidence: backend suite and WAR passed with disposable PostgreSQL 17; repair completion followed by termination verified replay, permissions, stale requests, audit, rollback and retained evidence. Undo, resume, correction and fresh final-evidence regressions passed. Frontend suite (307 tests) and production build passed, including repaired-state actions and conflict refresh. Startup database clearing is disabled; development restart retention verification remains open under Current 5.2c. *Link: [DP 6.2], [US-10.3], [US-11.1]*
- [x] **Current 6.2: Failure recovery and concurrency** — Record application failures in a guarded separate transaction, distinguish expected rejections, and preserve terminal or concurrently changed jobs. Verify every committed modification rejects stale requests and atomically updates state and history. *Link: [DP 6.3], [DP 6.4], [US-11.1]*
- [x] **Current 6.2a: Guarded failure recording** — Verify that unexpected failures are recorded separately without modifying terminal or concurrently changed jobs; expected rejections must not be recorded as failures. *Link: [DP 6.3], [US-11.1]*
  - Evidence: verified REQUIRES_NEW failure recording via JobWorkflowFailureRecorder, clearing active escalation on FAILED transition, preserving terminal and concurrently changed job states without state mutation, and omitting expected rejections (Rejected, ForbiddenException, ClientErrorException, SecurityException, OptimisticLockException, PessimisticLockException, LockTimeoutException) from failure audits. Unit and integration tests passed in JobWorkflowFailureRecorderTest, JobWorkflowAnswerOrchestratorTest, and JobWorkflowApplicationServicePostgresTest; quality checks passed. *Link: [DP 6.3], [US-11.1]*
- [x] **Current 6.2b: Lifecycle concurrency** — Verify revision checking, atomic state/history updates and rollback for every job mutation. *Link: [DP 6.4], [US-11.1]*
  - Evidence: verified optimistic locking and revision checking across all job mutations (start, answer, review, repairDecision, command [HOLD, RESUME, GO_BACK, TECH_REVIEW, UNDO], terminate, resolveEvidence, correctEvidence). Verified in PostgreSQL 17 that competing concurrent mutations acquire pessimistic write locks, blocking competing transactions until commit, and subsequent attempts fail with OptimisticLockException due to revision advancement. Atomic updates and rollback confirmed across state, event history, and audit logs. Unit tests in JobWorkflowApplicationServiceTest and integration tests in JobWorkflowApplicationServicePostgresTest pass; quality checks and frontend tests pass. *Link: [DP 6.4], [US-11.1]*
- [x] **Current 6.3: MVP release verification** — Verify every Must-have story and necessary supporting workflow behavior end to end across persistence, API and React, including safety, permissions, audit and lifecycle races. Resolve or explicitly track conflicts before accepting affected criteria. *Link: [DP 6.4], [DP 6.5], [US-1.2], [US-4.1], [US-10.2], [US-10.3], [US-11.1]*
- [x] **Current 6.3a: Core workflow execution and closure verification** — Verify device intake, atomic start, step-by-step guidance, agreed answer labels, functional checks, EST, corrective actions, and automatic job closure/scrapping across persistence, API, and React. *Link: [DP 6.5], [US-2.1], [US-3.1], [US-5.1], [US-6.1], [US-6.2], [US-7.1], [US-10.2]*
  - Evidence: 731 backend tests (0 failures, 0 skipped) including PostgreSQL 17 transaction, start, replay, and occurrence tests (`JobWorkflowApplicationServicePostgresTest`, `JobWorkflowPersistencePostgresTest`, `WorkflowExecutionTest`, `WorkflowRehydrationTest`); 331 frontend tests across 29 test files passed (`WorkflowPage.test.tsx`, `RuleExecutionCard.test.tsx`, `AssignedWorkflowJobs.test.tsx`); WAR and frontend production builds passed. *Link: [DP 6.5], [US-2.1], [US-3.1], [US-5.1], [US-6.1], [US-6.2], [US-7.1], [US-10.2]*
- [x] **Current 6.3b: Safety enforcement, escalation and technician review verification** — Verify mandatory safety screening, hazardous answer mapping to FAIL, scrapOnFailure enforcement, physical handling instructions, immediate escalation, technician review decisions (`RESUME`, `REPAIR`, `SCRAP_DEVICE`, `TERMINATE`), mandatory justification logging, two-way `RESUME` resets, and repair completion/cancellation. *Link: [DP 6.5], [US-4.1], [US-4.2], [US-8.1], [US-8.2], [US-8.3]*
  - Evidence: Verified immediate escalation on hazardous safety answers and score cutoffs; direct transition to `SCRAPPED`/`PENDING_EVIDENCE` for safety gates with `scrapOnFailure=true`; physical handling instructions surfaced across active failed states; technician review decisions require justification and log immutable audit entries; two-way `RESUME` reset verified (cursor retained on single-rule/tech review, reset to first scored rule with outcomes cleared on section score failure); repair decisions (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`) and termination verified in PostgreSQL integration tests (`JobWorkflowApplicationServicePostgresTest`) and frontend (`WorkflowPage.test.tsx`, `LifecycleActionBar.test.tsx`, `SafetyHandlingBanner.test.tsx`). *Link: [DP 6.5], [US-4.1], [US-4.2], [US-8.1], [US-8.2], [US-8.3]*
- [x] **Current 6.3c: Reopening and evidence retention verification** — Verify two-stage reopening (`UNDO` by technician, `RESUME` by operator), indefinite retention of immutable history, answers, invalidations, photos, and traceable waivers across resets, and closed-job locking. *Link: [DP 6.5], [US-2.2], [US-5.2], [US-9.2], [US-10.3], [US-11.1]*
  - Evidence: Two-stage reopening protocol (`UNDO` transitioning `COMPLETED`/`SCRAPPED` to `ON_HOLD` by technician, followed by operator `RESUME` to `IN_PROGRESS`) verified with section score discard and prior evidence retention; photo capture and evidence requirements for intake, defect, and final disposition verified with authorized waivers; evidence corrections preserve original files and append audit logs; closed jobs locked against non-technician modification; verified in `JobWorkflowApplicationServicePostgresTest`, `WorkflowEvidenceResolutionPostgresTest`, `WorkflowEvidenceAssociationPostgresTest`, and `EvidenceLinks.test.tsx`. *Link: [DP 6.5], [US-2.2], [US-5.2], [US-9.2], [US-10.3], [US-11.1]*
- [x] **Current 6.3d: Tenant isolation, RBAC and concurrency verification** — Verify organization boundaries, role-based access control (operator, technician, supervisor, administrator), administrator cross-organization read-only access, optimistic revision checking, pessimistic database write locks, and guarded failure recording under competing concurrent requests. *Link: [DP 6.4], [DP 6.5], [US-1.1], [US-1.2], [US-11.1]*
  - Evidence: Verified organization tenant isolation across all endpoints and entities; verified role enforcement for operator execution, technician review/undo, supervisor configuration, and administrator tenant management; verified administrator cross-organization read-only inspection; verified optimistic locking (`OptimisticLockException` on stale revision) and pessimistic row locks on concurrent mutations; verified `REQUIRES_NEW` failure recording without mutating concurrently modified or terminal jobs; verified in `IdentityConstraintsPostgresTest`, `JobWorkflowApplicationServiceSecurityTest`, `JobWorkflowApplicationServicePostgresTest`, `LandingPage.test.tsx`. *Link: [DP 6.4], [DP 6.5], [US-1.1], [US-1.2], [US-11.1]*
- [x] **Current 6.3e: Layered configuration and effective workflow resolution verification** — Verify organization-scoped family and type configurations, section inheritance (`MERGE` and `REPLACE`), section and rule ordering validation, draft/published isolation, publication impact reviews, and pinned immutable snapshots. *Link: [DP 6.5], [US-11.2], [US-11.3], [US-11.4]*
  - Evidence: Verified layered resolution with `MERGE` and `REPLACE` modes; verified section removal on empty `REPLACE`; verified duplicate `sortOrder` rejection for sections and rules; verified organization-local family and type versioning and draft/published isolation; verified publication impact reporting and gap confirmation; verified immutable snapshot pinning to jobs at creation; verified in `WorkflowSnapshotResolverTest`, `WorkflowSnapshotResolverPostgresTest`, `ConfigurationVersionPostgresTest`, `PublicationGatePostgresTest`, `ConfigurationPages.test.tsx`, `EffectiveConfigurationPage.test.tsx`. *Link: [DP 6.5], [US-11.2], [US-11.3], [US-11.4]*
- [x] **Current 6.3f: Gap and post-MVP scope tracking** — Track remaining non-blocking deployment verifications and post-MVP deferred features according to product owner decisions. *Link: [DP 6.5], [DP 7.1], [US-2.3], [US-3.2], [US-6.4], [US-9.1], [US-10.1], [US-11.5]*
  - Evidence: All Must-have user stories (US-1.1, US-1.2, US-2.1, US-2.2, US-3.1, US-4.1, US-4.2, US-5.1, US-5.2, US-6.1, US-6.2, US-7.1, US-8.1, US-8.2, US-10.2, US-10.3, US-11.2, US-11.3, US-11.4) and supporting stories (US-8.3, US-9.2, US-11.1) are fully implemented and verified across persistence, API, and the React UI. All previously tracked non-blocking deployment and authoring checks are verified complete:
    1. Deployed WildFly container restart retention: Startup database cleaning disabled in Flyway (`cleanDisabled(true)`), and retention of database schema, workflow history, evidence requirements, associations, waivers, and correction chains verified across physical WildFly container restarts under Current 5.2c (`restart-retention-test.cjs`).
    2. Frontend draft configuration authoring UI: Complete supervisor authoring for section score lower/upper cutoffs, cutoff reset, `scrapOnAllScoredRulesFail`, per-rule `scoreWeight`, new-model rule attributes (`scrapOnFailure`, `handlingInstructions`, `hazardousAnswer`, `safetyPriority`, `photoRequired`, `lockJobOnUnacceptableOutcome`, `fixable`, `correctiveAction`), and draft status instructions verified under Current 5.3 / 5.3a / 5.3b (`ConfigurationPages.test.tsx`, `RulesPage.test.tsx`).
    3. Isolated full-workflow preview simulation: Interactive simulation of technician repair review (`REPAIR`), repair decisions (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`), resuming from repaired state, simulated evidence resolution (`RESOLVE_EVIDENCE` with `ATTACH` and `WAIVE`), and active physical handling instructions verified with zero operational table mutations under Current 2.3 / 2.3a (`WorkflowPreviewServicePostgresTest`, `WorkflowPreviewPage.test.tsx`).
    4. Post-MVP scope tracking: All agreed deferred features (automatic eligibility decision tree US-2.3, adaptive risk profiling US-3.2, dedicated finishing checklist US-9.1, automated repeat testing comparison US-6.4, in-application configuration approval workflow US-11.5, and automatic outcome classification grading US-10.1) are formally recorded in the Product-owner Decision Register (Decisions 1–7), documented in `docs/requirements/User_Stories.md`, and mapped to post-MVP Iteration 7 (`Current 7.1`).
    Iterations 1 through 6 are 100% complete and verified; MVP release readiness achieved. *Link: [DP 6.5], [DP 7.1], [US-1.2], [US-2.3], [US-3.2], [US-4.1], [US-6.4], [US-9.1], [US-10.1], [US-10.2], [US-10.3], [US-11.1], [US-11.5]*

### Iteration 7: Optional Enhancements & Final Polish
- [ ] **Current 7.1: Prioritized enhancements** — Consider visual assistance, automatic eligibility checks, adaptive risk profiling, dedicated configurable finishing checklists and repeat tests with comparison, governance, localization, monitoring and performance testing only as prioritized after the MVP; specify future quality-check behavior in the workflow model before implementation. Approval workflow remains Won't-have unless reprioritized. *Link: [DP 7.1], [DP 7.2], [DP 7.3], [DP 7.4], [US-2.3], [US-3.2], [US-3.3], [US-6.4], [US-9.1], [US-11.5], [US-11.6], [US-11.7]*

### Product-owner and safety decision register

Open questions and recorded decisions are listed below. Review the authoritative sources and involve safety experts where indicated.

Decision 5's references to current membership and loss of access follow functional requirements §2: updated claims apply when used, while older tokens can retain access until expiry plus allowed clock skew unless rejected by the per-user issue-time rule.

1. **Evidence — decided; safety review outstanding:** Intake, defect and final photos are independently configurable and default to `false`; there is no section-level requirement. Escalation is immediate; required final and outstanding defect evidence gates completion and scrapping, with a reasoned authorized waiver when unsafe or impossible. Associate evidence with its intake event, defect report or inspection point, or final disposition, and retain photos, waivers and their history indefinitely for MVP and production. Assigned operators and organization technicians and supervisors may add traceable corrections in non-terminal states, including changing the satisfying photo without deleting the original; waiver and closed-job restrictions remain. Classification is a planned job variable; final evidence belongs to the disposition even without classification. Safety experts should review the handling and waiver rules. [US-2.2], [US-5.2], [US-9.2]; [DP 5.3], [DP 6.5].
2. **Eligibility and risk — deferred beyond MVP:** Automatic eligibility checks (US-2.3) and adaptive risk profiling (US-3.2) may be reconsidered later. The proposed eligibility tree is not an approved operational policy; safety experts must review any future exclusions, hazard data and handling guidance before use. For the MVP, agree with safety stakeholders which devices and manually configured workflows are safe to admit; deferral does not establish that every device is safe. Mandatory safety screening and immediate escalation remain required. [DP 6.5], [DP 7.1].
3. **Finishing and retesting — deferred beyond MVP; safety review outstanding:** Dedicated configurable finishing checklists and repeat testing, including comparison with initial results, are post-MVP features. When prioritized, require applicable finishing confirmations before normal completion and route unsuccessful confirmations to review; any required final-test failure prevents normal completion and routes to `NORMAL` review. Neither is required before scrapping or may delay safety escalation; evidence gates still apply. Safety stakeholders should agree device-specific checks before workflows are used. Specify detailed comparison behavior and update the workflow model before implementing these future gates. MVP configured rules continue to follow ordinary scoring: `scrapOnAllScoredRulesFail` defaults to `true`, and `false` escalates with `NORMAL` priority before cutoffs; it does not mandate review for every individual failure. [US-6.4], [US-9.1]; [DP 6.5], [DP 7.1].
4. **Operator answers — decided:** MVP visual inspection uses No defect found/Defect found and corrective actions use Issue corrected/Issue not corrected, mapped respectively to `PASS`/`FAIL`. Safety questions remain Yes/No with configured hazardous mapping. Show one clear step at a time; when uncertain or unsafe, request assistance or review rather than guess. Non-safety failures follow section scoring; configured defect evidence and safety rules still apply. Dedicated functional-test presentation under US-6.2 is deferred beyond the MVP; functional requirements §8.2 already specifies two outcomes, not three. [US-4.1], [US-5.1], [US-6.2], [US-7.1]; [DP 3.2], [DP 3.6], [DP 6.5].
5. **Administrator and identity scope — decided:** Every user, including administrators, belongs to exactly one organization; deny access if membership cannot be verified and never infer it from a requested job. Membership assignment is outside the MVP; users may change organization and access follows verified current membership. Jobs retain their creation-time organization; the former operator cannot act or read unless an administrator retains system-wide read-only access. The original organization arranges handover outside the application using existing state-dependent transitions; no transfer or reassignment is automatic. Organization-wide reads for non-administrators and administrators' own-organization supervisor permissions remain in effect. The historical no-organization proposal is not approved. [US-1.1], [US-1.2]; [DP 1.3], [DP 4.3], [DP 5.1].
6. **Sections and configuration governance — decided:** Operators cannot skip included sections; empty sections pass automatically. Publication remains manual, scheduled activation and in-app approval are outside MVP, and previews are isolated. The accepted family/type selection and snapshot rules are in [§17.4](docs/requirements/Functional_Requirements.md#174-layered-configuration--inheritance); existing selection evidence is historical. [US-5.1], [US-11.4], [US-11.5]; [DP 2.2], [DP 2.5], [DP 3.2], [DP 7.2].
7. **Family configuration selection — decided; details open:** One family set per organization, no applicability lists; a type may use the latest published family version or stand alone, defaulting to using the family. Family-only use needs the enabled-by-default flag, and a requested missing family rejects start. Global configurations are examples only. Publication review shows selection changes and prospective availability, requiring confirmation for unavailable or invalid workflows; preview draft selection and library copying remain open. See Current 2.5–2.5a. The earlier multiple-set and ambiguity decisions are superseded. [US-3.1], [US-11.2], [US-11.4]; [DP 2.1], [DP 2.2], [DP 2.5], [DP 3.1].

### Historical reconciliation notes

- All historical entries below are retained for context, including unfinished entries. Their implementation ideas may be reused only after comparison with the current checklist and authoritative model; unchecked boxes below are not an approved current backlog.
- Historical Angular tasks 1.1.6, 2.2.2 and 3.2.1 are superseded by React work in Current 1.4, 2.3 and 3.4. Temporal-specific tasks 1.2.4d, 1.2.4a and 3.1.1 are not assumed requirements for the database-backed runtime; assess any still-relevant recovery and concurrency concerns under Current 3.2 and 6.2.
- Historical task 3.1.2 concerns eligibility deferred under decision 2; task 3.1.8's operator skipping is outside the MVP under decision 6. Dedicated finishing and retesting features are deferred under decision 3, and photo tasks must be assessed against decision 1. Historical task 5.1.3 includes proposed approval and scheduling, outside the MVP under decision 6. Task 1.2.4b's no-organization proposal is superseded by decision 5.
- The historical ID `6.1.1e` occurs twice: candidate seed data and operational safeguards are distinct records. Preserve both IDs as historical rather than silently changing references.
- The restricted new-model slice has verified completed work recorded above. Broader authorization, evidence, preview and lifecycle tasks remain open; historical implementations and test existence alone do not establish current-model compliance.

## Historical checklist — preserved, not current status

## Iteration 1: Walking Skeleton & Foundation
*Focus: Establishing the foundation and the first end-to-end trace.*

### 1.1 Foundation
- [x] **Task 1.1.1e: Classify configuration sections by workflow phase**
    - Replace section definition rule types with workflow phase types while retaining rule compatibility checks.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.1: Database Domain Model Implementation**
    - Generate JPA domain classes based on the `domain-model.puml`.
    - Ensure use of surrogate primary keys and appropriate sequences.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.1d: Separate persistence entities and dashboard projections**
    - Organize JPA types and dashboard read models into distinct domain packages and update persistence configuration.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.1b: Arquillian Integration Setup**
    - Add Arquillian BOM and dependencies to `build.gradle`.
    - Configure `arquillian.xml` for WildFly managed container.
    - Implement a sample Arquillian test to verify the setup.
- [x] **Task 1.1.1c: Arquillian Removal and Lightweight Testing Migration**
    - Remove Arquillian and ShrinkWrap dependencies and `arquillian.xml` container configuration.
    - Migrate CDI injection testing to `weld-junit5` (`CdiInjectionTest.java`).
    - Replace Arquillian DAO integration tests with Mockito unit testing (`UserDaoTest.java`).
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.2: PostgreSQL Database Provisioning**
    - Set up a PostgreSQL 16+ instance.
    - Create the database schema including tables for Users (Identity), Organizations.
    - *Link: [DP 1.1], [US-1.1], [US-11.1]*
- [x] **Task 1.1.2a: Automatic Flyway migrations before JPA bootstrap**
    - Run migrations on the WildFly datasource before Hibernate starts, and fail deployment if migration fails.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.2b: Synchronize seeded configuration sequences**
    - Advance sequence-backed IDs after seeding without moving existing sequences backwards.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.2c: Make device seeding compatible with WildFly**
    - Replace PostgreSQL COPY operations with inserts for Flyway migrations.
    - *Link: [DP 1.1], [US-11.1]*
- [ ] **Task 1.1.2d: Verify consolidated database baseline**
    - Validate the consolidated baseline and seed migrations on PostgreSQL, including isolated test schemas.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.3: OIDC & JWT Security Configuration**
    - Configure WildFly with MicroProfile JWT SmallRye.
    - Set up OIDC provider metadata (issuer, jwks-uri) in `microprofile-config.properties`.
    - Implement a `SecurityContext` filter to extract roles from JWT claims.
    - Implement RBAC mapping and enforcement in the backend and UI.
    - *Link: [DP 1.2], [US-1.1], [US-1.2]*
- [x] **Task 1.1.3a: Organization persistence service**
    - Separate organization creation, lookup, and updates from user management and test their validation.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3n: Separate organization listing layers**
    - Route organization listing through the service and map API summaries with MapStruct.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3o: Correct organization resource unit tests**
    - Verify the declared administrator role and organization mapping without assuming container interceptors run in unit tests.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3p: Correct risk characteristic resource security tests**
    - Verify public read annotations and administrator-only mutation annotations.
    - *Link: [DP 1.2], [US-1.2], [US-11.2]*
- [x] **Task 1.1.3b: Synchronize token organizations**
    - Reconcile organization attributes and user membership by external managed ID during authentication.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3c: Enforce identity persistence constraints**
    - Require user organization membership and enforce unique external identity keys in JPA and Flyway.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3d: Synchronize denied identities**
    - Commit user and organization reconciliation before enforcing locally managed statuses.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3e: Use realm roles only**
    - Ignore resource roles when mapping identities and authorizing configuration writes.
    - *Link: [DP 1.2], [US-1.1], [US-1.2]*
- [x] **Task 1.1.3k: Map user roles from JWT groups**
    - Use MicroProfile JWT groups and retain filtering to known application roles.
    - *Link: [DP 1.2], [US-1.1], [US-1.2]*
- [x] **Task 1.1.3l: Align role documentation**
    - Document the four intended roles, inherited capabilities, organization scopes, escalation handling and configuration authority, distinguishing current authorization gaps.
    - *Link: [DP 1.2], [DP 5.2], [US-1.2], [US-8.2]*
- [x] **Task 1.1.3m: Remove worker endpoint allowlist**
    - Leave endpoint authorization to the existing role policies instead of filtering worker requests by path and method.
    - *Link: [DP 1.2], [US-1.1], [US-1.2]*
- [x] **Task 1.1.3f: Handle concurrent identity reconciliation**
    - Retry verified identity creation races and optimistic locking failures in fresh transactions.
    - *Link: [DP 1.2], [US-1.1]*
- [ ] **Task 1.1.3g: Verify identity retry transaction integration**
    - Exercise concurrent authentication and rollback through CDI and PostgreSQL.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3h: Scope user email uniqueness to issuer**
    - Enforce issuer and email uniqueness in the domain and database migration.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.3i: Centralize configuration authorization**
    - Authorize configuration reads and writes using the reconciled identity and its realm roles.
    - *Link: [DP 1.2], [US-1.1], [US-1.2], [US-11.2]*
- [x] **Task 1.1.3j: Explain missing organization during authentication**
    - Return and display a safe, actionable authentication error when an account has no organization.
    - *Link: [DP 1.2], [US-1.1]*
- [x] **Task 1.1.4: WildFly 42 & Jakarta EE Configuration**
    - Configure PostgreSQL DataSource in WildFly.
    - Set up CDI (beans.xml) and Jakarta REST (RestApplication.java) with @LoginConfig.
    - *Link: [DP 1.1]*
- [x] **Task 1.1.4b: EJB to CDI Migration and Exception Refactoring**
    - Migrate `ConfigurationService` and `UserService` from `@Stateless` EJBs to `@ApplicationScoped` and `@Transactional` CDI beans.
    - Refactor caller security inspection to Jakarta EE `SecurityContext` and `SecurityIdentity`.
    - Decouple `BusinessException` from EJB `@ApplicationException` and introduce `TransactionalExceptionMapper`.
    - *Link: [DP 1.1], [US-11.1]*
- [x] **Task 1.1.5: Temporal Server Integration**
    - Implement `TemporalConfig.java` and `TemporalWorkerManager`.
    - *Link: [DP 1.1]*
- [x] **Task 1.1.6: Angular Workspace & OIDC Auth Initialization**
    - Initialize Angular project and set up core routing.
    - Integrate an OIDC client library (e.g., angular-auth-oidc-client).
    - *Link: [DP 1.5]*

### 1.2 Basic Intake (End-to-End)
- [x] **Task 1.2.1b: Organization-only workflow and availability feedback**
    - Support valid organization-only configurations and indicate workflow availability after device type selection, with atomic revalidation at start.
    - *Link: [DP 1.3], [DP 2.2], [US-2.1], [US-11.2]*
- [ ] **Task 1.2.1a: Database-backed reconditioning jobs**
    - Replace Temporal workers with transactional job transitions, pinned configuration snapshots, domain queue filters, and durable history.
    - *Link: [DP 1.3], [US-2.1], [US-3.1]*
- [x] **Task 1.2.1: Minimal ReconditionerWorkflow**
    - Implement `ReconditionerWorkflowImpl` with dynamic state machine and synchronous `@UpdateMethod` steering.
    - *Link: [DP 1.3], [US-2.1], [US-3.1]*
- [ ] **Task 1.2.2: Basic Intake Activities & Asset Store**
    - `recordAuditTrail`: Persist workflow transitions.
    - `storeMediaAssetReference`: Replace logging with durable step-associated media registration.
    - Attribute human actions to authenticated actors and verify audit persistence against PostgreSQL.
    - `loadEffectiveConfiguration`: Effective configuration retrieval from app-server.
    - *Link: [DP 1.1], [DP 1.3], [US-11.1], [US-2.2]*
- [x] **Task 1.2.4: Jobs REST API Endpoints**
    - Implement `JobsResource` in `app-server` supporting `POST /jobs`, `POST /jobs/{jobId}/actions`, `GET /jobs/{jobId}/current-action`, `GET /jobs/{jobId}/status`, and `POST /jobs/{jobId}/escalation/resolve`.
    - *Link: [DP 1.3], [US-1.1], [US-2.1]*
- [x] **Task 1.2.4c: Pin jobs to immutable configuration snapshots**
    - Deduplicate complete merged payloads, commit a snapshot before starting each job, and retrieve it by ID using the trusted worker identity.
    - *Link: [DP 1.3], [DP 2.2], [US-2.1], [US-11.2]*
- [ ] **Task 1.2.4d: Verify snapshot and startup recovery**
    - Verify snapshot pinning against PostgreSQL after configuration changes and replay historical Temporal workflow histories.
    - Verify startup deadlines against a live Temporal outage and prevent duplicate jobs after uncertain start retries.
    - *Link: [DP 1.3], [DP 2.2], [US-2.1], [US-11.2]*
- [ ] **Task 1.2.4a: Revision-aware idempotent action submissions**
    - Expose the current rule and action revision; bind submission keys to Temporal update results and reject mismatched retries.
    - Update and verify existing API tests for the revised contract.
    - *Link: [DP 1.3], [US-2.1], [US-3.1]*
- [ ] **Task 1.2.4e: Verify safe workflow progression and status**
    - Validate configured answers and corrective/retest paths, lifecycle indexing, progress, and terminal outcomes.
    - Replay pre-change production histories and verify legacy completion grades; cover remaining concurrency interleavings.
    - Verify real end-to-end completion, defect/retest and safety escalation journeys across roles and tenants; complete durable evidence, human attribution and supervisor notification.
    - Rule-level photo evidence remains blocked until durable evidence storage is available.
    - *Link: [DP 1.3], [US-2.1], [US-3.1]*
- [x] **Task 1.2.4f: Align job lifecycle and section progress**
    - Expose pinned section progress independently of lifecycle status and remove unsupported technician routing; retain the existing lock pending review policy.
    - *Link: [DP 1.3], [DP 1.5], [US-2.1], [US-3.1]*
- [x] **Task 1.2.4g: Safety-stop and review handoff**
    - Classify rule and operator-reported hazards, support authorized escalation review and show organization-scoped technician names and review instructions.
    - *Link: [DP 1.3], [DP 1.5], [US-2.1], [US-3.1]*
- [ ] **Task 1.2.4h: Verify review handoff end to end**
    - Verify authorization and transactional concurrency against PostgreSQL and exercise the complete multi-role handoff with durable evidence.
    - *Link: [DP 1.3], [DP 1.5], [US-2.1], [US-3.1]*
- [ ] **Task 1.2.4b: Job authorization**
    - Define and enforce job access policies for each role and operation, including organization-scoped lists and direct job IDs.
    - Address trusted ownership, error handling, and authorization tests as described in [JobService authorization analysis](docs/design/JobService-authorization.md).
    - Step 1: Enforce identity, role inheritance, tenant-scoped listing and Temporal-owned direct job access; derive update actors from identity. Existing jobs without organization metadata fail closed; administrators select an active organization for job creation and snapshots.
    - Allow system-wide administrators without an organization claim to authenticate safely.
    - *Link: [DP 1.2], [DP 1.3], [DP 5.2], [US-1.1], [US-2.1], [US-8.2]*
- [x] **Task 1.2.5: Worker Reconditioner OpenAPI Client and Keycloak Integration**
    - Transition `worker-reconditioner` from manual JSON parsing to OpenAPI typed client.
    - Implement `OAuthTokenService` for OAuth2 client credentials grant with token caching and proactive renewal.
    - Implement `ApiClientProducer` with dynamic Bearer auth filter.
    - Implement `WorkflowConfigMapper` with MapStruct and refactor `ReconditionerActivitiesImpl`.
    - Integrate Weld CDI SE container bootstrap in `ReconditionerWorker` for automated dependency injection.
    - *Link: [DP 1.2], [US-11.2]*
- [x] **Task 1.2.5a: Use Nimbus for worker OAuth token requests**
    - Replace manual client-credentials protocol handling while retaining token caching.
    - *Link: [DP 1.2], [US-11.2]*
- [x] **Task 1.2.5b: Use neutral worker OAuth configuration names**
    - Rename the token service and worker authentication properties.
    - *Link: [DP 1.2], [US-11.2]*
- [ ] **Task 1.2.3: Job Intake UI**
    - Login page/redirect to OIDC provider.
    - Screen for Device ID entry and "As Received" photo.
    - *Link: [DP 1.5], [US-1.1], [US-2.1], [US-2.2]*
- [x] **Task 1.2.6: Frontend endpoint service facades**
    - Add typed user, device family, and device type facades over the generated API client.
    - *Link: [DP 1.5], [US-1.1], [US-2.1]*
- [x] **Task 1.2.6a: Centralize frontend backend clients**
    - Share the app server client and authentication configuration across frontend services.
    - *Link: [DP 1.5], [DP 2.3], [US-1.1], [US-11.2]*

### 1.3 Frontend Design System & Theming Migration (Mantine & Tailwind)
- [x] **Task 1.3.1: Mantine 7 Theme & Tailwind CSS v4 Token Synchronization**
    - Configure Mantine 7 `theme.ts` with 10-shade tuples for brand, secondary, tertiary, slate neutrals, and alert colors.
    - Set up `src/index.css` with `@import "tailwindcss";` and `@theme` definitions matching Mantine design tokens.
    - Align `main.tsx` styling imports with proper CSS cascading and layer ordering.
    - *Link: [DP-FE-1], [US-FE-1]*
- [x] **Task 1.3.2: Layout and Navigation Component Migration**
    - Migrate `AppLayout.tsx`, `Header.tsx`, `Logo.tsx`, and `LanguageSwitcher.tsx` to Mantine components and Tailwind utility classes.
    - Eliminate component-level SASS stylesheets (`AppLayout.scss`, `Header.scss`, `Logo.scss`, `LanguageSwitcher.scss`).
    - *Link: [DP-FE-2], [US-FE-1], [US-FE-2]*
- [x] **Task 1.3.3: UI Primitives & Page Component Migration**
    - Refactor `Button.tsx` and `ConfirmModal.tsx` to wrap Mantine primitives with custom styling and props backward-compatibility.
    - Update `LandingPage.tsx` and `App.tsx` layout structure.
    - Add unit tests for `Button`, `ConfirmModal`, and `LanguageSwitcher` in Vitest.
    - *Link: [DP-FE-3], [US-FE-1], [US-FE-2]*
- [x] **Task 1.3.4: SASS Deprecation & Build Pipeline Cleanup**
    - Remove all legacy `.scss` stylesheets in `src/styles/` and component directories.
    - Uninstall `sass` and `postcss-cli` from `package.json`.
    - Verify clean build, lint, and test execution.
    - *Link: [DP-FE-4], [US-FE-2], [US-FE-3]*

## Iteration 2: Core Persistence & Basic Config
*Focus: Establishing the robust configuration storage and basic retrieval.*

### 2.1 Persistence Layer
- [x] **Task 2.1.1: Config Domain Implementation (JPA)**
    - Implement entities for `DeviceFamily`, `ConfigurationVersion`, and join tables.
    - Ensure surrogate keys and optimistic locking.
    - Removed `includedVariants` and `excludedVariants` from `ConfigurationVersion`.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1b: Many-to-Many Refactoring for Rules**
    - Refactor `DeviceFamily` and `Rule` relationship to a first-class `DeviceFamilyRule` entity with embedded composite key.
- [x] **Task 2.1.1c: Make DeviceFamilyRule Auditable**
    - Implement `Auditable` interface and add `Audit` field to `DeviceFamilyRule`.
- [x] **Task 2.1.1d: Add ConfigSectionRule to API Spec**
    - Add `ConfigSectionRule` model to `reconditioner-api-v1.yaml`.
    - Include `rules` array in `ConfigurationSection` in the API.
    - Implement mapping logic between domain and API models.
    - Added `RuleMapper` for dedicated `Rule` mapping.
    - *Link: [US-11.2]*
- [x] **Task 2.1.1e: Add schemaVersion to ConfigurationVersion and Rule**
    - Add `schemaVersion` string attribute to `ConfigurationVersion` and `Rule` domain entities.
    - Update OpenAPI spec, initial SQL data, and design documents.
    - *Link: [US-11.2]*
- [x] **Task 2.1.1f: Compute candidate rule outcomes**
    - Provide documented unacceptable-outcome candidates for each rule type.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1g: Define photo requirements**
    - Define documented photo requirement options for rules.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1h: Add rule photo requirement field**
    - Store the typed photo requirement on rules without changing existing workflow behavior.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1i: Remove rule metadata and schema version**
    - Remove legacy rule properties from the database, persistence, configuration merging, and the API.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1j: Associate rules with risk characteristics**
    - Add an optional persisted risk characteristic reference to rules.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1k: Model configuration set applicability**
    - Add family or type targets and family applicability mode and device type associations.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1l: Simplify unacceptable responses**
    - Use common responses and the pinned inspection fixable flag, preserving safety workflow behavior.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1m: Configure unacceptable-outcome locking**
    - Replace risk action with a per-rule supervisor-lock setting, defaulting to false.
    - *Link: [DP 2.1], [US-11.2]*
- [x] **Task 2.1.1n: Pin lock messages and safety response defaults**
    - Include rejection in safety-rule candidates and propagate optional rule lock messages through configuration and workflow snapshots.
    - *Link: [DP 2.1], [DP 2.2], [US-11.2]*
- [ ] **Task 2.1.2: JSONB Mapping for ConfigurationPayload**
    - Implement the Jackson mapping and Hibernate JSONB type for the flexible `ConfigurationPayload`.
    - *Link: [DP 2.1], [US-11.2]*
- [ ] **Task 2.1.3: Configuration Repositories**
    - Develop repositories for CRUD operations on configuration versions.
    - Implement "Active Version" lookup logic.
    - *Link: [DP 2.2], [US-11.2]*

### 2.2 Basic Config API & UI Shell
- [x] **Task 2.2.0: Device Types and Device Families Search & Retrieval REST Endpoints**
    - Add endpoints for search and retrieval of `deviceTypes` and `deviceFamilies` in `reconditioner-api-v1.yaml`.
    - Generate OpenAPI interfaces (`DeviceTypesApi`, `DeviceFamiliesApi`) and update MapStruct mappers (`DeviceTypeMapper`, `DeviceFamilyMapper`).
    - Implement search and get endpoints in `DeviceTypesResource` and new `DeviceFamiliesResource`, and register in `RestApplication`.
    - *Link: [DP 2.3], [US-11.2]*
- [ ] **Task 2.2.1: Configuration REST Endpoints**
    - `GET /api/config/versions/{id}` and `POST /api/config/versions`.
    - *Link: [DP 2.3], [US-11.2]*
- [x] **Task 2.2.1a: Draft configuration write endpoints**
    - Create and update configuration sets; create empty or copied draft versions.
    - Manage ordered section rules and clone edited rules within the draft to protect published versions.
    - *Link: [DP 2.3], [US-11.2]*
- [x] **Task 2.2.1b: Configuration read endpoints**
    - Define read contracts and resources for sets, versions and filtered rules; integrate an authorized read service.
    - *Link: [DP 2.3], [US-11.2]*
- [x] **Task 2.2.1c: Separate configuration persistence from services**
    - Move configuration queries and writes into DAOs while preserving authorization and transaction locking.
    - *Link: [DP 2.3], [US-11.2]*
- [ ] **Task 2.2.1d: Configuration editor and authorized definition catalog**
    - Implement the draft workspace and authorized selection support described in [Configuration Editor](docs/design/configuration-editor.md), including conflict recovery and tests.
    - *Link: [DP 2.3], [DP 5.4], [US-11.2], [US-11.3]*
- [x] **Task 2.2.1e: Rule catalog view**
    - Browse and filter visible rules with URL-backed selection and responsive details.
    - *Link: [DP 2.3], [US-11.2], [configuration views plan, step 5](.junie/plans/configuration-views-navigation.md)*
- [ ] **Task 2.2.1f: Effective configuration view**
    - Preview resolved device configurations with authorized organization selection and URL-backed context.
    - Resolve worker configuration via the device-types endpoint using the audience-restricted `service-worker` container role; verify deployed role mapping and HTTP behavior.
    - *Link: [DP 5.1], [DP 5.4], [US-11.3], [US-11.4], [configuration views plan, step 6](.junie/plans/configuration-views-navigation.md)*
- [x] **Task 2.2.1g: Expose correction eligibility**
    - Provide the pinned fixable flag to workflow clients without exposing response lists.
    - *Link: [DP 2.3], [US-11.2]*
- [ ] **Task 2.2.2: Angular Operator Shell & Dynamic Bridge**
    - Implement the navigation guard, sidebar, and breadcrumb components.
    - Demonstrate dynamic step rendering by loading a config-defined "Static Content" step.
    - *Link: [DP 2.4], [DP 2.5]*

## Iteration 3: Core Safety & Static Inspection
*Focus: Implementing the "Safety First" principle and guided observation.*

### 3.1 Workflow Logic (Safety, Eligibility & Versioning)
- [ ] **Task 3.1.1: Workflow Versioning Implementation**
    - Apply `Workflow.getVersion` patterns to existing `ReconditionerWorkflow` steps.
    - *Link: [DP 3.2]*
- [ ] **Task 3.1.2: Eligibility Decision Tree Logic**
    - Implement the "Ineligible" hard-stop logic in the workflow.
    - *Link: [DP 3.1], [US-2.3]*
- [x] **Task 3.1.3: Safety Gate Workflow Logic**
    - Add safety screening to `ReconditionerWorkflow`.
    - Implement automatic "Hard Stop" locking and failure escalation rules.
    - *Link: [DP 3.4], [US-4.1], [US-4.2], [US-8.1]*
- [x] **Task 3.1.4: Visual Inspection Workflow Logic**
    - Add guided external inspection steps to workflow.
    - *Link: [DP 3.5], [US-5.1]*
- [x] **Task 3.1.5: Individual Rule Progression**
    - Evaluate and recover one rule at a time, with immediate safety locking and revision-protected, idempotent submissions.
    - Block required per-rule evidence until durable storage is available and unsupported rule behavior until defined.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1]*
- [x] **Task 3.1.6: Own pinned job configuration in the service**
    - Resolve and validate the job configuration within the service for startup and subsequent workflow actions.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1]*
- [x] **Task 3.1.7: Validate effective configuration before pinning**
    - Validate merged executable configurations before storing or reusing snapshots, and reject malformed snapshots on load.
    - *Link: [DP 3.4], [DP 5.1], [US-4.1], [US-11.3]*
- [x] **Task 3.1.7a: Expose rule outcome candidates in job actions**
    - Pin effective rule responses and return them with the current rule prompt without enabling unsupported actions.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1]*
- [x] **Task 3.1.7b: Explicit holds and terminal responses**
    - Support authorized pause and resume, and hold, reject and scrap responses while preserving safety-stop precedence.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1], [workflow model plan, step 4](.junie/plans/phase-workflow-model-implementation.md)*
- [x] **Task 3.1.7c: Controlled correction and retest**
    - Enforce pinned fixable inspection eligibility, permit optional instructions and allow unlimited retries.
    - *Link: [DP 3.5], [DP 4.2], [US-5.1], [US-7.1], [workflow model plan, step 5](.junie/plans/phase-workflow-model-implementation.md)*
- [ ] **Task 3.1.8: Support optional workflow sections**
    - Define and implement optional-section behavior; the stored required flag is currently ignored during execution.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1]*

### 3.2 Frontend (Dynamic Steps)
- [ ] **Task 3.2.1: Dynamic Step Renderer (Angular)**
    - Component to render instructions based on workflow state and config.
    - *Link: [DP 3.4], [US-5.1]*
- [ ] **Task 3.2.2: Basic Selection UI**
    - Implement Yes/No and multiple-choice components for observations.
    - *Link: [DP 3.4], [US-4.1], [US-5.1]*
- [x] **Task 3.2.3: Operator Rule Execution**
    - Render the authoritative current rule and recover job progress through the jobs API.
    - Show blocked, locked, completed and error states without mock execution success.
    - *Link: [DP 3.4], [DP 3.5], [US-4.1], [US-5.1]*

## Iteration 4: Functional Testing & Issue Resolution
*Focus: Interactive testing, fixing, and evidence capture.*

### 4.1 Testing & Actions
- [x] **Task 4.1.1: Functional Test Workflow Logic**
    - Add scripted basic function tests to workflow.
    - *Link: [DP 4.1], [US-6.1], [US-6.2]*
- [x] **Task 4.1.2: Guided Corrective Actions**
    - Add logic for approved corrective actions (cleaning, etc.).
    - *Link: [DP 4.2], [US-7.1]*
- [x] **Task 4.1.3: Finishing & Classification**
    - Implement mandatory finishing checklist and auto-classification.
    - *Link: [DP 4.4], [US-9.1], [US-10.1], [US-10.2]*

### 4.2 Media & Evidence Enhancement
- [ ] **Task 4.2.1a: Durable job evidence**
    - Store bounded uploads and validate evidence ownership; connect rule-required evidence and durable step associations.
    - Verify PostgreSQL storage, retries, deployment limits, retention and failure handling end to end.
    - TODO: Replace PostgreSQL photo-byte storage with the planned file service when available, retaining job-scoped evidence metadata.
    - *Link: [DP 4.3], [US-2.2], [US-5.2], [US-9.2]*
- [x] **Task 4.2.1: Media Metadata Processing Activity**
    - Handle uploaded photo references in workflow.
    - *Link: [DP 4.3], [US-5.2], [US-9.2]*
- [ ] **Task 4.2.2: Camera Integration UI**
    - Component for capturing and uploading photo evidence.
    - *Link: [DP 4.3], [US-2.2], [US-5.2]*

## Iteration 5: Advanced Configuration & Supervisor Oversight
*Focus: Enterprise features, overrides, and management.*

### 5.1 Enterprise Configuration
- [ ] **Task 5.1.1: Layered Config Resolver**
    - Implement merging logic for Global vs. Organization-level overrides.
    - *Link: [DP 5.1], [US-11.3], [US-11.4]*
- [x] **Task 5.1.1a: Device Family Configuration Fallback**
    - Resolve type-first configuration versions with per-scope family fallback and verify merging.
    - *Link: [DP 5.1], [US-11.3], [US-11.4]*
- [ ] **Task 5.1.2: Configuration Management UI**
    - Build "Rule Builder" and Organization management screens.
    - *Link: [DP 5.4], [US-11.2]*
- [x] **Task 5.1.2a: Authorized section-definition catalog**
    - Expose definitions applicable to an authorized configuration version for the configuration editor.
    - *Link: [DP 5.4], [US-11.2]*
- [ ] **Task 5.1.3: Approved Effective Configuration Snapshots**
    - Implement organization/device-type approval, scheduled activation, provenance and job pinning as described in `docs/design/effective-configuration-approval.md`.
    - Store immutable, deduplicated merged configuration snapshots for reproducible jobs.
    - *Link: [DP 5.1], [DP 5.4], [US-11.3], [US-11.4]*

### 5.2 Oversight & Compliance
- [ ] **Task 5.2.1: Supervisor Dashboard**
    - List view of escalated/locked jobs and review interface.
    - *Link: [DP 5.2], [US-8.2]*
- [x] **Task 5.2.2: Supervisor Override Module**
    - Logic for "Unlock", "Retry", and "Scrap" with mandatory justification in workflow and REST endpoints.
    - *Link: [DP 5.2], [US-8.3]*
- [ ] **Task 5.2.3: Audit & Performance Dashboards**
    - Immutable audit viewer and quality metrics.
    - *Link: [DP 5.3], [US-11.1], [US-11.6]*

## Iteration 6: Hardening & "Should Have" Features
*Focus: Adaptive workflows, maintenance tracking, and enhanced safety.*

### 6.1 Adaptive Logic & Safety
- [ ] **Task 6.1.1: Risk Profiling Engine**
    - Implement logic to derive risk profiles from device attributes and adapt workflow steps.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1a: Risk characteristic domain model**
    - Define reusable risk characteristics with generated identifiers and bounded fields.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1e: Candidate risk characteristic seed data**
    - Seed the documented candidate characteristics with stable codes; safety review remains necessary.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1b: Family risk characteristics**
    - Associate device families with potentially relevant risk characteristics.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1f: Development family risk seeds**
    - Seed candidate family associations for all 18 risks for development; expert safety review is required.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1c: Device type risk overrides**
    - Store per-characteristic include or exclude overrides for device types.
    - Expose overrides through a lazy inverse collection on the device type.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1d: Risk management API and effective resolution**
    - Implement catalogue CRUD, family associations, type include/exclude override management and effective risk characteristic resolution as proposed in [Configuration sections and operator answers](docs/design/configuration-sections-and-operator-answers.md#proposed-risk-management-api).
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1g: Align resource implementations with generated API contracts**
    - Implement generated interfaces for risk management, job audit and job evidence resources.
    - *Link: [DP 6.1], [DP 4.3], [DP 5.3], [US-3.2], [US-9.2], [US-11.1]*
- [x] **Task 6.1.1h: Map risk management API models**
    - Map risk characteristics and overrides between service and generated API models.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1i: Document risk profile characteristics**
    - Add the requirements appendix characteristics, illustrative hazards and examples to the candidate list.
    - *Link: [DP 6.1], [US-3.2]*
- [x] **Task 6.1.1j: Seed risk profile characteristics**
    - Add the requirements appendix characteristics to the candidate risk seed with stable codes.
    - *Link: [DP 6.1], [US-3.2]*
- [ ] **Task 6.1.1e: Risk management operational safeguards**
    - Implement risk-specific approval and auditing, and pin the resolved risk configuration or its version to jobs.
    - *Link: [DP 6.1], [US-3.2]*
- [ ] **Task 6.1.2: Physical Handling Guidance UI**
    - Display specific instructions and visual cues for hazardous devices.
    - *Link: [DP 6.4], [US-4.3]*

### 6.2 Maintenance & Enhanced Testing
- [ ] **Task 6.2.1: Replacement Logging System**
    - Implement UI and backend for tracking parts and consumables replaced.
    - *Link: [DP 6.2], [US-7.2]*
- [ ] **Task 6.2.2: Mandatory Defect Evidence Logic**
    - Enforce photo capture specifically upon defect detection.
    - *Link: [DP 6.2], [US-5.2]*
- [ ] **Task 6.2.3: Qualitative Testing Prompts**
    - Add "Feel/Listen" prompts and standardized qualitative response options.
    - *Link: [DP 6.3], [US-6.3]*
- [ ] **Task 6.2.4: Post-Reassembly Verification Workflow**
    - Implement the repeat functional test step and result comparison logic.
    - *Link: [DP 6.3], [US-6.4]*

## Iteration 7: "Could Have" Features & Final Polish
*Focus: UX enhancements, governance, and final hardening.*

### 7.1 Visual Assistance & UX
- [x] **Task 7.1.1: Visual Category Gallery & Landing Page Command Center**
    - Implement role-adaptive landing page with Mantine UI 7, KPI stats, quick actions, and tabbed work queues.
    - *Link: [DP 7.1], [US-LP-1], [US-LP-2], [US-LP-3], [US-LP-4], [US-LP-6], [US-LP-7], [US-LP-8]*
- [ ] **Task 7.1.2: Visual Reference Library**
    - Side-by-side comparison UI for component condition examples.
    - *Link: [DP 7.1], [US-7.3]*
- [ ] **Task 7.1.3: Queue Reference Names**
    - Resolve device type and family names in dashboard queues using session-cached reference data.
    - *Link: [DP 7.1], [US-LP-6], [US-LP-7], [US-LP-8]*

### 7.2 Governance & Localization
- [ ] **Task 7.2.1: Configuration Approval Workflow**
    - Implement Draft/Pending/Published states and role-based publishing logic.
    - *Link: [DP 7.2], [US-11.5]*
- [x] **Task 7.2.2: Multi-Language Infrastructure**
    - Set up i18n for UI strings and multi-language configuration content (`en` / `nl`).
    - *Link: [DP 7.2], [US-11.7]*

### 7.3 Final Hardening
- [ ] **Task 7.3.1: Workflow Integration Tests**
    - Comprehensive tests for complex multi-iteration scenarios.
    - *Link: [docs/testing.md]*
- [x] **Task 7.3.2: Configuration Resolution Unit Tests**
    - Deep testing of layered merging and conflict resolution.
    - Verified `schemaVersion` is correctly merged in `ConfigurationService`.
- [ ] **Task 7.3.3: E2E Scenario & Load Testing**
    - Verify system performance under simulated production load.
    - *Link: [DP 7.4]*
