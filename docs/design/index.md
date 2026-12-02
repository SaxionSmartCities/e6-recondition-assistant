# System Design

This index maps design documents to their scope and intended authority. Statuses other than the two workflow-model statuses are provisional and await product-owner review; a document's presence here does not imply its design is implemented.

## Status meanings

- **Authoritative**: approved source for the stated scope, not necessarily for other topics.
- **Proposed**: a possible design, not an approved requirement.
- **Historical**: preserved for context; do not carry its behavior forward by default.
- **Needs review**: may contain useful current information, proposals or obsolete assumptions; verify before relying on it.

Use the authoritative workflow model for workflow behavior. If documents conflict, or the authoritative model leaves behavior open, flag the issue and ask for clarification rather than combining incompatible requirements. `development-plan.md` describes sequencing and `tasks.md` tracks work; neither independently defines product requirements. Existing user stories and checklist entries may conflict with the new model and need reconciliation.

## Design documents

| Document | Scope | Status and review notes |
|---|---|---|
| [Workflow model](workflow-model.md) | Job workflow, configuration behavior, roles, transitions and history | **Authoritative** for workflow behavior; explicitly undecided behavior remains open. |
| [Previous workflow discussion](workflow-model-previous.md) | Earlier behavior, decisions and open questions | **Historical**; not the target workflow. |
| [Technical architecture](technical-architecture.md) | Components, persistence, security and integration | **Needs review**; target architecture, not proof of implementation or resolved permissions. |
| [JobService authorization analysis](JobService-authorization.md) | Job access control findings and recommendations | **Needs review**; historical observations and proposed permissions require revalidation against the current implementation and workflow model. |
| [Domain model](domain-model.md) | Entity relationships and domain diagram overview | **Needs review**; diagrams and descriptions have drifted from entities. |
| [Concrete data model](Concrete_Data_model.md) | Configuration schema and resolution sketch | **Historical**; includes older version-to-rule links and targeting assumptions. |
| [PostgreSQL implementation](Postgres_Implementation.md) | Example DDL, seed data and resolution | **Historical**; illustrative schema differs from the current section-to-rule model. |
| [Configuration editor](configuration-editor.md) | Editor navigation, permissions and conflict handling | **Needs review**; combines intended behavior and explicitly documented implementation limitations. |
| [Configuration sections and operator answers](configuration-sections-and-operator-answers.md) | Sections, answers, risks and candidate APIs | **Needs review**; contains proposals and older workflow assumptions. |
| [Configuration status change actions](Configuration_Status_Change_Action.md) | Configuration lifecycle and audit actions | **Proposed**; transitions and implementation need confirmation. |
| [Effective configuration approval](effective-configuration-approval.md) | Snapshot approval, activation, pinning and provenance | **Proposed**; approval and scheduling are not established workflow prerequisites; current-state claims need review. |
| [Override modes](override-modes.md) | Layered configuration override semantics | **Needs review**; examples and data shape must be checked against the resolver and target model. |

## Diagrams

| Document | Scope | Status and review notes |
|---|---|---|
| [Domain model](domain-model.puml) | Full entity and relationship diagram | **Needs review**; some types and relationships differ from the code. |
| [Configuration view](domain-config-view.puml) | Filtered configuration view | **Needs review**; derived from the domain diagram. |
| [Identity and rules view](domain-iam-rules-view.puml) | Filtered identity, rule and media view | **Needs review**; derived from the domain diagram. |
| [Audit view](domain-audit-view.puml) | Filtered audit view | **Needs review**; derived from the domain diagram. |

---
[Return to main documentation index](../index.md)
