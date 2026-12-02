# Appendix B – Filled Example Configuration
## Device Family: Vacuum Cleaners

> **Status: Illustrative.** See the [requirements index](index.md). Safety actions and classifications require qualified review; this example is not an approved operational policy.

This appendix provides a **fully filled example** of Appendix A for the device family *Vacuum Cleaners*. It can be used as:
- A reference implementation
- A training example for configuration managers
- A template for similar electromechanical devices

---

## B1. Device Family Metadata

- **Device family name:** Vacuum Cleaners
- **Device family ID:** VAC-HH-01
- **Typical examples:** Canister vacuums, upright vacuums, stick vacuums
- **Included models / variants:**
  - Bagged vacuum cleaners
  - Bagless vacuum cleaners
  - Corded stick vacuums
  - Cordless stick vacuums (removable battery only)
- **Explicitly excluded models:**
  - Robot vacuum cleaners
  - Central vacuum systems
  - Commercial / industrial vacuums

Purpose: restricts handling to consumer-grade household products.

---

## B2. Risk Profile Configuration

| Observable Risk Characteristic | Value |
|-------------------------------|-------|
| Battery present               | Yes / No (model dependent) |
| Heating element present       | No |
| Mains voltage exposure        | Yes |
| Stored electrical energy      | Low |
| Fast-moving parts             | Yes (motor, brush roll) |

**Assigned risk level:** Medium

**Implications:**
- Mandatory safety screening
- No motor or electronics repair by operators
- Immediate escalation for electrical or motor faults

---

## B3. Safety Gate Configuration

### Mandatory Safety Questions

1. Is the power cable, plug, or battery connector damaged?
2. Are there signs of burning, melting, or strong burnt smell?
3. Is the battery swollen, leaking, or cracked? (cordless models)
4. Is liquid visible inside the dust compartment or motor area?

### Outcomes if Risk Detected
- Job is locked immediately
- Device is placed in **red safety bin**
- Supervisor notification triggered

---

## B4. Visual Inspection Points

| Inspection Point | OK Definition | NOT OK Definition | Photo Required |
|-----------------|---------------|------------------|----------------|
| Housing          | No cracks, intact seams | Cracked or broken casing | Yes |
| Wheels           | Rotate freely | Jammed or missing | Yes |
| Buttons / Switch | Respond normally | Stuck or broken | Yes |
| Hose / Nozzle    | Clear, intact | Torn or blocked | Yes |

---

## B5. Basic Functional Test Definition

### Scripted Test Instructions
1. Connect device to certified test outlet
2. Ensure dust container is installed
3. Press power button once

### Safety Warnings
- Keep hands clear of nozzle
- Disconnect immediately if abnormal sound or smell occurs

### Allowed Observable Outcomes
- Runs normally
- Runs with abnormal noise or vibration
- Does not start

---

## B6. Performance / User-Visible Output Checks

Qualitative checks only:

- Does the device produce suction?
- Can it pick up test debris (sand/rice)?
- Does airflow feel normal at the nozzle?

Outcomes:
- Full suction
- Weak suction
- No suction

---

## B7. Approved Corrective Actions

Operators may perform only the following:

- Clean dust container
- Clear hose and nozzle blockages
- Replace filter (pre-approved type only)
- Remove wrapped debris from brush roll (manual, no tools)

### Explicitly Forbidden Actions
- Opening motor housing
- Electrical repair
- Battery cell replacement

---

## B8. Non-Repairable & Escalation Rules

Immediate escalation if:

- Device does not power on
- Persistent abnormal noise after cleaning
- Burning smell occurs
- Repeated failure after guided corrective actions

Responsibility:
- System initiates escalation
- Technician or supervisor reviews the escalation within their own organization
- Supervisor determines salvage or discard within their own organization

---

## B9. Reassembly & Finishing Checklist

Mandatory confirmations:

- Dust container empty and reinstalled
- Filter correctly installed
- Hose and attachments secured
- Exterior cleaned
- Cable neatly wound / battery removed

Final photo required.

---

## B10. Final Quality Classification Rules

| Classification | Definition |
|----------------|------------|
| A – Reconditioned | Fully functional, normal suction |
| B – Reconditioned | Functional, cosmetic wear |
| C – Limited | Reduced suction but usable |
| Reject | Safety or functional failure |

Classification is automatic and system-controlled.

---

## B11. Configuration Governance

- **Configuration owner:** Process Engineering Lead
- **Approval authority:** Quality & Safety Manager
- **Review frequency:** Every 6 months
- **Change log maintained:** Yes

---

## Appendix Example Rule

> **Operators do not “repair” vacuum cleaners.**
> They clean, check, and classify. Everything else escalates.
