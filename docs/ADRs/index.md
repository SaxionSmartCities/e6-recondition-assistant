# Architectural Decision Records (ADRs)

ADRs record architectural decisions and their rationale. The review statuses below are provisional; an ADR applies only within its stated scope and is not proof of implementation. Existing decision labels are preserved pending review.

For workflow behavior, the authoritative [workflow model](../design/workflow-model.md) takes precedence. Consult the [design index](../design/index.md) for document authority; flag conflicts and ask for clarification rather than assuming a resolution.

## Status meanings

- **Authoritative**: approved source for the stated scope, not necessarily for other topics.
- **Proposed**: a possible design, not an approved requirement.
- **Historical**: preserved for context; do not carry its behavior forward by default.
- **Needs review**: may contain useful current information, proposals or obsolete assumptions; verify before relying on it.

## ADR index

| Document | Scope | Provisional status and review notes |
|---|---|---|
| [Configuration management and data model](ADR%20-%20Configuration%20Management%20and%20Data%20Model.md) | Shared rules, configuration versioning and layering | **Needs review**; accepted shared-rule direction, but reconcile its version-to-rule relationship with section-to-rule links and mixed rule types. |
| [Workflow management framework](ADR%20-%20Inclusion%20of%20Workflow%20Management%20Framework.md) | Choice of workflow orchestration infrastructure | **Needs review**; database-backed transitions supersede the historical Temporal decision; workflow behavior is governed by the workflow model. |
| [Media reference association](ADR%20-%20Media%20Reference%20Association.md) | Rule-default media and configuration-specific media | **Needs review**; hybrid concept and schema descriptions need reconciliation with the current model and runtime. |
| [Rule overriding strategy](ADR%20-%20Rule%20Overriding%20Strategy.md) | Version-level versus section-level rule links | **Proposed; needs review**; section-to-rule links exist, but implementation does not establish approval or validate all proposed semantics. |
| [Timestamp type standardization](ADR%20-%20Timestamp%20Type%20Standardization.md) | Domain timestamps and API-boundary types | **Proposed; needs review**; some entities use `Instant`, but status and complete implementation require confirmation. |

---
[Return to main documentation index](../index.md)
