# Configuration Override Modes

> **Status: Needs review.** The target behavior is defined by the [workflow model](workflow-model.md#workflow-configuration) and [functional requirements §17.4](../requirements/Functional_Requirements.md#174-layered-configuration--inheritance). The current implementation has not yet been aligned.

Override modes apply only when an organization type configuration uses its family configuration. Global configurations are examples, not automatic bases. A type may instead work alone; a family configuration may also be used alone when permitted.

When both layers are used, sections are matched by `sectionKey`. A family section omitted from the type configuration is inherited unchanged.

## MERGE

`MERGE` requires a matching family section. Family rules are retained unless a type rule has the same `ruleKey`, in which case the type rule replaces the family rule completely. Unmatched type rules are added; rule fields are not deep-merged.

For section settings, a specified type value overrides the family value and an omitted value inherits it. Explicit clearing is not supported. Section `sortOrder` follows the same rule.

## REPLACE

`REPLACE` uses the type section and its rules instead of the matching family section. A replacement with no rules removes the matching family section entirely, including its settings and scoring behavior. A type section using `REPLACE` may also provide a section without a matching family section.

## Ordering and validation

Within each section of a configuration layer, `ruleKey` values must be unique; duplicate keys make the configuration invalid. The same key may occur in different sections or in matching family and type sections. Effective sections must also have unique rule keys.

Effective sections are sorted by section `sortOrder`, and rules within each effective section by rule `sortOrder`. Duplicate section orders in the effective workflow or duplicate rule orders within an effective section make the workflow invalid, whether one or both layers are used.

`INHERIT`, `APPEND` and `LOCKED` are not part of the target model. Existing code and data structures may still reflect the previous modes and must be updated when implementing this design.
