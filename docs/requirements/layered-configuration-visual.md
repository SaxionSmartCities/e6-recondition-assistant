# Layered Configuration Model

> **Review status: Illustrative.** This conceptual explanation follows [§17.4](Functional_Requirements.md#174-layered-configuration--inheritance); it is not proof of implementation or an approved operational policy.

A job uses its organization's family and/or type configuration to produce one effective workflow. Global configurations are a library of examples, never automatic bases or fallbacks.

## From layers to a workflow

```mermaid
graph TD
    Device[Device type and family]
    Organization[Operator's organization]
    Type[Published organization type configuration<br/>if available]
    Family[Published organization family configuration<br/>if requested or family-only permitted]
    Resolve[Validate and resolve selected configurations]
    Effective[Effective configuration<br/>Used by the job]

    Device --> Type
    Device --> Family
    Organization --> Type
    Organization --> Family
    Type --> Resolve
    Family --> Resolve
    Resolve --> Effective
```

A predefined type is required. A published type configuration works alone or requests the latest published family configuration from the same organization; a missing requested family rejects the start. Without a published type configuration, the published family configuration can be used alone only when its family-only-start flag permits it (enabled by default). Reject a start with neither usable configuration or an invalid effective workflow. Each organization has at most one set per family, without applicability modes or type inclusion/exclusion lists.

## Combining configurations

When a type configuration uses a family configuration, the type can adapt its sections using override modes. Consider a family inspection section with two checks and a type that needs an additional check:

| Choice | How to think about it |
| :--- | :--- |
| Omit the type section | Inherit the family section unchanged. |
| `REPLACE` | Use the type section instead; an empty replacement removes the matching family section. |
| `MERGE` | Add type rules and completely replace matching family rules. |

Effective sections and their rules are sorted by their respective `sortOrder` values; duplicate section orders or rule orders within a section make the workflow invalid, including when a single layer is used.

Rule keys must be unique within each section of a configuration layer and within each effective section. The same key may occur in different sections or in matching family and type sections.

These are illustrative choices, not recommendations for a particular device. See the [workflow model](../design/workflow-model.md#workflow-configuration) for resolution details; configuration choices remain subject to its safeguards.

Existing jobs retain their consistently pinned effective snapshots and source versions. A later family publication affects subsequent jobs whose type configuration uses that family, not existing jobs.

## Versions and conceptual relationships

A configuration set can target a device type or family in an organization. Its versions capture changes over time; a published version is immutable, so later changes create a new version. A new type configuration defaults to using its family. Publication is manual and organization-scoped; a staged approval process is an optional future feature. Preview uses the latest draft in each set, or its published version if no draft exists. Optional library copying remains open for review.

The following diagram illustrates the concepts, not a prescribed database schema or implementation:

```mermaid
graph LR
    Target[Device type or family] --> Set[Organization configuration set]
    Set --> Versions[Configuration versions]
    Versions --> Sections[Sections and rules]
    Versions --> Settings[Configuration-wide settings]
    Versions --> Resolution[Resolution for a job]
    Resolution --> Effective[Effective configuration]
```
