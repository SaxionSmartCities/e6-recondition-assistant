---
sessionId: session-261205-133948-123n
---

# Requirements

### Scope
- Implement Current 4.2a using `docs/design/workflow-model.md`: all verified users may read jobs, history and evidence within their organization; administrators may also read across organizations.
- Keep writes organization-scoped and preserve operation-specific role, assignment, lifecycle and revision checks. Membership must come from the verified identity, never the requested job.
- Exclude the review interface, new evidence functionality and unimplemented lifecycle operations. Update `tasks.md` only when the stated scope has passing evidence.

# Technical Design

### Existing path and changes
- `JobAuthorization` already separates `authorizeOwner`, `authorizeMutation`, `authorizeAssigned` and `authorizeEvidence`; retain these service-side boundaries and verify all implemented job operations, including `JobAuditService` and `JobEvidenceService`.
- `JobWorkflowApplicationService.list` currently calls `JobDao.workflowQueue` with both organization and operator IDs. Change the existing query to enforce organization-wide reads for non-administrators and system-wide reads for verified administrators; apply authorization filters before pagination and preserve ordering and workflow-only isolation.
- `WorkflowJobsResource` already exposes paginated list and direct-read operations. Preserve the existing API shape unless a contract change is demonstrably necessary; ensure other job access paths cannot bypass the same policy.
- Preserve organization-scoped locks and assignment checks for answers and commands, and reviewer-role checks for review decisions. Existing evidence writes remain legacy-only; do not enable new-model evidence mutations.

```mermaid
graph LR
  API[Job resources] --> Service[Job services]
  Service --> Auth[JobAuthorization]
  Service --> DAO[JobDao and evidence and audit DAOs]
  Auth --> Identity[Verified identity]
```

# Testing

### Validation
- Extend `JobAuthorizationTest`, `JobWorkflowApplicationServiceTest`, `WorkflowJobsResourceTest` and relevant audit/evidence tests with a role, organization and assignment matrix, including missing or mismatched verified claims.
- Extend `JobWorkflowApplicationServicePostgresTest` to verify query isolation, cross-organization administrator reads, pagination and workflow-only results with multiple users and organizations.
- Verify foreign administrator writes, unassigned execution and unauthorized review fail without state or history changes; verify permitted same-organization review and assigned execution remain functional.
- Run focused backend tests and `:app-server:war`; record actual evidence and any infrastructure-dependent tests not run.

# Delivery Steps

### ✓ Step 1: Implement authorized workflow listing
Workflow lists reflect the verified caller’s permitted read scope.

- Update `JobWorkflowApplicationService` and `JobDao` to filter by organization for non-administrators and permit verified administrator cross-organization reads before pagination.
- Preserve ordering and exclusion of legacy jobs.
- Add service, resource and PostgreSQL query tests for roles, organizations and pagination.

### ✓ Step 2: Verify job read and mutation boundaries
Implemented job operations enforce the model’s read and write permissions consistently.

- Audit and adjust `JobAuthorization`, workflow, audit and evidence service paths where necessary, retaining assignment, role and tenant-specific write guards.
- Add permission-matrix and mutation rejection tests, including verified identity changes and unchanged state on denial.
- Run focused checks and the WAR build; update Current 4.2a in `tasks.md` only if its scope is verified, recording evidence and remaining gaps.