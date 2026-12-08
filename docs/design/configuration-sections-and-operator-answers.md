# Configuration sections and operator answers

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

This overview summarizes the documented requirements, not necessarily implemented screens. The [device configuration template](../requirements/Functional_Requirements_Appendix.md) defines these sections; the [vacuum cleaner example](../requirements/Appendix_Vacuum_Cleaner_Configuration_Example.md) illustrates them.

| Section | Purpose | Operator input or answer |
|---|---|---|
| Device family metadata | Defines included and excluded devices. | Select a device category from a predefined list; metadata itself is configured, not answered. |
| Risk profile | Defines characteristics and the assigned risk level. | Observable attributes may be **Yes/No**, such as battery present. The system assigns the risk level. |
| Safety gate | Screens for hazards before processing. | **Yes/No** for each observation. A confirmed risk immediately locks the job; the operator cannot override it. |
| Visual inspection points | Checks housing, controls, connectors and other external parts. | **No defect found / Defect found** maps to `PASS` / `FAIL`. Each outcome can require a photo, subject to the workflow model's evidence and waiver rules. |
| Basic functional test | Guides a safe, scripted test. | Dedicated presentation is deferred beyond the MVP; §8.2 specifies **Functions normally / Does not function normally**. |
| Performance checks | Checks qualitative output without measurements or diagnostics. | Configuration-specific qualitative outcomes; for example, **full / weak / no suction** for a vacuum. No universal answer set is specified. |
| Approved corrective actions | Lists permitted actions such as cleaning or replacing consumables. | **Issue corrected / Issue not corrected** maps to `PASS` / `FAIL`. Replacement logging is a separate Could-have. |
| Non-repairable and escalation rules | Defines conditions requiring a stop and review. | No separate operator answer set is specified; the system escalates based on configured conditions. |
| Reassembly and finishing | Requires checks such as reinstalling parts and cleaning. | Confirm mandatory checklist items; evidence may be required. Exact controls are unspecified. |
| Final quality classification | Defines categories such as fully functional, cosmetic wear, limited and rejected. | No grade selection: classification is automatic and cannot be edited by the operator. |
| Configuration governance | Defines ownership, approval and review. | No operator answer; this is administrative configuration. |

Show one inspection or action at a time; if uncertain or unable to proceed safely, request assistance or review rather than guess. These are commands, not a third answer. Non-safety failures follow section scoring; safety failures escalate immediately.

Separately, job initialization requires a device ID; an **“as received” photo** is required only when configured, subject to the waiver rules. The [workflow overview](../requirements/reconditioning-workflow-visual.md) also lists identification, initial evidence and supervisor review as logical steps, rather than additional sections of the device configuration template.

## Candidate risk characteristics

