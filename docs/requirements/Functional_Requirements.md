# Functional Requirements for a Guided Reconditioning Application

> **Review status: Needs review.** See the [requirements index](index.md); workflow, safety and evidence requirements need reconciliation. The [workflow model](../design/workflow-model.md) is authoritative for workflow behavior.

This document specifies **functional requirements** for a guided application that supports 
**non-technical operators** in reconditioning household electrical and electronic devices. 
The requirements are **device-agnostic by default** and rely on configuration rather than 
custom development for individual device types.

Where customization is required, this is explicitly marked as:

> 🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**

---

## 1. Purpose & Scope

### 1.1 Purpose
The application shall enable non-technical operators to safely, consistently, and traceably:
- Inspect
- Test
- Recondition
- Classify or escalate

household electrical and electronic devices by following **system-controlled, guided workflows**.

### 1.2 Scope
In scope:
- Household electrical devices (e.g. kettles, vacuum cleaners, fans)
- Household electronic devices (e.g. radios, monitors, small appliances with electronics)

Out of scope by default (handled via escalation):
- Industrial equipment
- Medical devices
- Devices requiring certified or licensed repair

---

## 2. User Roles & Authentication

The application delegates authentication to an external Identity and Access Management (IAM) provider using **OpenID
Connect (OIDC)**. All roles are also bound to the organization of the person that has the role.
This association does not limit the Administrator's system-wide authority.

### 2.1 Operator (Non-Technical)
- Executes guided workflows
- Makes observation-based selections only
- Cannot override safety, quality, or routing rules

### 2.2 Technician
- Inherits capabilities of Operator
- Reviews and handles escalated jobs (within their own organization)
- Can unlock or redirect jobs with justification

### 2.3 Supervisor
- Inherits capabilities of Technician within their own organization
- Monitors process quality
- Manages organization configurations and organization rules, including reference media concerning his organization configurations
- Manages users and permissions within his own organization

### 2.4 Administrator
- Is the system-wide superuser and manages global and organization configurations
- Configures device families and types
- Maintains rules, instructions, and reference media
- Manages users and permissions
- Monitors process quality system-wide

These are intended role boundaries; implementation of organization and job authorization must be verified separately. Detailed job ownership and approval authority remain to be defined.

---

## 3. Core Design Principles

The application shall:

1. Replace technical reasoning with system guidance
2. Restrict user input to predefined choices
3. Enforce mandatory steps and quality gates
4. Automatically record all actions
5. Treat escalation as a valid and expected outcome

> **Design rule:** If an operator must reason technically, the workflow is incorrectly designed.

---

## 4. Job Lifecycle Management

### 4.1 Job Initialization
The system shall:
- Create a new job when a device ID is scanned or entered
- Require an initial “as received” photo
- Assign a unique job identifier

Constraints:
- Job cannot proceed without required evidence
- Operator cannot modify job identifiers

---

## 5. Device Identification & Classification

### 5.1 Device Category Selection
The application shall require selection of a device category using images rather than text. Device categories shall be taken from the UNU-keys list. See Appendix for details.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Examples:
- Dishwashers
- Vacuum cleaners
- Portable Audio & Video
- Flat Panel Display

### 5.2 Device Risk Profiling
The system shall assign a risk and workflow profile based on selected attributes.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Attributes may include:
- Battery present (Yes/No)
- Heating element present (Yes/No)
- Exposure to mains voltage (Yes/No)
- Presence of moving parts (Yes/No)

---

## 6. Safety Gate Module
The Safety Gate is a mandatory step in the workflow. It is the first step that operators must complete. 
If the Safety Gate is not passed, the job is immediately locked.

### 6.1 Universal Safety Screening
The application shall present observation-only safety questions, such as:
- Visible cable or plug damage?
- Signs of burning, melting, or overheating?
- Swollen, leaking, or damaged batteries?
- Evidence of liquid ingress?

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Additional safety checks (e.g. pressure, heat, sharp parts).

### 6.2 Safety Enforcement
If any safety risk is confirmed:
- Job is immediately locked
- Operator receives clear physical handling instructions
- The Supervisor is notified; escalation is available for Technician or Supervisor review in the job's organization

Operators shall not override safety locks.

---

## 7. External Visual Inspection

### 7.1 Inspection Checklist
The application shall guide inspection of:
- Housing integrity
- Controls (buttons, dials, switches)
- Connectors and ports
- Removable or moving parts

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Inspection points per device category.

### 7.2 Evidence Capture
- Photos are mandatory when defects are reported
- All photos are attached to the job record

---

## 8. Basic Functional Test

