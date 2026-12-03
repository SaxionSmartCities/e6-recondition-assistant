# MVP Definition: Guided Reconditioning Application

> **Review status: Needs review.** See the [requirements index](index.md). This is a planning snapshot; priorities need reconciliation with the requirements and stories.

This document lists the functions included Guided Reconditioning Application, as derived from the Functional Requirements.
All functions marked as _Must_ are included in the Minimum Viable Product (MVP).

## MoSCoW Categorization
To prioritize the delivery of these functions, the MoSCoW method is used:
- **Must Have (M):** Critical requirements that form the core of the application and form the MVP. Without these, the product cannot be used.
- **Should Have (S):** Important requirements that are not vital for the initial release but add significant value.
- **Could Have (C):** Desirable requirements that will be implemented if time and resources permit.
- **Won't Have (W):** Requirements that are out of scope for the current application but may be considered for future versions.

## 1. User Authentication & Role Management
- **[M] Role-Based Access Control (RBAC):** Operator, Technician, Supervisor, and Administrator roles. Technicians review escalations in their own organization; supervisors are limited to their own organization and can do technician work. Administrators are system-wide superusers who manage global and organization configurations.
- **[M] User Login:** Secure authentication for all users.

## 2. Job Lifecycle Management
- **[M] Job Initialization:** Create new jobs via device ID scan or manual entry.
- **[S] Initial Evidence Capture:** Mandatory "as received" photo requirement.
- **[M] Unique Job Identification:** Automatic assignment of traceable job IDs.
- **[M] Data Persistence:** Immutable recording of all actions, observations, and photos.

## 3. Device Identification & Classification
- **[M] Type or Category Selection:** Selection of device type or UNU-key device categories based on an earlier 
registration (e.g., by the decision support system) or
 by manual selection of the product class device. Manual selection is not desirable for a production system.
- **[S] Visual Category Selection:** Image-based selection of UNU-key device categories.
- **[C] Risk Profiling:** Automatic assignment of risk and workflow profiles based on device attributes (battery, 
  heating element, mains voltage, moving parts).

## 4. Safety Gate Module
- **[M] Universal Safety Screening:** Guided observation-only safety questions (cables, burning signs, batteries, leaks).
- **[M] Safety Enforcement:** Automatic job locking and escalation upon safety risk confirmation if configured.
- **[S] Physical Handling Instructions:** Display of safety protocols for hazardous devices.

## 5. External Visual Inspection
- **[M] Guided Checklist:** Step-by-step inspection, e.g., of housing, controls, connectors, and parts.
- **[S] Mandatory Defect Evidence:** Required photo capture for any reported defects.

## 6. Functional Testing
- **[S] Scripted Test Instructions:** Standardized instructions with safety warnings.
- **[S] Observable Outcome Recording:** Simplified selection of test results (Normal/Abnormal/Does not function).
- **[S] Qualitative Performance Validation:** Qualitative testing checks (heat, sound, movement).

## 7. Guided Issue Resolution
- **[M] Approved Corrective Actions:** Guidance for corrective actions, e.g., cleaning, reseating, and consumable 
  replacement.
- **[S] Visual Reference Library:** Example images for component condition recognition (clean/dirty/damaged).
- **[C] Replacement Logging:** Recording of all parts replaced during the process.

## 8. Escalation & Exception Handling
- **[M] Automatic Escalation Triggers:** System-driven escalation for failed tests or persistent risks.
- **[M] Escalation Review:** Technicians and supervisors can review, unlock, or redirect escalated jobs in their own organization, subject to safety safeguards.
- **[S] Justification Logging:** Recording and audit of unlock or redirect reasons.

## 9. Reassembly & Quality Assurance
- **[S] Finishing Checklist:** Confirmation of parts reinstallation and cleaning.
- **[S] Final Evidence Capture:** Mandatory "ready for next stage" photo.
- **[S] Repeat Functional Test:** Final verification of key device functions.

## 10. Classification & Closure
- **[S] Automated Outcome Classification:** System-assigned final status (Reconditioned / Limited / Reject).
- **[M] Job Closure:** Finalization and locking of the immutable job record.

## 11. Administration & Monitoring
- **[S] Workflow Configuration:** Administrator interface to manage device categories, rules, and instructions system-wide.
- **[S] Layered Configuration Management:** Supervisor  management of Organization-level overrides.
- **[M] Effective Configuration Resolution:** Automatic runtime merging of configuration layers for specific jobs.
- **[W] Configuration Approval Workflow:** Multi-stage approval process (Draft/Pending/Published) for workflow changes.
- **[C] Supervision Dashboards:** Monitoring of escalations, failure rates, and performance within the supervisor's organization.
- **[S] Audit Logging:** Traceable logs of all user actions linked to Device ID, Operator, and Workflow version.
- **[W] Multi-language Support:** Base infrastructure for localized UI.
