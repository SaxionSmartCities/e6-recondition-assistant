# Device Eligibility Decision Tree
# Qualification for Non-Technical Reconditioning Handling

> **Review status: Proposed; deferred beyond MVP; needs review.** See the [requirements index](index.md). This tree is not an approved operational policy. Automatic enforcement and device exclusions require product and safety review and are not established by the [workflow model](../design/workflow-model.md).

This decision tree defines **which devices qualify for handling by non‑technical operators** within the guided reconditioning system.

It is designed to:
- Prevent unsafe or non‑compliant handling
- Clearly separate *eligible* vs *specialist‑only* devices
- Be enforceable by the system, not by human judgment

This decision tree is intended to be implemented as **logic and gates in the application**, not as training material alone.

---

## 1. Design Principle

> **Eligibility is a system decision, not an operator decision.**

If eligibility depends on an operator assessing technical complexity, the device is **not eligible**.

---

## 2. High-Level Eligibility Flow

**Start → Device Arrives → Eligibility Check → One of Two Outcomes**

- ✅ Eligible for non‑technical reconditioning
- ❌ Not eligible → Specialist handling / discard / recycling

---

## 3. Step-by-Step Eligibility Decision Tree

### STEP 1 – Product Category Check

**Question:** Is this a *household electrical or electronic device* intended for consumer use?

- ✅ YES → Continue to Step 2
- ❌ NO → Not eligible (industrial, medical, professional equipment)

---

### STEP 2 – Regulatory Exclusion Check

**Question:** Does the device fall under excluded regulatory categories?

Excluded examples:
- Medical devices
- Industrial machinery
- Devices requiring licensed servicing

- ✅ NO → Continue to Step 3
- ❌ YES → Not eligible

---

### STEP 3 – Voltage & Energy Exposure Check

**Question:** Can the device expose the operator to:
- Live high voltage during normal inspection?
- Stored high energy (large capacitors, pressure, heat)?

- ✅ NO → Continue to Step 4
- ❌ YES → Not eligible for non‑technical handling

---

### STEP 4 – Repair Complexity Boundary

**Question:** Can **all allowed actions** be limited to:
- External inspection
- Cleaning
- Replacing consumables
- Simple reassembly

*(No soldering, no electronics repair, no sealed-unit opening)*

- ✅ YES → Continue to Step 5
- ❌ NO → Not eligible

---

### STEP 5 – CE Conformity Preservation Check

**Question:** Can the device be reconditioned **without changing its original CE‑relevant design**?

- ✅ YES → Continue to Step 6
- ❌ NO → Not eligible (specialist only)

---

### STEP 6 – Testability by Observation

**Question:** Can device functionality be validated using **purely observable outcomes**?

Examples:
- Turns on
- Produces heat / sound / movement
- Responds to user controls

*(No instruments, meters, or diagnostics required)*

- ✅ YES → Continue to Step 7
- ❌ NO → Not eligible

---

### STEP 7 – Failure Safety Check

**Question:** If the device fails, can failure be:
- Detected early?
- Safely escalated?
- Prevented from reaching customers?

- ✅ YES → Eligible for non‑technical handling
- ❌ NO → Not eligible

---

## 4. Eligibility Outcomes

### ✅ Eligible for Non‑Technical Handling

All of the following are true:
- Consumer household device
- No regulatory exclusion
- No high‑risk energy exposure
- Only low‑risk corrective actions required
- CE conformity preserved
- Testable by observation

**Handled via:**
- Guided workflow
- Configuration rules
- Mandatory safety gates

---

### ❌ Not Eligible for Non‑Technical Handling

Any of the following are true:
- Requires diagnostic reasoning
- Requires internal electronic repair
- Requires licensed or certified work
- Failure modes are hard to detect or dangerous

**Handled via:**
- Specialist workflow
- Immediate escalation
- Direct recycling where applicable

---

## 5. Examples

### ✅ Typically Eligible
- Vacuum cleaners
- Kettles
- Coffee machines (non‑pressurized)
- Fans
- Simple audio speakers

### ❌ Typically Not Eligible
- Robot devices
- Microwaves
- Televisions
- Medical equipment
- Industrial power tools

---

## 6. System Implementation Notes

The application shall:
- Enforce this decision tree automatically
- Lock jobs failing eligibility
- Record eligibility decisions for audit

Operators shall:
- Never decide eligibility manually
- Only answer system‑prompted questions

---

## 7. Eligibility Design Rule

> **If you need to explain *why* a device is eligible, it probably isn’t.**

Eligibility must be self‑evident from observable characteristics and system rules.

---

_End of Device Eligibility Decision Tree_
