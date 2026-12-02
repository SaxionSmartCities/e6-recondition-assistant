# JobService authorization analysis

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

## Current observations

**Historical analysis:** The database-backed job implementation now includes `JobAuthorization` and scoped queries. Recheck the observations and recommendations below against the current implementation; they are not a statement of current enforcement.

`RoleType` includes `OPERATOR`, `TECHNICIAN`, `SUPERVISOR`, and `ADMINISTRATOR`. The class-level `JobsResource` restriction permits operator, technician and supervisor, but excludes administrator; this does not implement the target system-wide superuser role. `JobService` does not enforce job ownership or organization access. In particular:

- `listJobs` accepts an optional caller-provided organization filter; omitting it leaves the query unscoped.
- Reads, action submissions, and escalation resolution use a supplied job ID without an organization or ownership check.
- `startJob` assumes a real user and organization exist.

These observations describe the implementation at the time of this analysis and should be rechecked before implementation.

## Recommended approach

Use a separate `JobAuthorization` based on `SecurityIdentity`. The extraction pattern in `ConfigurationAuthorization` is useful, but its configuration scopes and draft rules do not describe job access and should not be reused directly.

The target has four roles: Operators execute the basic workflow; Technicians review escalations within their own organization; Supervisors include Technician capabilities within their own organization and manage its configuration; Administrators are system-wide superusers managing global and organization configuration. This target is not currently enforced by the job API.

Confirm the exact permissions for all four roles for starting, listing, reading, submitting actions, approving jobs, and resolving escalations. Do not assume configuration permissions apply. Explicitly decide whether job access depends on individual ownership, organization membership, or both, and how the administrator's system-wide access applies to each operation.

Scope database queries to the authorized population before counting and paging; never rely solely on a caller-supplied filter. Authorize direct job IDs using trusted ownership metadata before accessing the job. Deny missing or unverifiable ownership. Handle missing identities and organizations explicitly.

Preserve authorization exceptions through broad exception handlers in `JobService` and `JobsResource` so denied requests do not become server errors.

## Verification

Test each operation and role, including cross-organization access, ownership decisions, missing identity or organization, direct job IDs, missing or unverifiable ownership, and denied requests through the REST layer. Verify list filters, counts, and pagination remain scoped, including when a caller omits or attempts to change the organization filter. Cover the chosen metadata source's consistency and failure behavior.