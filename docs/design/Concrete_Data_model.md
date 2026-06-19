# Concrete Data Model for Device Configuration Persistence

## Overview

This model supports:

- one base configuration per device family
- organization-specific overrides
- **Shared rule repository** (rules are defined once and linked to versions)
- immutable versioning
- approval and publishing workflow
- runtime resolution of the effective configuration
- traceable media references

## Core tables

### `organization`
Stores the tenant or organization using the application.

Fields:
- `id`
- `name`
- `code`
- `status`
- `created_at`
- `updated_at`

### `device_family`
Represents a configurable device family.

Fields:
- `id`
- `family_code`
- `name`
- `description`
- `is_active`
- `created_at`
- `updated_at`

### `configuration_set`
Represents a logical configuration container.

Fields:
- `id`
- `device_family_id`
- `organization_id` nullable
- `name`
- `scope_type`
- `created_at`
- `updated_at`

Use:
- `organization_id = null` for the global base configuration
- a non-null `organization_id` for organization-specific overrides

### `configuration_version`
Immutable version record for a configuration set. In the Shared Rule Model, this acts as a "manifest" that links to 
specific rule definitions.

Fields:
- `id`
- `configuration_set_id`
- `version_number`
- `status`
- `effective_from`
- `effective_to`
- `created_by_user_id`
- `approved_by_user_id`
- `approved_at`
- `published_at`
- `change_summary`
- `created_at`
- `derived_from_version_id`

Version statuses can include:
- `DRAFT`
- `PENDING_APPROVAL`
- `APPROVED`
- `PUBLISHED`
- `RETIRED`

## Rule Repository (Shared Definitions)

To prevent data duplication and allow cross-family reuse, rule content is stored in definition tables.

### `rule_definition`
Stores the actual content of a business rule (safety gate, inspection point, or approved action).

Fields:
- `id`
- `rule_key` (stable identifier across versions)
- `rule_type` (Enum: `SAFETY_GATE`, `INSPECTION_POINT`, `APPROVED_ACTION`)
- `name` (Title/Question)
- `description` (Instructions/Details)
- `metadata` (JSONB for type-specific fields like `risk_action`, `photo_required`)
- `is_global` (if true, implicitly linked to all families)
- `organization_id` (nullable, links to a specific org if proprietary)
- `created_at`
- `updated_at`

### `rule_definition_media`
Join table for default media assets linked to rule definitions.
- `rule_definition_id`
- `media_asset_id`

## Rule-to-Family Assignments (Scoping)

Many-to-many relationships to define which non-global rules belong to which device families.

### `rule_device_family`
Links rules to device families.
- `rule_definition_id`
- `device_family_id`

## Rule Assignments (Join Tables)

These tables link specific versions to definitions, allowing for ordering and version-specific overrides of metadata.

### `config_version_rule`
Links a configuration version to its rules.

Fields:
- `configuration_version_id`
- `rule_definition_id`
- `sort_order`
- `is_local_override` (boolean)

### `configuration_payload`
Stores the actual content of the configuration version.

Fields:
- `configuration_version_id`
- `payload_json`
- `schema_version`
- `checksum`
- `created_at`

This is a strong place to use JSONB.

## Section-level override support

### `configuration_section`
Defines logical sections inside a configuration version.

Fields:
- `id`
- `configuration_version_id`
- `section_key`
- `section_type`
- `override_mode`
- `is_required`
- `sort_order`

Typical override modes:
- `INHERIT`
- `REPLACE`
- `MERGE`
- `APPEND`
- `LOCKED`


## Governance and audit tables

### `approval_rule`
Defines approval requirements for configuration changes.

Fields:
- `id`
- `organization_id`
- `scope_type`
- `min_approver_role`
- `requires_second_approval`
- `created_at`

### `configuration_change_log`
Immutable audit log.

Fields:
- `id`
- `configuration_version_id`
- `action_type`
- `changed_by_user_id`
- `changed_at`
- `details_json`

## Media storage tables

### `media_asset`
Stores references to files kept in object storage.

Fields:
- `id`
- `storage_uri`
- `media_type`
- `checksum`
- `caption`
- `created_at`

### `configuration_media_reference`
Links media to configuration sections. Supports rule-specific overrides within a version.

