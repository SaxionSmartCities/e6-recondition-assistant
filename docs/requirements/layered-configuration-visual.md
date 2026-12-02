# Layered Configuration Model

> **Review status: Needs review.** See the [requirements index](index.md). This conceptual model, including site overrides, requires reconciliation and is not proof of implementation.

This document explains the layered configuration model used in the Guided Reconditioning Application. This model allows for global standardization while providing the flexibility needed for organization-specific requirements.

## Configuration Hierarchy

The application uses a four-layer approach to determine the final "effective" configuration for any given device reconditioning task.

```mermaid
graph TD
    subgraph "Layer 1: Global Base"
        Base[<b>Device Family Base Configuration</b><br/>Defined by Administrator<br/>Covers standard safety and quality rules]
    end

    subgraph "Layer 2: Organization Overrides"
        Organization[<b>Organization-Specific Overrides</b><br/>Managed by Administrator or own-organization Supervisor<br/>Subject to applicable safeguards]
    end

    subgraph "Layer 3: Site Overrides"
        Site[<b>Site-Specific Overrides</b><br/>Subject to applicable safeguards]
    end

    subgraph "Layer 4: Effective Configuration"
        Effective[<b>Effective Payload</b><br/>Runtime resolved configuration<br/>Used by the Operator and Technician in the workflow]
    end

    Base -->|Inherit / Override| Organization
    Organization -->|Inherit / Override| Site
    Site -->|Resolve| Effective
    
    style Base fill:#e1f5fe,stroke:#01579b,stroke-width:2px
    style Organization fill:#fff3e0,stroke:#ef6c00,stroke-width:2px
    style Site fill:#fff3e0,stroke:#ef6c00,stroke-width:2px
    style Effective fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px
```

## How It Works

### 1. The Shared Rule Repository
Rules (Safety Gates, Inspection Points, etc.) are defined once in a central repository. This allows the same "Mains Cable Check" rule to be reused across 40+ different device families, ensuring consistency and simplifying updates.

### 2. Configuration Versions
Each Device Family has a **Base Configuration Set**. When an organization needs to customize the workflow (e.g., adding a specific brand-related check), its supervisor or an administrator manages an **Organization Override Set**. Approval requirements and locked safety sections remain applicable.

### 3. Override Modes
When an Organization layer interacts with the Base layer, it does so at the **Section** level using specific modes:

| Mode | Behavior | Use Case |
| :--- | :--- | :--- |
| **INHERIT** | Use the base configuration exactly as is. | Standard safety checks that shouldn't change. |
| **REPLACE** | Completely ignore the base section and use the org-specific one. | Custom inspection protocols. |
| **MERGE** | Combine fields from both layers. | Adding extra metadata or instructions to a base rule. |
| **APPEND** | Add new rules to the end of the existing base list. | Adding brand-specific validation steps. |
| **LOCKED** | Prevent any organization from overriding this section. | Critical regulatory safety requirements. |

## Data Model Relationships

The following diagram shows how these concepts are linked in the proposed data model:

```mermaid
classDiagram
    class DeviceFamily {
        String familyCode
        String name
    }
    class ConfigurationSet {
        String name
        String scopeType
    }
    class ConfigurationVersion {
        Integer versionNumber
        String status
    }
    class ConfigurationSection {
        String overrideMode
        Integer sortOrder
    }
    class ConfigSectionDefinition {
        String name
        RuleType ruleType
    }
    class Rule {
        String ruleKey
        RuleType ruleType
        String content
    }

    DeviceFamily "1" -- "0..*" ConfigurationSet
    ConfigurationSet "1" -- "0..*" ConfigurationVersion
    ConfigurationVersion "1" -- "0..*" ConfigurationSection
    ConfigurationSection "0..*" -- "1" ConfigSectionDefinition
    ConfigurationSection "1" -- "0..*" Rule : via ConfigSectionRule
    Rule "0..*" -- "0..*" DeviceFamily : Scoping
```

