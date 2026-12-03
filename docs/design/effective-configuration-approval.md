# Effective configuration approval, pinning and provenance

> **Status: Proposed.** See the [design index](index.md) before relying on this document.

> In-application approval and scheduled activation are outside the MVP. MVP publication is manual and authorized;
> required organizational and safety review is external. Current selection, publication and preview rules are specified
> in [functional requirements §17](../requirements/Functional_Requirements.md#17-configuration-governance--approval-workflow).
> Jobs retain their pinned snapshots when configurations change. The approval and scheduling proposals below are not
> MVP prerequisites and must not override those agreed rules.

**Status:** Proposed future design; not implemented. This document records the decisions for configuration pinning and provenance, not a description of current guarantees.

## Purpose

Global configuration corrections should not require republishing every organization's overrides, but important base changes must not silently change an organization's approved procedures. Approve an exact effective configuration per organization and device type, independently of publication of its source versions.

## Current situation

- A configuration set belongs to one device type and optionally one organization. Its versions identify source configurations, not necessarily a complete merged result.
- `ConfigurationService` independently selects global and organization versions and merges them. `ConfigurationPayload` is associated one-to-one with the most specific source version, so its ID does not uniquely identify a particular pair of sources or merged result. A new base version may therefore share a cache key with an earlier combination.
- Published source content and shared rule and section definitions are not currently guaranteed immutable. The existing effective-version lookup also needs published-state, effective-date and multiple-version selection semantics.
- Jobs now pin a committed configuration snapshot and use it for subsequent transitions. Approval and activation of an exact effective configuration remain proposed, not current guarantees. The device-type effective-configuration endpoint can later describe a different configuration.

## Decisions and requirements

In the target role model, Operators execute the basic workflow; Technicians review escalations in their own organization; Supervisors include Technician capabilities within their own organization; and Administrators are system-wide superusers managing global and organization configuration. These configuration approval proposals do not determine exact job ownership or job approval permissions.

1. Publish new immutable base versions independently of organization overrides. A new base produces a candidate effective configuration, not an automatic change to an organization's active procedures.
2. An authorized reviewer approves the exact merged snapshot for an organization and device type. Review should show the effective difference from the current approved configuration, including the effects of overrides. Approval of a source version is distinct from approval of the merged snapshot.
3. Supervisors may approve, schedule activation and revoke snapshots only for their own organization. Administrators may perform all actions for any organization; their actions must be durably audited. The same person may approve and schedule activation.
4. Activation is scheduled using an effective-from time on the snapshot or its activation record. The existing source version's `effective_from` is not necessarily the activation time for the merged result. Approval alone must not immediately activate a future-scheduled snapshot.
5. Record the actor, action, organization, snapshot, time and decision reason in durable history. Capture a reason for decisions; rejection requires a reason. Keep rejection and revocation history rather than overwriting it.
6. A new job must be blocked if no approved, active and non-revoked snapshot exists for its organization and device type. When an active snapshot is revoked, new jobs remain blocked unless another valid snapshot is active. Existing jobs finish normally using the snapshot selected at their start; they must not silently switch configurations.
7. Preserve configurations, assets and approval history indefinitely, including the exact payload and execution-critical referenced assets needed to inspect and reproduce a job's configuration.

## Proposed domain model

### Effective configuration snapshot

Introduce an immutable `EffectiveConfiguration` with its own unique ID, organization and device type, exact merged payload, schema version, checksum, creation time, merge-algorithm version, and references to its global and optional organization source versions. A snapshot is organization-specific even when only a global source is used. Retain the content itself: a checksum validates content but cannot reconstruct it. Validate source scopes and device types when creating a candidate.

Enforce immutability of published source versions and their dependent sections, rule definitions and relevant media, or version those dependencies. This supports reliable provenance and candidate generation even though the snapshot itself is retained. Replace or repurpose the current source-version-owned payload cache so that a merged result has an independent identity; never use only the organization source ID as the identity of a combination.

### Decision and activation

Add an append-only `EffectiveConfigurationApproval` or equivalent decision history referencing the exact snapshot and recording approval, rejection and revocation, with actor, timestamp and reason. Maintain a scoped organization/device-type assignment or equivalent authoritative selection mechanism. It must select only an approved, due, non-revoked snapshot of matching scope, protect concurrent updates and preserve historical decisions. Activation scheduling must be auditable and not mutate the reviewed payload.

### Job association

Persist the selected snapshot ID as part of durable job details and expose it for audit and retrieval. Load the exact snapshot in the application service, not by resolving whichever source versions happen to be current later. Define the job-start transaction or equivalent coordination so a concurrent revocation cannot inadvertently start a job with a revoked snapshot.

## Lifecycle

1. Publish a base or organization source version; explicitly choose compatible source versions and build a candidate snapshot.
2. Present its effective changes for organizational review. A rejection retains the candidate and reason; it does not change the active selection.
3. An authorized reviewer approves the candidate and schedules its activation. Until it becomes active, the previous valid snapshot continues to serve new jobs.
4. At job creation, select and record the active approved snapshot. If none is eligible, reject job creation visibly.
5. Revocation prevents new jobs from selecting that snapshot; already-started jobs retain it and finish normally. Another valid active snapshot may be used for new jobs.

## Implementation and verification considerations

- Define APIs and UI for candidate comparison, decisions, scheduling, revocation, snapshot retrieval and job provenance. Enforce organization and role checks server-side, including administrator audit logging.
- Make source selection explicit and correct the existing effective-version lookup. Ensure canonical serialization and checksum encoding are specified so integrity checks are reproducible.
- Test independent base changes, unchanged overrides, approval of the exact reviewed content, future activation, missing approval, scope and authorization failures, revocation, concurrent job creation, and retention. Verify existing jobs retain their snapshot across configuration changes and application restarts.
- The current system is in development; migration of old jobs or old workflow histories is not assumed. Choose any required data migration separately before implementation.

## Open design details

- Define how overlapping schedules, equal effective times, replacement and cancellation are resolved, including whether an older approved snapshot can become active again after revocation. No implicit fallback should bypass approval or revocation.
- Define clock/time-zone semantics, atomic selection versus activation/revocation, and failure handling when a snapshot or referenced asset cannot be retrieved.
- Specify who may reject, detailed reason requirements for decisions other than rejection, reviewer notification and pending-candidate visibility.
- Specify the checksum/canonicalization format, merge-version compatibility, schema evolution, backup and access controls needed to support indefinite retention.