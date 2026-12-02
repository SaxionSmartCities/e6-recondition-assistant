# Application to Support Non-Technical Reconditioning Staff

> **Review status: Needs review.** See the [requirements index](index.md). This describes product intent, not proof of implementation.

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

- **Operator:** follows guided, observation-based workflows without overriding safety or quality gates.
- **Technician:** inherits Operator capabilities, reviews escalations in their own organization, and can unlock or redirect jobs with justification.
- **Supervisor:** works only within their own organization, inherits Technician capabilities, and manages its configurations, reference media, users, and permissions.
- **Administrator:** system-wide superuser who manages global and organization configurations as well as system 
  settings and users. has supervisor permissions within their own organization and read-only job access elsewhere.

These are requirements for the role model, not a claim that authorization is already enforced. Existing safety and configuration approval safeguards remain applicable.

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
All work is performed through **mandatory, step-by-step workflows** defined by the system.

### Key Characteristics
- Linear progression (no free navigation)
- One task per screen
- System controls the order of steps
- Conditional branching handled automatically

### Operator Actions
- Select from predefined options
- Confirm completion of steps
- Capture required evidence (photos, scans)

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
- Automatic consistency checks
- No free-text diagnosis or reasoning

### Quality Gates
- Mandatory steps that cannot be skipped
- Automatic validation before proceeding
- Locked steps when requirements are unmet

### Effect
Correct actions become the easiest actions.

---

## 6. Layer 4: Safety & Escalation Support

### Description
Safety is enforced through **hard stops**, not warnings.

### Safety Controls
- Mandatory safety screening at start
- Immediate job locking upon detected risk
- Clear physical instructions (e.g. move to safety bin)

### Escalation Philosophy
Escalation is a **successful outcome**, not a failure.

### Operator Options
- "I am unsure"
- "Device differs from instructions"
- "Unexpected behavior observed"

System handles routing and notifications.

---

## 7. Layer 5: Feedback & Learning Loops

### Description
Learning occurs *through outcomes*, not training sessions.

### Operator Feedback
- Confirmation of correct completion
- Visibility of returns or rejections (where appropriate)

### Supervisor Feedback
- Limited to the supervisor's own organization
- Error rates per step
- Escalation frequency
- Workflow bottlenecks

### Administrator Feedback
- System-wide analysis
- Usage by organizations
- Escalation frequency
- Workflow bottlenecks
- Device quality metrics

### Purpose
Continuously improve workflows instead of relying on staff improvement alone.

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
- All actions must be system-recorded

---

## 10. Key Takeaway

> **If an operator needs to think technically, the support model is insufficient.**

A well-designed guided system enables safe, scalable, and consistent reconditioning by non-technical staff.
