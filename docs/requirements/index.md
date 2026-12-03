# Requirements Documentation

These statuses are provisional for product-owner review. Requirements, stories and examples are not proof of implementation. For workflow behavior, the [workflow model](../design/workflow-model.md) is authoritative; consult the [design index](../design/index.md) for document scope and status. Flag conflicts and unspecified authoritative behavior for clarification rather than assuming a resolution.

## Status meanings

- **Authoritative**: approved source for the stated scope, not necessarily for other topics.
- **Proposed**: a possible design, not an approved requirement.
- **Illustrative**: an example for explanation, not a prescriptive requirement, default or approved operational guidance.
- **Historical**: preserved for context; do not carry its behavior forward by default.
- **Needs review**: may contain useful current information, proposals or obsolete assumptions; verify before relying on it.

## Documents

| Document | Scope | Provisional status | Review notes |
|---|---|---|---|
| [High-level requirements](High_level_requirements.md) | Product intent and support model | **Authoritative**|  |
| [Functional requirements](Functional_Requirements.md) | Candidate functional requirements | **Authoritative**|  |
| [User stories](User_Stories.md) | Backlog and acceptance criteria | **Authoritative**|  |
| [Functional requirements appendix](Functional_Requirements_Appendix.md) | Device configuration template | **Authoritative**|  |
| [Vacuum cleaner configuration example](Appendix_Vacuum_Cleaner_Configuration_Example.md) | Example device configuration | **Illustrative**|  |
| [Device eligibility decision tree](Device_Eligibility_Decision_Tree_Non_Technical_Handling.md) | Proposed eligibility gates and device exclusions | **Proposed; needs review**| deferred beyond MVP; not an approved operational policy. Automatic enforcement and exclusions require product and safety review. |
| [Layered configuration visual](layered-configuration-visual.md) | Conceptual configuration layers | **Illustrative**|  |
| [Reconditioning workflow visual](reconditioning-workflow-visual.md) | Example sections and escalation paths | **Illustrative**|  |

## Related technical material

- [Persistence layer advice](../analysis/Persistence_Layer_Advice.md) is proposed analysis; see the [analysis index](../analysis/index.md).
- The [concrete data model](../design/Concrete_Data_model.md) is a historical schema sketch, not the current schema; see the [design index](../design/index.md).

---
[Return to main documentation index](../index.md)
