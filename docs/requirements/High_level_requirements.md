# Application to Support Non-Technical Reconditioning Staff

> **Review status: Authoritative.** See the [requirements index](index.md). This describes product intent, not proof of 
> implementation.
> The accepted configuration-selection requirements are not yet implemented; see [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance).

This document describes a **guided, layered support model** for employees who recondition household electrical and electronic devices without requiring technical expertise. The model focuses on replacing individual skill with system support.

---
## Context

A waste collection center has a repair shop where employees recondition collected (second-hand) electrical and
electronic devices. The employees are not technically skilled. The key is to reduce cognitive load, 
prevent errors, and guide decisions step by step. Think less like “training technicians” and more like 
building a guided work system around them.
---

## 1. Guiding Principle

> **Replace skill with system.** The application, process, and tools must absorb technical complexity so 
> employees only need to observe, follow instructions, and make simple selections.

Operators should never be required to diagnose, calculate, or reason technically.

## Roles and scope

- **Operator:** follows guided, observation-based workflows without overriding safety or quality gates. The primary operational interface runs on shop-floor tablets in portrait orientation, optimized for touch-first ergonomics without hover dependencies.
- **Technician:** inherits Operator capabilities, reviews escalations in their own organization, and can resolve escalated jobs with justification using the authoritative decision set: RESUME (to ON_HOLD), SCRAP_DEVICE, REPAIR, and TERMINATE. Diagnostic review and repair forms are operated on touch-first shop-floor tablets or workstations.
- **Supervisor:** works only within their own organization, inherits Technician capabilities, and manages its configurations, reference media, users, and permissions. Governance, configuration authoring, and preview simulations run on desktop workstations with keyboard and mouse.
- **Administrator:** system-wide superuser who manages global and organization configurations as well as system 
  settings and users. has supervisor permissions within their own organization and read-only job access elsewhere, operating via desktop workstations.

The Landing Page (`/`) supports hybrid access on both shop-floor tablets (for rapid intake and job resumption) and desktop browsers (for queue monitoring). Specific client form factor and interaction requirements are documented in [Functional Requirements §16](Functional_Requirements.md#16-client-form-factors--interaction-requirements).

These are requirements for the role model, not a claim that authorization is already enforced. Safety safeguards remain applicable; configuration approval is an optional future feature.

For configuration selection, a job requires a predefined device type and uses its organization's published type and/or family configuration. Global configurations are examples, not automatic bases or fallbacks. The detailed selection and snapshot rules are in the [workflow model](../design/workflow-model.md#workflow-configuration) and [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance); they are not a claim of implementation.

---

## 2. Layered Support Overview

The model consists of **five reinforcing layers**:

1. Guided workflows
2. Visual and contextual instructions
3. Decision control and error prevention
4. Safety and escalation mechanisms
5. Feedback and learning loops

Each layer reduces risk, inconsistency, and training burden.

---

## 3. Layer 1: Guided Workflows (Structural Support)

### Description
All work is performed through **step-by-step workflows** defined by the system.

### Key Characteristics
- Linear progression, mostly forward. Backward under condition possible to correct a mistake. 
- Present work in manageable steps
- System controls the order of steps
- Conditional branching handled automatically

### Operator Actions
- Select from predefined options
- Confirm completion of steps
- Capture evidence (photos, scans) if required.

### Example
- "Does the device power on?" → Yes / No
- System determines next step automatically

---

## 4. Layer 2: Visual & Contextual Instructions (Cognitive Support)

### Description
Instructions are **shown, not explained**.

### Design Guidelines
- Use photos of real devices
- Highlight relevant parts visually
- Short sentences (max one action per instruction)
- No technical terminology where possible

### Supported Media
- Comparison images (OK vs NOT OK)
- Short videos (20–60 seconds)
- Icons and color coding

### Goal
Reduce reading, interpretation, and memory demands.

---

## 5. Layer 3: Decision Control & Error Prevention

### Description
The system controls decisions by **constraining choices**.

### Mechanisms
- Binary questions (Yes/No)
- Predefined multiple-choice responses
- Guidance to prevent errors
- No free-text diagnosis or reasoning

### Quality Gates
- Mandatory steps that cannot be skipped
- Enforce required steps before proceeding
- Locked steps when requirements are unmet

### Effect
Correct actions become the easiest actions.

---

## 6. Layer 4: Safety & Escalation Support

### Description
Safety is enforced through **hard stops**, not warnings.

### Safety Controls
- Safety screening as configured; when a safety gate is included, it is the first workflow step.
- Immediate job locking upon failed safety rule
- Clear physical instructions (e.g. move to safety bin)

### Escalation Philosophy
Escalation is a **successful outcome**, not a failure.

### Operator Options
The Operator shall be able to request assistance from a Technician. Examples of reasons are: 
- "I am unsure"
- "Device differs from instructions"
- "Unexpected behavior observed"

Sending an explicit notification to a Technician or Supervisor is a planned feature.

---

## 7. Layer 5: Feedback & Learning Loops

Learning occurs *through outcomes*, not training sessions. The purpose is to continuously improve workflows instead 
of relying on staff improvement alone.

### Operator Feedback
- The system shall record corrections to a job’s recycling decision.
- As a planned feature, operators shall be able to view their own performance indicators, for example on an operator 
  dashboard. An (indicative) example of such indicators are the number of corrections of the final decision per month.

### Supervisor Feedback
This section is a planned feature.

- Limited to the supervisor's own organization
- Error rates per step
- Escalation frequency
- Workflow bottlenecks

### Administrator Feedback
This section is a planned feature.

- System-wide analysis
- Usage by organizations
- Escalation frequency
- Workflow bottlenecks
- Device quality metrics


---

## 8. Minimal Training Requirements

Employees (operators) require only:
- Basic safety awareness
- How to use the application
- How and when to escalate

All other knowledge is delivered **just-in-time** by the system.

---

## 9. Non-Negotiable Rules

- No technical diagnosis by operators
- No bypassing of safety or quality gates
- No reliance on memory or experience
- All workflow actions must be system-recorded
- Recording of configuration chganges is a planned feature.

---

## 10. Key Takeaway

> **If an operator needs to think technically, the support model is insufficient.**

A well-designed guided system enables safe, scalable, and consistent reconditioning by non-technical staff.
