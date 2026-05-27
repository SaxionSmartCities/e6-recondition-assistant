# User Stories
# Guided Reconditioning Application – Household Electrical & Electronic Devices

This document converts the **generalized functional requirements** into **user stories** suitable for agile delivery.  
User stories are grouped by **epic**, aligned with the layered support model and eligibility framework.

Notation:
> **As a [role], I want [capability], so that [value].**

---

## EPIC 1 – Device Intake & Eligibility

### US‑1.1 Device intake
**As an operator**, I want to scan or enter a device ID when it arrives, **so that** the system creates a traceable job record.

**Acceptance criteria**
- Device ID is mandatory
- Job ID is generated automatically
- Job cannot proceed without ID

---

### US‑1.2 Capture "as received" condition
**As an operator**, I want to take an initial photo of the device, **so that** its incoming condition is documented.

**Acceptance criteria**
- Photo is mandatory
- Photo is stored with job record

---

### US‑1.3 Enforce eligibility decision tree
**As the system**, I want to automatically determine whether a device is eligible for non‑technical handling, **so that** unsafe or complex devices never enter guided workflows.

**Acceptance criteria**
- Eligibility questions are system‑driven
- Operator cannot override eligibility
- Ineligible devices are locked and escalated

---

## EPIC 2 – Device Identification & Risk Profiling

### US‑2.1 Device category selection
**As an operator**, I want to select the device category using images, **so that** I do not need technical knowledge.

**Acceptance criteria**
- Image‑based selection only
- Category must be selected before continuing

---

### US‑2.2 Risk profile assignment
**As the system**, I want to assign a predefined risk profile based on the device category, **so that** safety rules are applied automatically.

**Acceptance criteria**
- Risk indicators (battery, heat, voltage) are configuration‑based
- Risk profile determines workflow paths

---

## EPIC 3 – Safety Enforcement

### US‑3.1 Mandatory safety screening
**As the system**, I want operators to answer observation‑only safety questions, **so that** hazards are detected early.

**Acceptance criteria**
- Questions are Yes/No only
- Images illustrate safe vs unsafe

---

### US‑3.2 Enforce hard safety stops
**As the system**, I want to lock the job immediately when a safety risk is detected, **so that** unsafe devices cannot be processed further.

**Acceptance criteria**
- Job is locked automatically
- Supervisor is notified
- Operator cannot continue

---

## EPIC 4 – Visual Inspection

### US‑4.1 Guided external inspection
**As an operator**, I want to be guided through a visual inspection checklist, **so that** inspections are consistent.

**Acceptance criteria**
- One inspection item per screen
- Reference images available

---

### US‑4.2 Evidence capture on defects
**As the system**, I want to require photos when damage is reported, **so that** defects are auditable.

**Acceptance criteria**
- Photo mandatory when defect selected
- Photo linked to specific checklist item

---

## EPIC 5 – Functional Testing

### US‑5.1 Scripted basic function test
**As an operator**, I want the system to tell me exactly how to test basic functionality, **so that** I do not have to decide what to test.

**Acceptance criteria**
- Step‑by‑step test instructions
- Safety warnings shown

---

### US‑5.2 Observation‑only test outcomes
**As an operator**, I want to select only observable outcomes, **so that** I never diagnose technically.

**Acceptance criteria**
- Outcomes limited to predefined options
- System controls routing

---

## EPIC 6 – Guided Issue Resolution

### US‑6.1 Guided corrective actions
**As an operator**, I want to be guided through approved corrective actions only, **so that** I cannot perform unsafe repairs.

**Acceptance criteria**
- Only configuration‑approved actions shown
- Actions are step‑by‑step

---

### US‑6.2 Prohibit unauthorized actions
**As the system**, I want to block actions outside my authorization, **so that** CE conformity is preserved.

**Acceptance criteria**
- Forbidden actions are not selectable
- Attempt triggers escalation

---

## EPIC 7 – Escalation Handling

### US‑7.1 Automatic escalation
**As the system**, I want to escalate jobs automatically when defined failure conditions occur, **so that** operators never decide when to stop.

**Acceptance criteria**
- Escalation rules are configuration‑based
- Job is locked

---

### US‑7.2 Supervisor review
**As a supervisor**, I want to see all escalated devices, **so that** I can decide on specialist repair or disposal.

**Acceptance criteria**
- Escalated jobs listed separately
- Override actions are logged

---

## EPIC 8 – Reassembly & Finishing

### US‑8.1 Mandatory finishing checklist
**As an operator**, I want a final checklist before completion, **so that** devices leave in a consistent state.

**Acceptance criteria**
- Checklist items mandatory
- Cannot skip items

---

### US‑8.2 Final evidence capture
**As the system**, I want a final photo before job closure, **so that** finished condition is documented.

---

## EPIC 9 – Quality Classification

### US‑9.1 Automatic outcome classification
**As the system**, I want to assign the final device classification automatically, **so that** grading is consistent.

**Acceptance criteria**
- Operator cannot edit grades
- Rules are configuration‑driven

---

## EPIC 10 – Traceability & Compliance

### US‑10.1 Complete audit trail
**As a compliance officer**, I want all actions and evidence logged, **so that** audits can be passed without relying on human memory.

**Acceptance criteria**
- Immutable logs
- Linked to device and operator

---

### US‑10.2 WEEE & regulatory reporting support
**As a compliance officer**, I want the system to record WEEE category and disposition, **so that** legal reporting is supported.

---

## EPIC 11 – Administration & Continuous Improvement

### US‑11.1 Configurable workflows
**As an administrator**, I want to configure workflows per device family, **so that** the system scales without retraining staff.

---

### US‑11.2 Performance analytics
**As a manager**, I want insight into errors and escalations, **so that** I can improve processes instead of blaming operators.

---

## Global User Story Rule

> **Any user story that requires an operator to reason technically is invalid and must be redesigned.**

_End of User Stories_