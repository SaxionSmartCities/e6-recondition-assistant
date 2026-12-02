# Configuration Override Modes

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

The Reconditioning Assistant uses a **Layered Configuration Model** to balance global standardization with organization-specific localization. This document explains the different modes used to resolve the "effective" configuration from a **Base Configuration** and an **Organization Override**.

## Overview

A `ConfigurationSection` defines how its content (metadata and rules) should be resolved when an organization provides an override. The resolution engine uses the `OverrideModeType` to determine the logic.

| Mode | Target | Logic |
| :--- | :--- | :--- |
| `INHERIT` | All | Direct fallback to base configuration. |
| `REPLACE` | Section/Rules | Total overwrite of the section and its contents. |
| `MERGE` | Metadata (JSONB) | Deep-merge of object fields. |
| `APPEND` | Rule Lists | Concatenation and deduplication by stable key. |
| `LOCKED` | All | Prevents any overrides at the organization level. |

---

## 1. INHERIT Mode
`INHERIT` is the default behavior when no specific changes are required by an organization.
- **Logic**: The resolution engine ignores any local data for this section and uses the base configuration value exactly as defined.
- **Use Case**: Standard safety checks or administrative settings that should remain consistent across all organizations without global enforcement (locking).

## 2. REPLACE Mode
`REPLACE` is used for sections that must be completely customized for an organization.
- **Logic**: The base section and all its associated rules are entirely discarded. Only the organization-specific content is used in the effective configuration.
- **Use Case**: Localized "Welcome" screens, specific regional certifications, or workflows that differ fundamentally from the global standard.

## 3. MERGE Mode
`MERGE` is intended for **structured data**, specifically the `metadata` (JSONB) field in `Rule`.
- **Logic**: It performs a **deep-merge** of fields. If a key exists in both the base and the override, the **organization's value takes precedence**. Attributes present in the base but missing in the override are preserved.
- **Example**:
    - **Base**: `{"title": "Check Cable", "photo_required": false, "timeout": 30}`
    - **Override**: `{"photo_required": true}`
    - **Effective**: `{"title": "Check Cable", "photo_required": true, "timeout": 30}`
- **Usage**: Fine-tuning existing rules, such as changing a timeout value or making a photo mandatory for a specific organization without redefining the whole rule.

## 4. APPEND Mode
`APPEND` is designed for **collections or lists**, specifically managing the list of active rules within a `ConfigurationSection`.
- **Logic**: The engine **concatenates** the organization-specific rules to the base list. To avoid duplicates, it uses the stable `ruleKey` (defined in `Rule`) for **deduplication**.
- **Deduplication Detail**: If an item with the same `ruleKey` exists in both layers, the organization's version (e.g., its `sortOrder` or specific link properties) updates or replaces the base version's position/link within the list.
- **Example**:
    - **Base Rules**: `[RuleA, RuleB]`
    - **Organization Rules**: `[RuleC]`
    - **Effective**: `[RuleA, RuleB, RuleC]`
- **Usage**: Adding organization-specific inspection steps while keeping all global safety standards.

## 5. LOCKED Mode
`LOCKED` is a governance mechanism enforced by global administrators.
- **Logic**: Any attempt by an organization to provide an override for this section is **ignored** during resolution. The base configuration is strictly enforced.
- **Use Case**: Critical safety-critical rules, regulatory compliance checks, or legal disclaimers that must be identical across all deployments to ensure safety and mitigate liability.

---

## Implementation Notes

- **Source of Truth**: The `OverrideModeType` enum in the domain model.
- **Entity**: `ConfigurationSection` stores the `override_mode` for each logical part of a version.
- **Resolution**: Performed at runtime (or cached in `ConfigurationPayload`) to provide the operator with the correct workflow for their organization.
