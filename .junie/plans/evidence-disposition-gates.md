---
sessionId: session-261206-233359-14a7
---

# Requirements

### Scope
Implement Current 5.2b using the authoritative workflow model: independently configured intake, defect and final photo requirements, pending completion or scrap, and authorized, reasoned waivers.

- Required intake evidence gates progress; required defect evidence accompanies its report except when immediate safety escalation takes precedence.
- Completion and scrap wait in `PENDING_EVIDENCE` for outstanding defect and final evidence; preserve the intended disposition and originating decision, and finalize automatically once satisfied.
- Only an authorized technician or supervisor in the job organization, including an administrator acting there, may waive an outstanding requirement for an unsafe or impossible photo. Record actor and reason.
- Preserve organization and assignment permissions, job revision protection, history and atomicity. Keep corrections and comprehensive retention verification under Current 5.2c; repair lifecycle and full preview remain separate tasks.

# Technical Design

### Approach
`WorkflowSnapshotResolver` currently invokes `WorkflowEvidenceFreeValidator`, rejecting required or unknown evidence; `WorkflowExecution` already supports `PENDING_EVIDENCE` and a pending disposition. Extend the existing workflow transaction rather than introducing a separate coordinator. Resolve independent settings using the authoritative family/type inheritance rules and pin effective values; reject malformed unknown values rather than silently disabling requirements.

Replace the existing three-way rule photo policy with a boolean defect-photo setting defaulting to false. An unset type-level intake or final setting inherits its family value when the type uses the family; an unset family value defaults to false.

Persist identifiable requirements and their resolutions tied to the intake event, specific defect event or inspection point, or disposition decision. Reuse staged-file validation and association in `WorkflowEvidenceAssociationService`; add table-focused repository access for outstanding requirements and append-only waivers. Integrate gate checks into start, answer, review scrap and evidence-resolution paths, retaining immediate safety escalation, cursor and originating decision; close active escalation as specified. Apply the same gate to repair dispositions when that future lifecycle is implemented, without claiming it is complete now.

All mutations authorize first, lock the organization-scoped job, check the expected revision, and atomically update requirement records, state, associations and history. Exact retries must not duplicate changes. Surface outstanding requirements and permitted actions through the OpenAPI contract; regenerate clients and extend the React workflow to upload or request a justified waiver, recover from stale revisions, and avoid suggesting unsafe photo capture.

### Files and components
- `app-server/src/main/java/nl/saxion/e6/recondition/service/WorkflowSnapshotResolver.java`, `WorkflowEvidenceFreeValidator.java`, workflow start/answer/command services and `WorkflowEvidenceAssociationService.java`.
- `domain/workflow/WorkflowExecution.java`, evidence entities and table-focused DAOs in `repository/`; update the Flyway baseline/schema as needed.
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and associated resource/mapping implementations.
- `app-frontend/src/pages/workflow/WorkflowPage.tsx`, `EvidenceLinks.tsx`, `services/workflow.service.ts` and translations.
- `tasks.md`: record implementation evidence and mark Current 5.2b complete only after its scope passes; retain open dependent tasks.

```mermaid
graph LR
UI --> Resource --> Workflow
Workflow --> Evidence
Workflow --> StateHistory
Evidence --> Repository
```

### Contracts
Expose each outstanding requirement with a stable identifier, context and associated event/point; expose the pending disposition and decision. Photo attachment and waiver commands carry the requirement identifier, expected job revision and retry identity; waiver additionally carries a nonblank reason. Responses return updated authoritative state and revision.

# Testing

### Validation
- Cover independent settings, default and inherited values, immutable snapshots, and invalid configuration handling.
- Test intake blocking, required defect reports, immediate safety escalation with outstanding evidence, automatic and reviewer scrap, final completion, multiple requirements and automatic finalization.
- Verify permissions, reasons, association identity, stale requests, exact retries, closed jobs, rollback and competing writes with unit and disposable PostgreSQL integration tests.
- Exercise React upload, pending and waiver flows, error/revision recovery and translations; run relevant backend tests, API generation/validation, WAR and frontend tests/build. Report unavailable infrastructure or skipped checks.

# Delivery Steps

### ✓ Step 1: Pin evidence requirements and persist their lifecycle
Effective photo requirements and durable requirement records are available to workflow operations.

- Resolve independent intake, defect and final settings in pinned snapshots; replace the blanket unsupported-evidence rejection with validated support.
- Add event-scoped requirement and waiver persistence through table-focused DAOs and schema changes.
- Test defaults, inheritance, malformed values, snapshot pinning and persistence.

### * Step 2: Enforce workflow gates and authorized resolution
Workflow transitions enforce required evidence and finalize pending decisions atomically.

- Integrate intake and defect gates, safety precedence and completion/scrap pending transitions into existing transaction paths.
- Implement authorized attachment and reasoned waiver resolution with revision checks, history and exact retry handling.
- Test outcomes, permissions, rollback and concurrent mutations against disposable PostgreSQL.

###   Step 3: Expose and connect evidence gate workflows
Operators and reviewers can see and resolve outstanding requirements through the existing application.

- Update OpenAPI, resource mappings and generated clients to expose requirements and resolution commands.
- Extend React workflow views and translations for pending evidence, upload, waiver and conflict recovery.
- Run focused UI and contract checks and record verified evidence for Current 5.2b in `tasks.md`.