The first seven characteristics below expand the entries in the [risk profile template](../requirements/Functional_Requirements_Appendix.md#a2-risk-profile-configuration); the remaining characteristics are additional suggestions for domestic appliances. The hazards and examples are illustrative, not prescribed by the requirements. Inclusion here does not imply a characteristic is implemented or seeded. All candidates require safety review.

| Characteristic | Potential hazard | Example |
|---|---|---|
| Battery present | Fire, burns or exposure to hazardous substances if a battery is damaged or overheats. | Cordless vacuum cleaners and laptops. |
| Heating element present | Burns or fire from a hot or faulty heating element. | Kettles and toasters. |
| Mains voltage exposure | Electric shock or fire from exposed or damaged electrical parts. | Washing machines and mains-powered vacuum cleaners. |
| Capacitors with stored energy | Electric shock from stored charge even after disconnection. | Microwave ovens and motor-driven appliances. |
| Sharp parts | Cuts or puncture injuries during handling. | Blender blades and food processor discs. |
| Hot parts | Burns from surfaces or components that remain hot. | Irons and oven surfaces. |
| Fast-moving parts | Entanglement, impact or pinch injuries during operation. | Washing machine drums and blender blades. |
| Pressurized system or vessel | Sudden release of pressure or steam. | Pressure cookers and espresso machines. |
| Pressurized water supply connections | Leaks or sudden release of water under pressure. | Washing machine and dishwasher supply hoses and connections. |
| Refrigerant circuit | Potentially flammable refrigerant or pressurized gas. | Refrigerators and air conditioners. |
| Gas or combustible fuel connection | Leakage, fire or explosion. | Gas cookers and heaters. |
| Water or liquid reservoir or residual liquid | Scalding or electrical exposure if liquid leaks; residual liquid pumped out on startup can spill onto the floor, causing a slipping hazard or electrical exposure, even without a connected water supply. | Kettles, coffee machines, irons, washing machines and dishwashers. |
| Hazardous substances or contamination | Exposure during handling. | Mercury-containing lamps, residual detergent, contaminated water, mould or biological waste. |
| Radiation source | Exposure if safety shielding or interlocks fail. | Microwave ovens, UV sanitizers and laser devices. |
| Heavy or unstable equipment | Lifting, crushing or tipping injuries. | Washing machines, large displays and unsecured dishwashers with open doors. |
| Springs or tensioned mechanisms | Sudden release or pinch injuries. | Retractable cords and appliance doors. |
| Automatic or remote start | Unexpected operation. | Smart appliances and thermostatically controlled devices. |
| High noise or vibration | Hearing or stability hazards during testing, including violent movement. | Blenders, power tools and washing machines during an unbalanced spin. |

Some characteristics require model information rather than visual inspection; an unknown value should not be treated as safe. Visible damage or leakage belongs in the safety gate. Configuration owners should have a qualified safety specialist define handling and escalation rules; operators should not open devices or investigate suspected hazards.

## Proposed device-family and device-type risk associations

The risk characteristic domain model, family association and storage for device-type overrides are implemented; the management API and effective risk resolution below are proposed, not implemented. A family association means a risk characteristic is potentially relevant, not that it is present on every individual device.

| Table | Purpose |
|---|---|
| `risk_characteristic` | Defines reusable risk characteristics. |
| `risk_characteristic_device_family` | Associates potentially relevant characteristics with device families. |
| `risk_characteristic_device_type` | Stores administrator-defined type-specific overrides. |

The family association has foreign keys `device_family_id` and `risk_characteristic_id`, with a unique constraint on the pair. The type override has foreign keys `device_type_id` and `risk_characteristic_id`, a unique constraint on the pair, and an `override_action` constrained to `INCLUDE` or `EXCLUDE`. A missing override means inherit; deleting an override restores inheritance. The device type's family determines the inherited set.

### Proposed risk management API

The following resource operations describe the proposed contract, not available endpoints:

| Resource | Operations | Purpose |
|---|---|---|
| `/risk-characteristics` | `GET`, `POST` | List and create catalogue entries. |
| `/risk-characteristics/{riskId}` | `GET`, `PUT`, `DELETE` | Read, update or delete a catalogue entry. |
| `/device-families/{familyId}/risk-characteristics` | `GET` | List the family's associated characteristics. |
| `/device-families/{familyId}/risk-characteristics/{riskId}` | `PUT`, `DELETE` | Add or remove a family association. |
| `/device-types/{typeId}/risk-characteristic-overrides` | `GET` | List explicit type overrides, separate from inherited characteristics. |
| `/device-types/{typeId}/risk-characteristic-overrides/{riskId}` | `PUT`, `DELETE` | Set `INCLUDE` or `EXCLUDE`, or remove the override to inherit. |
| `/device-types/{typeId}/effective-risk-characteristics` | `GET` | Resolve the applicable set from the type's family and explicit overrides. |

Catalogue entries have a generated ID, unique `code` (maximum 32 characters), required `characteristic` (maximum 255), and optional `potentialHazard` and `example` (maximum 255 each). Association and override operations reference existing IDs; duplicate pairs must not be created. Validate inputs and reject unknown IDs and conflicting catalogue codes. Deletion of a referenced catalogue entry should be rejected rather than silently removing associations or overrides. Read and write access must follow configuration authorization; the exact approval and auditing contract remains to be implemented.

For each device type, resolve applicable characteristics as:

```text
(family characteristics − type EXCLUDEs) ∪ type INCLUDEs
```

For example, a vacuum cleaner family may include battery and mains exposure. A corded vacuum type can exclude battery, while a type with a heating element can include that characteristic. Family changes propagate to types except where an explicit override applies.

Applicability is a potential risk, not an individual observation; an exclusion or absent association is not proof that a device is safe. Unknown observations must remain distinct from absence. Exclusions should require authorization, safety review and an audit trail, but risk-specific approval and auditing are not implemented. Preserve the resolved risk configuration or its version with each job so later changes do not silently alter an ongoing job; risk-resolution job snapshotting is not implemented. Existing job configuration payload snapshots do not establish that risk associations or overrides are captured.

## Documentation differences

- The [main requirements](../requirements/Functional_Requirements.md#72-evidence-capture) and [template](../requirements/Functional_Requirements_Appendix.md#a4-visual-inspection-points) specify a per-point defect-photo setting, defaulting to `false`.
- The template lists lock, escalate or discard as possible safety outcomes; the [main requirements](../requirements/Functional_Requirements.md#62-safety-enforcement) require immediate locking when a risk is confirmed.

## Current implementation

The [implementation notes](../guided-reconditioning.md) say the mapper currently accepts required, ordered safety-gate and inspection-point sections; required rule photos are not supported. Do not assume the other documented sections or answer choices are implemented.