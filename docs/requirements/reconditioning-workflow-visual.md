# Reconditioning Workflow Visual

> **Review status: Illustrative.** See the [requirements index](index.md). This illustrates older candidate behavior; 
> the [workflow model](../design/workflow-model.md) is authoritative for workflow behavior.

This document visualizes the workflow of device reconditioning based on the formalized configuration sections.

## Workflow Diagram

```mermaid
graph TD
    Start((Start)) --> InitialEvidence[Initial Evidence]
    InitialEvidence --> Identification[Identification]
    Identification --> RiskProfiling[Risk Profiling]
    RiskProfiling --> SafetyGate[Safety Gate]
    SafetyGate --> VisualInspection[Visual Inspection]
    VisualInspection --> FunctionalTest[Functional Test]
    FunctionalTest --> PerformanceValidation[Performance Validation]
    PerformanceValidation --> CorrectiveActions[Corrective Actions]
    CorrectiveActions --> Reassembly[Reassembly]
    Reassembly --> FinalQualityGate[Final Quality Gate]
    FinalQualityGate --> End((End))

    %% Escalation paths
    Identification -.->|Unsure/Mismatch| Escalation[Escalation Handling]
    SafetyGate -.->|Risk Detected| Escalation
    FunctionalTest -.->|Failure| Escalation
    PerformanceValidation -.->|Failure| Escalation
    FinalQualityGate -.->|Failure| Escalation

    Escalation --> TechnicianReview[Technician or Supervisor Review<br/>Own Organization]
    TechnicianReview -->|Authorized decision with justification: RESUME (to ON_HOLD) / REPAIR / SCRAP_DEVICE / TERMINATE| Reassembly
    TechnicianReview -->|Technician reject/scrap| End

    subgraph "Intake & Preparation"
        InitialEvidence
        Identification
        RiskProfiling
    end

    subgraph "Inspection & Testing"
        SafetyGate
        VisualInspection
        FunctionalTest
        PerformanceValidation
    end

    subgraph "Resolution & Completion"
        CorrectiveActions
        Reassembly
        FinalQualityGate
    end

    subgraph "Exception Handling"
        Escalation
        TechnicianReview
    end

    classDef intake fill:#e1f5fe,stroke:#01579b,stroke-width:2px;
    classDef inspection fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px;
    classDef resolution fill:#fff3e0,stroke:#ef6c00,stroke-width:2px;
    classDef exception fill:#fff4dd,stroke:#d4a017,stroke-width:2px,stroke-dasharray: 5 5;
    classDef startEnd fill:#eceff1,stroke:#455a64,stroke-width:2px;

    class InitialEvidence,Identification,RiskProfiling intake;
    class SafetyGate,VisualInspection,FunctionalTest,PerformanceValidation inspection;
    class CorrectiveActions,Reassembly,FinalQualityGate resolution;
    class Escalation,TechnicianReview exception;
    class Start,End startEnd;
```

## Suggested Section Descriptions

The following sections show an example of a division into multiple logical steps of the reconditioning workflow. The 
application allows flexibility in the subdivision in sections and naming them.

| Section Name | Description |
| :--- | :--- |
| **initial-evidence** | Mandatory "as received" photo documentation. |
| **identification** | Device category selection and UNU-key assignment. |
| **risk-profiling** | Defining risk attributes (e.g., battery, heating elements). |
| **safety-gate** | Non-negotiable first safety check. |
| **visual-inspection** | External checklist for housing, controls, and ports. |
| **functional-test** | Basic scripted tests (e.g., does it power on?). |
| **performance-validation** | Qualitative testing (heat, sound, movement). |
| **corrective-actions** | Approved resolutions (e.g., cleaning, component reseating). |
| **reassembly** | Finishing checklist and reinstallation confirmation. |
| **final-quality-gate** | Repeated functional tests and outcome classification. |
| **escalation-handling** | Automatic or manual "Hard Stop" locking of a job. |
| **technician-review** | Review by a technician or supervisor in their own organization; resolving an escalation using `RESUME` (to `ON_HOLD`), `SCRAP_DEVICE`, `REPAIR`, or `TERMINATE` requires justification and an audit record. |

---
*Derived from `docs/analysis/sectionType_vs_ruleType_Analysis.md`*
