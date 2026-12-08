# Functional Requirements Appendix

> **Review status: Authoritative.** See the [requirements index](index.md). This template must be reviewed together 
> with the [functional requirements](Functional_Requirements.md) and the authoritative [workflow model](../design/workflow-model.md); it does not resolve conflicts between them.
> The accepted configuration-selection requirements are not yet implemented; see [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance).

## Appendix A – Device Configuration Template

Use this template to specify the content and configuration choices for a device family or type. Complete the applicable entries for each configuration; sections below are prompts, not mandatory workflow sections. Examples are illustrative, not approved handling instructions or default escalation decisions. Configuration requires appropriate device and safety review.

The [functional requirements](Functional_Requirements.md) and [workflow model](../design/workflow-model.md) define the shared behavior, including [configuration resolution](Functional_Requirements.md#174-layered-configuration--inheritance), [workflow sections and rules](../design/workflow-model.md#workflow-configuration), and [governance](Functional_Requirements.md#17-configuration-governance--approval-workflow). This template does not replace or relax those requirements.

### A1. Device and Configuration Metadata

**Device family**
- Family ID (UNU key) and display name
- Explanation, optionally including examples
- WEEE six-category and ten-category classifications
- Standard or professional equipment category
- Associated device types and risk characteristics

**Device type**
- Type ID and display name
- Associated device family
- Optional Service Hub URN
- Risk-characteristic inclusions and exclusions

**Configuration set**
- Set ID and display name
- Target: device type or device family
- Scope: organization-specific, identifying the organization, or a global library example that is never an automatic job base or fallback
- For organization family targets: family-only-start flag (default enabled); at most one set per organization and family
- For organization type targets: whether the type uses the latest published family configuration or works alone; using the family defaults to enabled
- Configuration owner

Family applicability modes and type inclusion/exclusion lists are not configuration-set selection controls. See [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance); risk-characteristic associations remain separate.

### A2. Risk Profile Configuration

**Deferred beyond MVP:** The catalog and automatic profiling described here are optional future work, not prerequisites for manually configuring and reviewing MVP safety screening.

- Applicable risk characteristics for the family, and type-specific inclusions or exclusions
- For any new characteristic: code, description and, where useful, hazard and example
- Examples to consider: battery presence, heating elements, mains voltage exposure, stored energy, and sharp, hot or moving parts

See [device and risk assignment](Functional_Requirements.md#52-device-and-risk-assignment).

### A3. Safety Gate Configuration

For each applicable risk, specify observation-only questions and their primary risk and, where useful, reference images. Physical handling instructions are optional for each safety rule; when configured, they are displayed immediately if the rule fails, remain accessible while its failed outcome is active, and remain visible only in history once that outcome is cleared as specified in the [workflow model](../design/workflow-model.md#operator-input-at-each-step). Consider visible cable damage, overheating, damaged batteries and liquid ingress where relevant to the device.

See the [safety gate requirements](Functional_Requirements.md#6-safety-gate-module) and [workflow configuration](../design/workflow-model.md#workflow-configuration).

### A4. Visual Inspection Points

Define device-specific external inspection points, such as housing, controls, connectors and removable or moving parts. Provide observable descriptions and, where useful, reference images showing acceptable and defective conditions.

For each inspection rule, specify `requirePhotoOnPass` and `requirePhotoOnFail` as needed. See [evidence capture](Functional_Requirements.md#72-evidence-capture) for defaults and enforcement.

### A5. Basic Functional Test Definition

Define safe scripted instructions, the warning before energizing and observable normal operation for the device. See [basic functional test](Functional_Requirements.md#8-basic-functional-test). This is a **planned feature**.

### A6. Performance / User-Visible Output Checks

Define qualitative checks for the device, such as producing heat or sound, moving correctly, or responding to user input. Do not require measurements or technical diagnostics from the operator.

### A7. Approved Corrective Actions

List only pre-approved actions for the device family, such as cleaning specific areas, replacing user-accessible consumables, clearing obstructions or reseating connectors. For each action, specify necessary tools, safety instructions and useful visual references, including condition examples such as clean, dirty and damaged. See [common issue resolution](Functional_Requirements.md#10-common-issue-resolution).

### A8. Escalation and Section Evaluation

For each configured section, specify its `sortOrder`, rules and their `sortOrder`, rule weights, scrap and escalation cutoffs, and `scrapOnAllScoredRulesFail` (default `true`). When a type uses its family configuration, specify `MERGE` or `REPLACE` for type sections as applicable; omitted family sections are inherited. Specify any device exclusions and their approved handling. Configure safety questions and, optionally, handling instructions for relevant hazards such as smoke or sparks.

Use the [workflow model's section evaluation](../design/workflow-model.md#section-evaluation) and [configuration resolution](Functional_Requirements.md#174-layered-configuration--inheritance) when making these choices.

### A9. Reassembly, Finishing and Evidence

For the deferred dedicated finishing checklist, identify applicable items per device type, such as parts to reinstall, consumables to replace, surfaces to clean, accessories to prepare and a fully closed housing. In the MVP, configured rules follow ordinary section scoring rather than a separate mandatory-check gate. See [reassembly and finishing](Functional_Requirements.md#12-reassembly--finishing).

Specify the initial as-received and final photo settings. For each safety, inspection or action rule, independently configure `requirePhotoOnPass` and `requirePhotoOnFail` as needed. Defaults for pass and fail respectively are `false` / `true` for safety and inspection rules, and `true` / `false` for action rules. See [workflow sections and evidence](Functional_Requirements.md#175-workflow-sections--evidence) for the independent settings.

### A10. Final Quality and Traceability

Identify required final tests per device type and any device-specific classification criteria and labels, such as reconditioned, limited or rejected, for future specification. Dedicated repeat testing, comparison and automated classification are **planned features**; repeat testing and comparison are deferred beyond the MVP. See [repeat functional test](Functional_Requirements.md#131-repeat-functional-test), [automated outcome classification](Functional_Requirements.md#132-automated-outcome-classification) and [traceability](Functional_Requirements.md#14-data-logging--traceability).

### A11. Configuration Governance and Open Clarifications

Record device-specific review questions and unresolved source conflicts for review; do not resolve them by assumption. Optional library copying remains open in [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance). See [configuration governance](Functional_Requirements.md#17-configuration-governance--approval-workflow) for versioning, publication and audit requirements.

## Appendix Design Rule

> **If a configuration requires explaining technical theory to an operator, the configuration is incorrect.**

Keep complexity in rules, content and system logic, not in the operator's decision-making.
