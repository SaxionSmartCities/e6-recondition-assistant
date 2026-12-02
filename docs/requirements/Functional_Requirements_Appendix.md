# Functional Requirements Appendix

> **Review status: Needs review.** See the [requirements index](index.md). The configuration and safety-outcome assumptions require reconciliation with the [workflow model](../design/workflow-model.md).

(See main document for full requirements. This appendix defines how device-specific configuration is applied.)

---

# Appendix A – Device Configuration Template

This appendix describes how individual device families are configured within the guided reconditioning 
application **without changing core application logic**.

Each device family (e.g. vacuum cleaners, kettles, laptops) shall have **one configuration record** 
conforming to this template.

---

## A1. Device Family Metadata

- **Device family name:**
- **Device family ID:**
- **Typical examples:**
- **Included models / variants:**
- **Explicitly excluded models:**

Purpose: Defines the scope of the configuration and prevents accidental misuse.

---

## A2. Risk Profile Configuration

Define observable risk characteristics used by the system.

- Battery present (Yes / No)
- Heating element present (Yes / No)
- Mains voltage exposure (Yes / No)
- Capacitors with stored energy (Yes / No)
- Sharp, hot, or fast-moving parts (Yes / No)

**Result:**
- Assigned risk level (Low / Medium / High)
- Determines mandatory safety gates and escalation thresholds

---

## A3. Safety Gate Configuration

List the **mandatory safety questions** for this device family.

For each question:
- Question text (observation-only)
- Reference images (safe vs unsafe)
- Outcome if risk detected (lock / escalate / discard)

Example:
- "Is the power cable damaged?"
- "Are there signs of overheating?"

---

## A4. Visual Inspection Points

Define all external inspection items required.

For each inspection point:
- Name (e.g. Housing, Controls, Connectors)
- What "OK" looks like (image)
- What "NOT OK" looks like (image)
- Evidence required if defect found (photo Yes / No)

---

## A5. Basic Functional Test Definition

Define what "basic function" means for this device family.

Include:
- Scripted test instructions
- Operator safety warnings
- Allowed observable outcomes

Examples of outcomes:
- Functions normally
- Functions abnormally
- Does not function

---

## A6. Performance / User-Visible Output Checks

Define qualitative checks that confirm usable performance.

Examples:
- Produces heat
- Produces sound
- Moves correctly
- Responds to user input

No measurements or diagnostics allowed.

---

## A7. Approved Corrective Actions

List **only those actions operators are allowed to perform**.

Examples:
- Cleaning specific areas
- Replacing user-accessible consumables
- Clearing obstructions
- Reseating connectors

For each action:
- Required tools
- Safety notes
- Reference media

---

## A8. Non-Repairable & Escalation Rules

Define conditions requiring escalation.

Examples:
- Fails basic functional test
- Emits smell, smoke, or sparks
- Damage beyond cosmetic level
- Model explicitly excluded from handling

For each condition:
- Immediate action required
- Responsibility (system, technician, or supervisor); technician and supervisor review is limited to their own organization

---

## A9. Reassembly & Finishing Checklist

Define mandatory finishing checks.

Examples:
- All parts reinstalled
- Consumables replaced
- Housing fully closed
- Device externally cleaned

Specify evidence requirements per item.

---

## A10. Final Quality Classification Rules

Define outcome categories.

Examples:
- Reconditioned – Fully functional
- Reconditioned – Cosmetic wear
- Limited functionality
- Rejected

Rules shall be:
- Deterministic
- System-enforced
- Not operator-editable

---

## A11. Configuration Governance

- Configuration owner:
- Approval authority:
- Review frequency:
- Change log maintained (Yes / No)

Purpose: ensures traceability, safety, and controlled evolution of device handling rules.

---

## Appendix Design Rule

> **If a configuration requires explaining technical theory to an operator, the configuration is incorrect.**

All complexity must remain inside:
- Rules
- Content
- System logic

Never inside the operator’s decision-making.
