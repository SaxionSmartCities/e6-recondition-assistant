---
sessionId: session-261205-203735-14y9
---

# Requirements

### Proposal for review
Replace global/organization layering with an organization's family and type configurations. Global configurations are a library of examples and never automatically affect organizational configurations. A predefined device type is still required to start a job.

- An organization has at most one configuration set per device family. Family applicability modes and inclusion/exclusion lists are removed.
- A published type configuration may use the latest published family configuration from the same organization, or work alone. If it requests a family configuration and none is published, reject the start.
- A new type configuration defaults to using its family configuration; the supervisor may choose to make it work alone.
- Without a published type configuration, a job can use its organization's published family configuration only when its family-only-start flag permits it. The flag defaults to enabled. With neither usable configuration, reject the start.
- Retain section inheritance and override modes between family and type layers, effective-workflow validation, consistent snapshot pinning and the rule that later publications do not alter existing jobs. A later family publication affects subsequent jobs whose type configuration uses that family.
- Continue to enforce organization-scoped authorization; publishing remains manual. This is a proposed requirements change, not a claim that the checked-in application implements it.

### Review boundaries
Define preview and publication-impact behavior consistently with the new model without assuming an unagreed policy; flag remaining questions for product-owner review. No implementation or migration is part of this proposal.

# Document Changes

### Current state
`docs/design/workflow-model.md` and `docs/requirements/Functional_Requirements.md` §17.1–17.4 specify global/organization layers, versioned applicability and multiple family sets. `WorkflowSnapshotResolver` and `PublicationImpactService` currently implement the old model. `tasks.md` Current 2.4a–c and 3.1a record work under those old requirements; their evidence remains historical evidence, not proof of the new model.

### Proposed reconciliation
- Update the authoritative workflow model and functional requirements, including §5.1 and §17, with the selection rules above, family-only flag, missing-base rejection, merge semantics, publication effects and snapshot behavior. Retain unaffected requirements rather than changing general risk applicability.
- Align affected `docs/requirements/User_Stories.md`, `Functional_Requirements_Appendix.md` and `High_level_requirements.md` where they describe configuration selection. Review `layered-configuration-visual.md` and the illustrative vacuum example for outdated layering; update relevant examples or mark them outdated.
- Align `development-plan.md` and the current `tasks.md` checklist and decisions with the new model. Preserve historical checklist and prior evidence; add linked open work for implementation rather than marking it done. Supersede guided moves and family-set ambiguity work where no longer applicable.
- Identify preview draft selection, publication impact and warning behavior, and optional library copying as open wherever not already agreed. Do not silently invent behavior or reinterpret illustrative documents as authoritative.

### Review examples
- Organization A publishes family `F1` and type `T1` configured to use it: new jobs use `F1 + T1`; after `F2` is published they use `F2 + T1`, while existing snapshots stay unchanged.
- `T1` requests a family but none is published: reject the start. If `T1` does not use a family, validate and use it alone.
- Without `T1`, a published `F1` can start a job only when its family-only flag is enabled; it is enabled by default. A global example is never a fallback.

# Validation

Review the updated active documents for contradictions with the proposed rules, check cross-references and links, and verify that historical evidence remains labeled as such. Check the selection examples against the stated rules and report unresolved requirements explicitly. No application tests are needed for documentation-only changes.

# Delivery Steps

### ✓ Step 1: Reconcile authoritative configuration requirements
The workflow model and functional requirements describe the proposed organization-local family/type model.

- Revise selection, start eligibility, defaults, merge semantics and snapshot behavior in `workflow-model.md` and `Functional_Requirements.md`.
- Identify unresolved preview and publication-impact details rather than inventing policy.
- Check representative selection scenarios and affected cross-references.

### ✓ Step 2: Align stories, examples and implementation backlog
Supporting documents and current tasks reflect the proposed model without erasing implementation history.

- Update affected stories, supporting requirements and illustrative examples as appropriate.
- Revise `development-plan.md` and the current checklist and decisions in `tasks.md`; preserve historical entries and prior evidence.
- Track implementation gaps as open, linked work and review active documents for contradictions.