# Layered Configuration Model

> **Review status: Illustrative.** This is a conceptual explanation, not proof of implementation.

A layered configuration combines a shared starting point with organization-specific choices. The result is a single effective configuration for a job, so the operator follows one workflow rather than working through the layers separately.

## From layers to a workflow

```mermaid
graph TD
    Device[Device type and family]
    Organization[Operator's organization]
    Global[Select global configuration<br/>Type first; family fallback]
    Org[Select organization configuration<br/>Type first; family fallback]
    Resolve[Combine selected configurations]
    Effective[Effective configuration<br/>Used by the job]
    Site[Site-specific configuration<br/>Future feature]

    Device --> Global
    Device --> Org
    Organization --> Org
    Global --> Resolve
    Org --> Resolve
    Resolve --> Effective
    Site -. Future resolution .-> Resolve
```

The global and organization selections are made independently. For example, a global configuration for a particular vacuum cleaner type can be combined with an organization's family configuration when that organization has no configuration for the type. The effective configuration is the result of resolution, not another input layer. Site-specific configuration and its resolution are future features, not part of current resolution.

## Combining configurations

The selected global configuration provides the shared starting point; the organization configuration can adapt it using override modes. Consider a base inspection section with two checks and an organization that wants an additional check:

| Mode | How to think about it |
| :--- | :--- |
| **Locked** | A protected rule stays unchanged by an override. |
| **Inherit** | Keep the base value. |
| **Replace** | Use the organization's section instead of the base section. |
| **Merge/Append** | Combine the base rules with the organization's rules, such as the additional check. |

These are illustrative choices, not recommendations for a particular device. Merge/append is shown as one mode; details such as ordering and conflict handling are not specified here. The interaction between a locked rule and a section-level replacement also needs clarification. Organization-specific choices remain subject to safety safeguards.

Configuration-wide settings are resolved separately from section content: an explicitly set organization value takes precedence, otherwise the global value is used, or the setting's default if neither layer sets a value.

## Versions and conceptual relationships

A configuration set can target a device type or family at a particular scope. Its versions capture changes over time; a published version is immutable, so later changes create a new version. Supervisors can publish their organization's configurations without approval; a staged approval process is an optional future feature.

The following diagram illustrates the concepts, not a prescribed database schema or implementation:

```mermaid
graph LR
    Target[Device type or family] --> Set[Configuration set<br/>Global or organization scope]
    Set --> Versions[Configuration versions]
    Versions --> Sections[Sections and rules]
    Versions --> Settings[Configuration-wide settings]
    Versions --> Resolution[Resolution for a job]
    Resolution --> Effective[Effective configuration]
```