### 8.1 Scripted Test Instructions
The application shall:
- Display standardized, safe test instructions
- Warn before energizing devices

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Definition of "basic function" per device category, explaining clearly what can be expected from a 'normally working' device.

### 8.2 Observable Outcomes
Operators may select only:
- Functions normally
- Functions abnormally
- Does not function

System routing is automatic.

---

## 9. Performance / Function Validation

### 9.1 Qualitative Testing
The application shall rely on qualitative outcomes rather than measurements.

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Examples:
- Produces heat
- Produces sound
- Produces movement
- Responds to user input

---

## 10. Common Issue Resolution

### 10.1 Guided Corrective Actions
The system shall guide only pre-approved actions such as:
- Cleaning
- Reseating components
- Replacing consumables
- Clearing obstructions

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Allowed actions per device family.

### 10.2 Component Condition Recognition
The application shall present visual reference examples (e.g. clean / dirty / damaged).

All replacements must be system-recorded.

---

## 11. Escalation & Non-Repairable Handling

### 11.1 Escalation Triggers
Automatic escalation shall occur when:
- Functional tests fail
- Risk conditions persist
- Device exceeds operator authorization

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Escalation rules per category.

### 11.2 Escalation Handling
- Job is locked
- Final evidence is captured
- Review by a Technician or Supervisor in the job's organization is initiated
- Unlocking or redirecting requires justification and an audit record; safety restrictions still apply

---

## 12. Reassembly & Finishing

### 12.1 Mandatory Finishing Checklist
The application shall require confirmation that:
- All parts are reinstalled
- Consumables are replaced where required
- Device is externally cleaned
- Accessories are prepared

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**

### 12.2 Final Evidence
- Final "ready for next stage" photo is mandatory

---

## 13. Final Quality Gate & Classification

### 13.1 Repeat Functional Test
Key functional tests shall be repeated and must succeed.

### 13.2 Automated Outcome Classification
The system shall:
- Assign outcome automatically (e.g. Reconditioned / Limited / Reject)
- Prevent operator grading overrides without supervisor approval

🔧 **[DEVICE-SPECIFIC CONFIGURATION REQUIRED]**
Classification logic and labels.

---

## 14. Data Logging & Traceability

The system shall record:
- All user actions
- Observations and selections
- All photos and evidence
- Part replacements
- Escalations and overrides

Data shall be immutable after job closure and linked to:
- Device ID
- Operator ID
- Workflow version

---

## 15. Supervisor & Management Functions

Supervisor functions are limited to the Supervisor's own organization. Supervisors can also perform the Technician escalation-review capabilities described in section 11.

### 15.1 Dashboards
The system shall support monitoring of:
- Escalations
- Step failure rates
- Device category performance

### 15.2 Continuous Improvement Support
The system shall provide data to improve workflows rather than rely on retraining staff.

---

## 16. Non-Functional Requirements (High-Level)

- Tablet-friendly, shop-floor usable UI
- Visual-first interaction design
- Multi-language support
- Role-based access control
- Audit-ready logging

---

## 17. Configuration Governance & Approval Workflow

The system shall ensure that all changes to device configurations and workflows follow a controlled process.

### 17.1 Versioning & Immutability
- Every configuration change shall create a new version.
- Published versions shall be immutable.

### 17.2 Approval Lifecycle
The system shall support a multi-stage lifecycle for configurations:
1. **Draft**: Working version under modification.
2. **Pending Approval**: Version locked for review.
3. **Approved**: Version verified but not yet active.
4. **Published**: The active version used on the shop floor.

### 17.3 Mandatory Review
- The system shall support configurable approval rules (e.g., four-eyes principle).
- Configuration changes must be approved by a user with a different role or higher authority than the creator.

### 17.4 Layered Configuration & Inheritance
The system shall support a layered configuration model to allow for both standardization and localization.

1. **Base Configuration**: Administrators shall be able to define global standard workflows and rules for each device family.
2. **Organization Overrides**: Supervisors shall be able to define overrides for their own organization; Administrators shall be able to manage overrides for any organization. Approval and safety safeguards remain applicable.
3. **Inheritance Logic**: The system shall support different override modes for configuration sections:
    - **Inherit**: Use the base configuration value.
    - **Replace**: Completely replace the base section with organization-specific content.
    - **Merge/Append**: Combine base rules with organization-specific rules.
4. **Effective Configuration Resolution**: The system shall automatically resolve the "effective" configuration for a job based on the device family and the operator's organization at runtime.

---

## Architectural Insight

> **This is one application with many configurations, not many applications.**

Complexity belongs in configuration, rules, and content — never in the operator’s head.

---

## Appendix: UNU Keys