Fields:
- `id`
- `configuration_version_id`
- `section_key`
- `media_asset_id`
- `rule_definition_id` (nullable, specifies the rule being overridden)
- `usage_role`

## Optional normalized workflow tables

*Note: These tables are now effectively replaced by the Shared Rule Model (Definitions + Join Tables) described above. They are kept here for conceptual reference or if a specific implementation prefers direct linkages for certain non-shared elements.*

### `safety_gate` (Historical/Legacy)
Fields:
- `id`
- `configuration_version_id`
- `gate_key`
- `question_text`
- `risk_action`
- `sort_order`

### `inspection_point` (Historical/Legacy)
Fields:
- `id`
- `configuration_version_id`
- `point_key`
- `name`
- `photo_required`
- `sort_order`

### `approved_action` (Historical/Legacy)
Fields:
- `id`
- `configuration_version_id`
- `action_key`
- `name`
- `allowed_roles`
- `sort_order`

## Media Resolution Logic (Hybrid Approach)

To minimize maintenance while allowing flexibility, media is resolved as follows:

1. **Version Override**: Check `configuration_media_reference` for the current `configuration_version_id`, 
   `section_key`, and (if applicable) `rule_definition_id`.
2. **Rule Default**: If no override exists, check `rule_definition_media` for the `rule_definition_id`.
3. **Section Default**: If no rule-specific media exists, check `configuration_media_reference` for the 
   `configuration_version_id` and `section_key` where `rule_definition_id` is null.

## User and role tables

### `user`
Fields:
- `id`
- `organization_id`
- `username`
- `display_name`
- `status`

### `user_role`
Fields:
- `user_id`
- `role_name`

## Override resolution strategy

At runtime, resolve configuration in this order:

1. base configuration for the device family
2. organization override
3. optional site override if you later add it
4. computed effective configuration

### Shared Rule Resolution

When resolving rules (Safety Gates, Inspection Points, etc.):
- **Inherited Rules**: If an Org-specific version does not define its own list, it inherits all rule links from the Base version.
- **Overridden Rules**: If an Org-specific version defines rules with the same `gate_key` / `point_key` as the Base, the local definition (or the local link to a different definition) takes precedence.
- **Added Rules**: Orgs can link additional rules from the repository that are not present in the Base version.
- **Removed Rules**: Orgs can explicitly "hide" a base rule by marking a link as inactive (if status is added to join tables) or by omitting it from a `REPLACE` section.

### Section behavior

- `INHERIT`: use the base value
- `REPLACE`: use the override section entirely
- `MERGE`: deep-merge object fields
- `APPEND`: add list items and deduplicate by stable key
- `LOCKED`: do not allow override

### Recommended policy

For safety-critical sections:
- use `LOCKED` for rules that must not change
- use `REPLACE` only with approval
- use `MERGE` for non-critical descriptive content
- use `APPEND` for expandable lists where appropriate

## Resolution algorithm

1. Load the active base version.
2. Load the active organization override version, if present.
3. Fetch all rule links (Safety Gates, etc.) for both versions.
4. Resolve rules:
   - Start with Base rules.
   - Apply Org-specific rules based on keys (Update/Add/Remove).
5. For each configuration section:
   - if no override exists, keep base
   - if section is locked, keep base
   - if replace, use override
   - if merge, deep-merge
   - if append, concatenate and deduplicate
6. Validate the result.
7. Produce the effective configuration (payload).
8. Cache the result if needed.
9. Store version identifiers and hash for traceability.

## Validation rules

Before publishing or using a configuration, validate that:

- all required sections exist
- safety gates are not weakened below policy
- classification rules are present
- media references are valid
- there are no duplicate stable keys (`gate_key`, `point_key`, `action_key`)
- rule definitions exist in the repository for all links
- override changes are within allowed scope

## Recommended constraints

- unique `(device_family_id, organization_id, scope_type)` for configuration sets
- unique `(configuration_set_id, version_number)` for versions
- foreign key integrity everywhere
- indexes on device family, organization, version status, and publication time

## Final recommendation

Use:

- **Shared Rule Repository** for reusable safety, inspection and action content
- **Join Tables** to link versions to shared definitions with ordering
- **relational tables** for structure and governance
- **JSONB** for flexible content and caching effective state
- **object storage** for media
- **immutable versions** for every change
- **computed effective configurations** at runtime

This provides a safe, extensible, and auditable configuration system for multiple organizations.