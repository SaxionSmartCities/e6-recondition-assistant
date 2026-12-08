# Appendix B – Vacuum Cleaner Configuration Example

> **Status: Illustrative.** See the [requirements index](index.md). All values, choices and scenarios below are examples, not defaults, recommendations, approved handling instructions or operational policy. The configuration-selection example follows [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance), not a claim of implementation. Device and safety specialists must review any real configuration.

This example applies the prompts in the [device configuration template](Functional_Requirements_Appendix.md). It does not prescribe which devices, sections, rules, outcomes or settings an organization should use. The [functional requirements](Functional_Requirements.md) and [workflow model](../design/workflow-model.md) govern shared behavior; unresolved conflicts between them are not settled by this example. Identifiers, classifications and organizational roles below are fictional or explicitly pending verification.

## B1. Device and Configuration Metadata

- **Family:** `EXAMPLE-VAC`, household vacuum cleaners; examples include canister, upright and stick models. This illustrative ID is not a verified UNU key.
- **WEEE six-category and ten-category classifications:** to be verified for a real configuration.
- **Equipment category:** standard household equipment, for this example.
- **Associated example types:** `EXAMPLE-CORDED` (corded vacuum) and `EXAMPLE-CORDLESS` (cordless vacuum with removable battery). No Service Hub URNs are specified.
- **Configuration set:** `EXAMPLE-VAC-SET`, “Example vacuum workflow”; family target `EXAMPLE-VAC`, belonging to a fictional organization, with family-only start enabled. The organization has at most one set for this family.
- **Configuration owner:** example process engineering lead.
- **Outside example scope:** robot, central and industrial vacuums. Their omission is not a family configuration exclusion, eligibility or disposal decision.

For illustration, either listed predefined type may start with the published family configuration if it has no published type configuration. A published type configuration can instead work alone or request the latest published family configuration; if requested but absent, the start is rejected. Global examples are not fallbacks, and real jobs retain their pinned snapshot after later publications.

## B2. Risk Profile Configuration

The following are illustrative risk characteristics, not verified catalog entries. In this example the corded type excludes `BATTERY`; the cordless type excludes `MAINS_CABLE`. Actual associations and coverage need device-specific review.

| Example code | Description / hazard | Family or type association |
|---|---|---|
| `BATTERY` | Battery damage or leakage | Family; cordless type only |
| `MAINS_CABLE` | Damaged mains cable or plug | Family; corded type only |
| `ELECTRICAL` | Visible signs of electrical overheating or liquid ingress | Family |
| `MOVING_PARTS` | Exposed or damaged moving parts | Family |

## B3. Safety Gate Configuration

Example observation-only questions and their primary risks are shown below. Physical handling instructions are deliberately **not specified**: qualified reviewers must provide them before any real use, including safe handling, isolation and notification appropriate to the facility and hazard. These questions are not a complete safety assessment.

| Question | Primary risk | Physical handling instructions |
|---|---|---|
| Is the cable or plug visibly damaged? | `MAINS_CABLE` | Pending qualified review |
| Is the battery swollen, leaking or cracked? | `BATTERY` | Pending qualified review |
| Are there visible signs of burning, melting, smoke, sparks or liquid ingress? | `ELECTRICAL` | Pending qualified review |
| Is the brush roll or its guard visibly broken or exposed? | `MOVING_PARTS` | Pending qualified review |