| UNU KEY | DESCRIPTION | EXAMPLES                                          |
| --- | --- |---------------------------------------------------|
| 0001 | Central Heating (household installed) |                                                   |
| 0002 | Photovoltaic Panels (incl. inverters) |                                                   |
| 0101 | Professional Heating & Ventilation (excl. cooling equipment) |                                                   |
| 0102 | Dishwashers |                                                   |
| 0103 | Kitchen equipment | Large furnaces, ovens, cooking equipment          |
| 0104 | Washing Machines (incl. combined dryers) |                                                   |
| 0105 | Dryers (wash dryers, centrifuges) |                                                   |
| 0106 | Household Heating & Ventilation | Hoods, ventilators, space heaters                 |
| 0108 | Fridges (incl. combi-fridges) |                                                   |
| 0109 | Freezers |                                                   |
| 0111 | Air Conditioners (household installed and portable) |                                                   |
| 0113 | Professional cooling equipment | Large air conditioners, cooling displays          |
| 0114 | Microwaves (incl. combined, excl. grills) |                                                   |
| 0201 | Other small household equipment | Small ventilators, irons, clocks, adapters        |
| 0202 | Equipment for food preparation | Toasters, grills, food processing, frying pans    |
| 0203 | Small household equipment for hot water preparation | Coffee, tea, water cookers                        |
| 0204 | Vacuum Cleaners (excl. professional) |                                                   |
| 0205 | Personal Care equipment | Toothbrushes, hairdryers, razors                  |
| 0302 | Desktop PCs (excl. monitors, accessories) |                                                   |
| 0303 | Laptops (incl. tablets) |                                                   |
| 0304 | Printers | Scanners, multi -functionals, faxes               |
| 0305 | Telecommunication equipment | Cordless phones, answering machines               |
| 0306 | Mobile Phones (incl. smartphones, pagers) |                                                   |
| 0307 | Professional IT equipment | Servers, routers, data storage, copiers           |
| 0308 | Cathode Ray Tube Monitors |                                                   |
| 0309 | Flat Display Panel Monitors (LCD, LED) |                                                   |
| 0401 | Small Consumer Electronics | Headphones, remote controls                       |
| 0402 | Portable Audio & Video | MP3, e-readers, car navigation                    |
| 0403 | Music Instruments, Radio, Hi-Fi (incl. audio sets) |                                                   |
| 0404 | Video and projectors | Video recorders, DVD, Blue Ray, set-top boxes     |
| 0405 | Speakers |                                                   |
| 0406 | Cameras | Camcorders, photo & digital still cameras         |
| 0407 | Cathode Ray Tube TVs |                                                   |
| 0408 | Flat Display Panel TVs (LCD, LED, Plasma) |                                                   |
| 0501 | Small lighting equipment (excl. LED & incandescent) |                                                   |
| 0502 | Compact Fluorescent Lamps (incl. retrofit & non-retrofit) |                                                   |
| 0503 | Straight Tube Fluorescent Lamps |                                                   |
| 0504 | Special Lamps | Professional mercury, high & low pressure sodium  |
| 0505 | LED Lamps (incl. retrofit LED lamps) |                                                   |
| 0506 | Household Luminaires (incl. household incandescent fittings & household LED luminaires) |                                                   |
| 0507 | Professional Luminaires (offices, public space, industry) |                                                   |
| 0601 | Household Tools | Drills, saws, high pressure cleaners, lawn mowers |
| 0602 | Professional Tools | For welding, soldering, milling                   |
| 0702 | Game Consoles |                                                   |
| 0703 | Leisure equipment | Sports equipment, electric bikes, juke boxes      |
| 0801 | Household medical equipment | Thermometers, blood pressure meters               |
| 0802 | Professional medical equipment | Hospital, dentist, diagnostics                    |
| 0901 | Household Monitoring & Control equipment (alarm, heat, smoke, excl. screens) |                                                   |
| 0902 | Professional Monitoring & Control equipment | Laboratory, control panels                        |
| 1001 | Non-cooled Dispensers | For vending, hot drinks, tickets, money           |

## 13. Security

### 13.1 Authentication & SSO
The application shall:
- Use OpenID Connect (OIDC) for user authentication.
- Integrate with external IAM providers (e.g., Service Hub, Keycloak).
- Support Single Sign-On (SSO) across the reconditioning environment.

### 13.2 Authorization
- Access control shall be enforced via JSON Web Tokens (JWT).
- Roles (Operator, Technician, Supervisor, Administrator) shall be mapped from IAM token claims.
- Technician and Supervisor organization boundaries and Administrator system-wide authority are authorization requirements, not a claim that current job endpoints enforce them.
- All API requests must be authorized with a valid bearer token.
