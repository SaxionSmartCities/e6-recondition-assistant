# Concrete Data Model for Device Configuration Persistence

## Overview

This model supports:

- one base configuration per device family
- organization-specific overrides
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
Immutable version record for a configuration set.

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

Version statuses can include:
- `DRAFT`
- `PENDING_APPROVAL`
- `APPROVED`
- `PUBLISHED`
- `RETIRED`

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

### `configuration_section_value`
Optional table for normalized section values.

Fields:
- `id`
- `configuration_section_id`
- `value_json`
- `value_text`
- `value_bool`
- `value_int`

Use this only for fields you need to query frequently.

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
Links media to configuration sections.

Fields:
- `id`
- `configuration_version_id`
- `section_key`
- `media_asset_id`
- `usage_role`

## Optional normalized workflow tables

If you want reporting and easier querying, you can also split out:

### `safety_gate`
Fields:
- `id`
- `configuration_version_id`
- `gate_key`
- `question_text`
- `risk_action`
- `sort_order`

### `inspection_point`
Fields:
- `id`
- `configuration_version_id`
- `point_key`
- `name`
- `photo_required`
- `sort_order`

### `approved_action`
Fields:
- `id`
- `configuration_version_id`
- `action_key`
- `name`
- `allowed_roles`
- `sort_order`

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
3. For each section:
   - if no override exists, keep base
   - if section is locked, keep base
   - if replace, use override
   - if merge, deep-merge
   - if append, concatenate and deduplicate
4. Validate the result.
5. Produce the effective configuration.
6. Cache the result if needed.
7. Store version identifiers and hash for traceability.

## Validation rules

Before publishing or using a configuration, validate that:

- all required sections exist
- safety gates are not weakened below policy
- classification rules are present
- media references are valid
- there are no duplicate stable keys
- override changes are within allowed scope

## Recommended constraints

- unique `(device_family_id, organization_id, scope_type)` for configuration sets
- unique `(configuration_set_id, version_number)` for versions
- foreign key integrity everywhere
- indexes on device family, organization, version status, and publication time

## Final recommendation

Use:

- **relational tables** for structure and governance
- **JSONB** for flexible content
- **object storage** for media
- **immutable versions** for every change
- **computed effective configurations** at runtime

This provides a safe, extensible, and auditable configuration system for multiple organizations.