Apply the type associations in B2 when selecting applicable questions. Reference images may be added after review. See the [safety gate requirements](Functional_Requirements.md#6-safety-gate-module) and [workflow configuration](../design/workflow-model.md#workflow-configuration) for behavior, not the example's values.

## B4. Visual Inspection Points

The following example inspection rules require a photo on `FAIL` but not on `PASS`; acceptable and defective reference images are not yet supplied.

| Point | Example OK observation | Example NOT OK observation | Defect photo required |
|---|---|---|---|
| Housing | Intact exterior | Visible crack or break | Yes |
| Wheels | Intact and rotate freely | Missing or jammed | Yes |
| Controls | Buttons move freely | Stuck or broken | Yes |
| Hose and nozzle | Intact and unobstructed | Torn or visibly blocked | Yes |

## B5. Basic Functional Test Definition

**Planned feature.** An example script might check that the dust container is installed, warn before energizing, and then observe whether the device starts and runs without unusual noise or vibration. Safe connection and stopping instructions require qualified review before use. Example observations are normal operation, abnormal operation and failure to start; their routing is governed by the [functional requirements](Functional_Requirements.md#8-basic-functional-test), not by this example.

## B6. Performance / User-Visible Output Checks

Illustrative qualitative observations include whether suction is present and whether the vacuum picks up suitable test debris. Possible observations are full, weak or no suction; these labels do not establish acceptance thresholds or require operator measurements.

## B7. Approved Corrective Actions

These are candidates for review, **not approved actions**. Any actual approval must cover tools, safety instructions and applicable device variants. Reference images of clean, dirty and damaged conditions are to be supplied if useful.

| Candidate action | Example tools | Safety instructions |
|---|---|---|
| Empty and clean the dust container | None or cleaning materials | Pending qualified review |
| Clear an accessible hose or nozzle obstruction | None | Pending qualified review |
| Replace a user-accessible filter | Compatible replacement filter | Pending qualified review |
| Remove visible debris from the brush roll | None | Pending qualified review |

Motor housing work, electrical repairs and battery cell replacement are outside this example's candidate actions; this is not a general prohibition or authorization. See [common issue resolution](Functional_Requirements.md#10-common-issue-resolution).

## B8. Escalation and Section Evaluation

The table illustrates one hypothetical organization family configuration. Its choices are not recommended thresholds or mandatory sections. Positions illustrate section `sortOrder`; rules appear in rule `sortOrder`. A type using this family retains an unchanged family section by omitting it from the type configuration. Override modes apply only when both layers are used. Safety question applicability follows B2 and B3.

| Position | Example section and ordered rules | Weights | Scrap / escalation cutoffs |
|---|---|---|---|
| 1 | Safety: applicable questions in B3 order | Safety rules unscored | Not specified |
| 2 | Visual inspection: housing, wheels, controls, hose and nozzle | 1 each | 2 / 6 |
| 3 | Corrective actions: applicable candidates in B7 order, if approved | 0 each | Not specified |
| 4 | Finishing: checks in B9 order | Unscored confirmations | Not specified |

For example, three of four equal-weight inspection rules passing gives a score of 7.5. This demonstrates the calculation only, not a judgment that a particular defect is safe or acceptable. Safety failures and scored section outcomes follow the [workflow model](../design/workflow-model.md#section-evaluation); individual non-safety failures are not automatically immediate escalations. The unscored finishing rules here do not enforce the dedicated mandatory checklist deferred beyond the MVP. Burning, smoke or sparks belong in reviewed safety questions and handling instructions rather than an assumed routing rule. Handling of devices outside this example's scope requires separate approved configuration.

## B9. Reassembly, Finishing and Evidence

Illustrative finishing checks, in order: reinstall the dust container and any removed filter; secure the hose and applicable attachments; clean the exterior; prepare accessories; and check that the housing is closed. Any replacement consumable and its compatibility require review.

For this example, the initial as-received photo setting is `false` and the final ready-for-next-stage photo setting is `true`. These are configuration choices, not general mandates. Rule-photo settings are independent: the safety questions in B3 and inspection rules in B4 use `requirePhotoOnPass: false` and `requirePhotoOnFail: true`; the corrective actions in B7, if approved, use `requirePhotoOnPass: true` and `requirePhotoOnFail: false`. The finishing checks in B9, when configured as actions, use the same action settings. See [workflow sections and evidence](Functional_Requirements.md#175-workflow-sections--evidence).

## B10. Final Quality and Traceability

**Planned features:** candidates for repeat testing include the basic start/run and suction checks in B5–B6. Illustrative classification labels might be “reconditioned”, “limited” and “reject”; actual criteria and routing require future specification and review. This example does not establish automatic grading, prohibit authorized overrides, or define salvage decisions. See [repeat functional test](Functional_Requirements.md#131-repeat-functional-test), [automated outcome classification](Functional_Requirements.md#132-automated-outcome-classification) and [traceability](Functional_Requirements.md#14-data-logging--traceability).

## B11. Configuration Governance and Open Clarifications

- The example owner is a fictional process engineering lead; actual ownership, review frequency and any approval arrangements must be determined locally, subject to the [governance requirements](Functional_Requirements.md#17-configuration-governance--approval-workflow).
- Before real use, verify device identifiers, WEEE classifications, risk coverage, safe handling, applicable actions, scoring, evidence and classification criteria with qualified reviewers.
- Review unresolved conflicts between the functional requirements and workflow model rather than treating this example as their resolution. In particular, confirm safety outcomes and escalation roles against the authoritative sources.
