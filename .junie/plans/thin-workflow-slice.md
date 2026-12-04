# Thin workflow slice

This is the reconstructed plan, not a verbatim recovery. The authoritative execution status is tracked in `.junie/plans/recover-thin-workflow-slice.md`.

## Scope and decisions

Use a separate new-model core and separate endpoints; do not expose incomplete functionality. Resolve and pin a published effective configuration, start a job atomically, execute ordered rules, escalate hazardous safety answers immediately, calculate section scores and finish or scrap as specified in `docs/design/workflow-model.md`. Reject configurations requiring evidence or linked instructional media at start until support exists. Organization overrides win for duplicate rule keys under `MERGE`; reject overrides ambiguous across repeated global occurrences.

The restricted slice has been verified with its feature flag enabled but is disabled by default. Legacy child-only writes do not uniformly advance revisions; legacy mutation paths reject new-model jobs. The original detailed plan was unavailable in the retained conversation. The saved `phase-workflow-model-implementation.md` is an older plan and is not authoritative for this slice.

Assistance/review, hold, reassignment, `GO_BACK`, evidence capture and advanced recovery belong to later slices. Existing API compatibility and legacy migration are not required by current development guidelines; do not infer new-model behavior from old workflows.

## Technical design

Reuse configuration hierarchy and occurrence-aware `WorkflowSnapshotResolver`, and enforce published-source immutability across reachable writes, consistent gated selection, final merged validation and immutable snapshot pinning. Adapt `ConfigurationWriteService` and `ConfigurationVersionDao` using `docs/design/configuration-publication-protocol.md`; verify database transaction behavior instead of assuming service checks protect shared definitions.

Connect `domain/workflow/WorkflowExecution` to snapshot identities and persisted state via an authorized application service. Map raw answers according to the pinned rule configuration; atomically record outcomes, status and cursor with `WorkflowRuntimePersistence`, and ensure all job modifications that can race with new-model commands participate in job-wide revision protection. Do not rely on its caller-authorization assumption. Verify rehydration and exact scoring against the authoritative model before exposing the engine.

Define a separate OpenAPI contract in `app-server/src/main/api-spec/reconditioner-api-v1.yaml`; generate interfaces and models, then implement resource, service and repository integration following existing `JobsResource`/`JobService` patterns. Adapt `app-frontend/src/pages/workflow/WorkflowPage.tsx` and its services for the new contract, retaining the frontend structure. Existing paths must not mutate new-model jobs without the same safeguards; remove or restrict conflicting paths where appropriate.

## Delivery and verification

1. Secure configuration publication and snapshot selection: complete shared-source immutability, merged validation, selection precedence and ambiguity/evidence rejection. Test publication and selection concurrency and snapshot persistence against PostgreSQL.
2. Connect execution to atomic job persistence: integrate pinned snapshots, occurrence identities, answer mapping, rehydration, authorization, revision protection and rollback. Test execution and concurrent writes against PostgreSQL.
3. Expose separate workflow endpoints: update OpenAPI and generated code, implement mappings and restrict conflicting paths. Test validation, authorization, evidence rejection, stale revisions and responses.
4. Connect the workflow screen and verify the slice: adapt services and screen, handle rejected and stale requests and errors, and run frontend and end-to-end integration checks.

Maintain `tasks.md` with existing story and plan links and record verified progress and blockers here. Mark checklist items complete only when their full acceptance criteria are met; resolve authoritative specification conflicts with the user rather than guessing.

## Progress

- All four plan steps are complete for the restricted slice. The separate API remains disabled by default; assistance, review and evidence are deferred.
- Current application rule edits use copy-on-write; draft rule replacement now preserves its risk characteristic. Focused `ConfigurationWriteServiceTest` and the IDE build passed.
- The resolver validates effective sections after merging. There is no publication API; the new-model API remains disabled by default.
- Effective resolution now rejects a merged workflow with no executable rules, including a replacement that removes the final rule; empty sections remain permitted. The regression failed before the fix, and the focused resolver tests, backend test task and IDE build passed.
- PostgreSQL 17 publication-gate tests passed for both transaction orderings and committed-version visibility, as did `ConfigurationVersionPostgresTest`; the isolated database required the baseline's `ra` role. These test DAO transactions, not the complete publication-to-snapshot flow or snapshot persistence concurrency.
- Application rule edits are copy-on-write and section definitions have no reachable in-place editor; other shared referenced risk data is protected as described below. Media-bearing configurations are excluded.
- PostgreSQL resolver integration tests now exercise actual snapshot selection and persistence against publication through `ConfigurationWriteService` in both orderings. Both passed with caller-managed transactions, not CDI interception.
- Risk updates and deletes acquire the publication gate and reject references from published or retired configurations; PostgreSQL tests cover both publication/update orderings.
- The complete backend test task passed against PostgreSQL 17 after correcting a stale migration-count expectation and a legacy integration fixture; the IDE build passed.
- Source format 3 retains referenced risk-characteristic fields rather than only their ID; the complete backend test task passed again with PostgreSQL enabled. Reject configurations with linked instructional media until media support is implemented, as clarified by the user.
- Media rejection is implemented and tested for selected configuration and rule associations, including overridden sources; the full backend suite passed against PostgreSQL after this change.
- Step 2: added linear execution replay, authorized start/answer operations and guards on legacy mutation services. PostgreSQL tests cover persisted replay, authorization, rollback, stale commands and competing legacy writes; identity is mocked and transactions are caller-managed.
- Post-rollback failure handling records errors and protects changed or terminal jobs; unchanged corrupt jobs become `FAILED`. The WildFly/PostgreSQL harness verified rollback and separate CDI/JTA failure recording, including the fixed checked commit-time rollback exception.
- Separate start, answer and reload API endpoints are defined in OpenAPI and guarded by a disabled-by-default feature flag. PostgreSQL-backed resource tests cover persisted responses, organization isolation, stale revisions and evidence/media rejection; isolated WildFly HTTP tests exercised flag behavior, start, reload, stale answer and rollback/failure.
- The frontend workflow screen, idempotent start recovery and separate assigned-job dashboard listing are implemented. Chrome verified search, start, answer, full refresh, listing, stale requests and failure handling against isolated WildFly and PostgreSQL using test identity; 201 frontend tests, the production build and the complete PostgreSQL-backed backend suite passed. The browser test observed 403 on a separate legacy escalations request and 404 on dashboard KPI requests.
