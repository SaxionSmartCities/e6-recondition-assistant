# Requirements Documentation

These statuses are provisional for product-owner review. Requirements, stories and examples are not proof of implementation. For workflow behavior, the [workflow model](../design/workflow-model.md) is authoritative; consult the [design index](../design/index.md) for document scope and status. Flag conflicts and unspecified authoritative behavior for clarification rather than assuming a resolution.

## Status meanings

- **Authoritative**: approved source for the stated scope, not necessarily for other topics.
- **Proposed**: a possible design, not an approved requirement.
- **Historical**: preserved for context; do not carry its behavior forward by default.
- **Needs review**: may contain useful current information, proposals or obsolete assumptions; verify before relying on it.

## Documents

| Document | Scope | Provisional status and review notes |
|---|---|---|
| [High-level requirements](High_level_requirements.md) | Product intent and support model | **Authoritive**; context, not proof of implementation. |
| [Functional requirements](Functional_Requirements.md) | Candidate functional requirements | **Needs review**; reconcile workflow, safety and evidence requirements with the workflow model and stories. |
| [User stories](User_Stories.md) | Backlog and acceptance criteria | **Needs review**; includes older workflow assumptions and conflicting evidence priorities. |
| [Requirements prioritization](requirements-prioritization.md) | MoSCoW planning priorities | **Needs review**; reconcile priorities with functional requirements and stories. |
| [Functional requirements appendix](Functional_Requirements_Appendix.md) | Device configuration template | **Needs review**; reconcile single-record and safety-outcome assumptions with the workflow model. |
| [Vacuum cleaner configuration example](Appendix_Vacuum_Cleaner_Configuration_Example.md) | Example device configuration | **Illustrative**; safety actions and classifications require qualified review. |
| [Device eligibility decision tree](Device_Eligibility_Decision_Tree_Non_Technical_Handling.md) | Proposed eligibility gates and device exclusions | **Proposed; needs review**; automatic enforcement and exclusions require product and safety review. |
| [Layered configuration visual](layered-configuration-visual.md) | Conceptual configuration layers | **Needs review**; site overrides and the proposed model need reconciliation. |
| [Reconditioning workflow visual](reconditioning-workflow-visual.md) | Example sections and escalation paths | **Historical; needs review**; illustrates older candidate behavior, not the authoritative workflow. |
| [Regulatory compliance mapping](Regulatory_Compliance_Mapping_Guided_Reconditioning.md) | Regulatory context and potential controls | **Needs review**; not legal advice or evidence of compliance; obtain qualified review. |
| [Scientific evidence support model](scientific-evidence-support-model.md) | Research rationale for guided support | **Supporting rationale**; not acceptance criteria; independently validate references and applicability. |

## Review points

- Functional requirements mandate defect and final photos, while prioritization and stories classify them as Should; confirm the requirement and priority.
- The eligibility tree proposes automatic gates and device exclusions not established by the workflow model; confirm whether these are separate product requirements.
- The [section-type analysis](../analysis/sectionType_vs_ruleType_Analysis.md) restricts rules by section type, while the workflow model permits mixed rule types. Its candidate sections and APIs do not define the new workflow.
- Reconcile safety outcomes, escalation roles and the configuration appendix; do not infer unresolved safety or legal policy from examples.

## Related technical material

- [Persistence layer advice](../analysis/Persistence_Layer_Advice.md) is proposed analysis; see the [analysis index](../analysis/index.md).
- The [concrete data model](../design/Concrete_Data_model.md) is a historical schema sketch, not the current schema; see the [design index](../design/index.md).

---
[Return to main documentation index](../index.md)
