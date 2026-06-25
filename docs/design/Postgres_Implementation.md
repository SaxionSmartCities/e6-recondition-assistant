# PostgreSQL Implementation for Device Configuration

This document provides a complete PostgreSQL implementation based on the device configuration model. It includes the SQL schema (DDL), constraints, indexes, and two detailed examples using the Vacuum Cleaner configuration family.

## 1. PostgreSQL Schema (DDL)

The schema uses `bigint` for all primary and foreign keys. It employs `jsonb` for flexible data storage and implements all recommended constraints and indexes for referential integrity and performance.

```sql
-- ---
-- 1. Core Tables
-- ---

CREATE TABLE organization (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    code text UNIQUE NOT NULL,
    status text NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

CREATE TABLE device_family (
    id bigint PRIMARY KEY, -- UNU-key
    display_name varchar(64) NOT NULL,
    explanation varchar(256) NOT NULL,
    weee_6 varchar(64) NOT NULL,
    weee_10 varchar(64) NOT NULL,
    standard boolean NOT NULL,
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

-- "user" is a reserved keyword in PostgreSQL; using quotes or app_user
CREATE TABLE "user" (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id bigint REFERENCES organization(id),
    username text UNIQUE NOT NULL,
    display_name text,
    status text NOT NULL CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE TABLE user_role (
    user_id bigint REFERENCES "user"(id) ON DELETE CASCADE,
    role_name text NOT NULL,
    PRIMARY KEY (user_id, role_name)
);

-- ---
-- 2. Configuration Governance
-- ---

CREATE TABLE configuration_set (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    device_family_id bigint REFERENCES device_family(id) NOT NULL,
    organization_id bigint REFERENCES organization(id), -- NULL for global base configuration
    name text NOT NULL,
    scope_type text NOT NULL, -- e.g. 'GLOBAL', 'ORGANIZATION', 'SITE'
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now(),
    UNIQUE (device_family_id, organization_id, scope_type)
);

CREATE TABLE configuration_version (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_set_id bigint REFERENCES configuration_set(id) NOT NULL,
    version_number integer NOT NULL,
    status text NOT NULL CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PUBLISHED', 'RETIRED')),
    effective_from timestamptz,
    effective_to timestamptz,
    created_by_user_id bigint REFERENCES "user"(id),
    approved_by_user_id bigint REFERENCES "user"(id),
    approved_at timestamptz,
    published_at timestamptz,
    change_summary text,
    created_at timestamptz DEFAULT now(),
    UNIQUE (configuration_set_id, version_number)
);

CREATE TABLE configuration_payload (
    configuration_version_id bigint PRIMARY KEY REFERENCES configuration_version(id) ON DELETE CASCADE,
    payload_json jsonb NOT NULL,
    schema_version text NOT NULL,
    checksum text,
    created_at timestamptz DEFAULT now()
);

-- ---
-- 3. Section-Level Override and Components
-- ---

CREATE TABLE configuration_section (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_version_id bigint REFERENCES configuration_version(id) NOT NULL,
    section_key text NOT NULL,
    section_type text NOT NULL,
    override_mode text NOT NULL CHECK (override_mode IN ('INHERIT', 'REPLACE', 'MERGE', 'APPEND', 'LOCKED')),
    is_required boolean DEFAULT true,
    sort_order integer DEFAULT 0
);

-- ---
-- 4. Governance and Audit
-- ---

CREATE TABLE approval_rule (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id bigint REFERENCES organization(id),
    scope_type text NOT NULL,
    min_approver_role text NOT NULL,
    requires_second_approval boolean DEFAULT false,
    created_at timestamptz DEFAULT now()
);

CREATE TABLE configuration_change_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_version_id bigint REFERENCES configuration_version(id) NOT NULL,
    action_type text NOT NULL,
    changed_by_user_id bigint REFERENCES "user"(id),
    changed_at timestamptz DEFAULT now(),
    details_json jsonb
);

-- ---
-- 5. Media Assets
-- ---

CREATE TABLE media_asset (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    storage_uri text NOT NULL,
    media_type text NOT NULL,
    checksum text,
    caption text,
    created_at timestamptz DEFAULT now()
);

CREATE TABLE configuration_media_reference (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_version_id bigint REFERENCES configuration_version(id) NOT NULL,
    section_key text NOT NULL,
    media_asset_id bigint REFERENCES media_asset(id) NOT NULL,
    usage_role text NOT NULL
);

-- ---
-- 6. Shared Rule Repository (Definitions)
-- ---

CREATE TABLE rule_definition (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rule_key text NOT NULL,
    rule_type text NOT NULL CHECK (rule_type IN ('SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION')),
    name text NOT NULL,
    description text,
    metadata jsonb,
    is_global boolean DEFAULT false,
    organization_id bigint REFERENCES organization(id),
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

-- ---
-- 7. Rule-to-Family Scoping
-- ---

CREATE TABLE rule_device_family (
    rule_definition_id bigint REFERENCES rule_definition(id) ON DELETE CASCADE,
    device_family_id bigint REFERENCES device_family(id) ON DELETE CASCADE,
    PRIMARY KEY (rule_definition_id, device_family_id)
);

-- ---
-- 8. Config Version Assignments (Join Tables)
-- ---

CREATE TABLE config_version_rule (
    configuration_version_id bigint REFERENCES configuration_version(id) ON DELETE CASCADE,
    rule_definition_id bigint REFERENCES rule_definition(id) ON DELETE CASCADE,
    sort_order integer DEFAULT 0,
    is_local_override boolean DEFAULT false,
    PRIMARY KEY (configuration_version_id, rule_definition_id)
);

-- ---
-- 9. Performance Indexes
-- ---

CREATE INDEX idx_config_set_lookup ON configuration_set (device_family_id, organization_id);
CREATE INDEX idx_config_version_status ON configuration_version (status, published_at);
CREATE INDEX idx_config_section_version ON configuration_section (configuration_version_id);
CREATE INDEX idx_cv_rule ON config_version_rule (configuration_version_id);
```

## 2. Example Data (DML)

### Example 1: Global Base Configuration (Vacuum Cleaners)
This example populates the global baseline configuration for the Vacuum Cleaner device family.

```sql
-- 1. Setup Organization and User
INSERT INTO organization (name, code, status) 
VALUES ('Global Administration', 'GLOBAL_ADMIN', 'ACTIVE');

INSERT INTO "user" (organization_id, username, display_name, status)
VALUES (1, 'admin_user', 'System Administrator', 'ACTIVE');

-- 2. Define Device Family
INSERT INTO device_family (id, display_name, explanation, weee_6, weee_10, standard)
VALUES (1, 'Vacuum Cleaners', 'Consumer-grade canister, upright, and stick vacuums.', '4.1', '5.2', true);

-- 3. Create Global Configuration Set
INSERT INTO configuration_set (device_family_id, organization_id, name, scope_type)
VALUES (1, NULL, 'Vacuum Cleaner Global Baseline', 'GLOBAL');

-- 4. Create Version 1 (Published)
INSERT INTO configuration_version (configuration_set_id, version_number, status, created_by_user_id, published_at, change_summary)
VALUES (1, 1, 'PUBLISHED', 1, now(), 'Initial release of Vacuum Cleaner baseline.');

-- 5. Store Payload (JSONB)
INSERT INTO configuration_payload (configuration_version_id, payload_json, schema_version)
VALUES (1, '{
  "metadata": {
    "family_id": "1",
    "included_variants": ["Bagged", "Bagless", "Corded Stick", "Cordless Stick (removable battery)"],
    "excluded_variants": ["Robot", "Central", "Industrial"]
  },
  "risk_profile": {
    "risk_level": "Medium",
    "hazards": ["Mains voltage exposure", "Fast-moving parts (motor/brush roll)"]
  },
  "classification_rules": [
    {"code": "A", "label": "Reconditioned - Fully Functional"},
    {"code": "B", "label": "Reconditioned - Cosmetic Wear"},
    {"code": "C", "label": "Limited Functionality"},
    {"code": "REJECT", "label": "Safety or functional failure"}
  ]
}', '1.0.0');

-- 6. Define Normalized Sections
INSERT INTO configuration_section (configuration_version_id, section_key, section_type, override_mode, sort_order)
VALUES 
(1, 'safety_gates', 'WORKFLOW', 'LOCKED', 10),
(1, 'inspection_points', 'WORKFLOW', 'MERGE', 20),
(1, 'approved_actions', 'WORKFLOW', 'APPEND', 30);

-- 7. Populate Shared Rule Repository (Definitions)
INSERT INTO rule_definition (rule_key, rule_type, name, description, metadata, is_global)
VALUES 
('power_cable', 'SAFETY_GATE', 'Is the power cable, plug, or battery connector damaged?', NULL, '{"risk_action": "LOCK_JOB"}', true),
('burnt_smell', 'SAFETY_GATE', 'Are there signs of burning, melting, or strong burnt smell?', NULL, '{"risk_action": "LOCK_JOB"}', true),
('leaking_battery', 'SAFETY_GATE', 'Is the battery swollen, leaking, or cracked?', NULL, '{"risk_action": "LOCK_JOB"}', true),
('liquid_inside', 'SAFETY_GATE', 'Is liquid visible inside the dust compartment or motor area?', NULL, '{"risk_action": "LOCK_JOB"}', true),
('housing', 'INSPECTION_POINT', 'Housing (Cracks/Seams)', 'Instructions for housing inspection', '{"photo_required": true}', true),
('wheels', 'INSPECTION_POINT', 'Wheels (Rotation)', 'Instructions for wheels inspection', '{"photo_required": true}', true),
('buttons', 'INSPECTION_POINT', 'Buttons / Switch', 'Instructions for buttons inspection', '{"photo_required": true}', true),
('hose', 'INSPECTION_POINT', 'Hose / Nozzle (Tears/Blockages)', 'Instructions for hose inspection', '{"photo_required": true}', true),
('clean_container', 'APPROVED_ACTION', 'Clean dust container', 'Details on cleaning', NULL, true),
('clear_blockage', 'APPROVED_ACTION', 'Clear hose and nozzle blockages', 'Details on clearing blockages', NULL, true),
('replace_filter', 'APPROVED_ACTION', 'Replace filter (pre-approved type only)', 'Details on filter replacement', NULL, true),
('clean_brush', 'APPROVED_ACTION', 'Remove wrapped debris from brush roll (manual)', 'Details on brush cleaning', NULL, true);

-- 8. Assign Rules to Device Family (Scoping)
INSERT INTO rule_device_family (rule_definition_id, device_family_id)
SELECT id, 1 FROM rule_definition;

-- 9. Link Rules to Version 1 (Join Tables)
INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
SELECT 1, id, row_number() OVER () * 10 FROM rule_definition;
```

### Example 2: Organization-Specific Override (Eco-Repair Shop)
This example demonstrates how an organization can override the base configuration to add specific requirements (e.g., an extra inspection point and restricting an action).

```sql
-- 1. Setup Organization and User
INSERT INTO organization (name, code, status) 
VALUES ('Eco-Repair Shop', 'ECO_REPAIR_01', 'ACTIVE');

INSERT INTO "user" (organization_id, username, display_name, status)
VALUES (2, 'eco_manager', 'Eco Shop Manager', 'ACTIVE');

-- 2. Create Organization-Specific Configuration Set
INSERT INTO configuration_set (device_family_id, organization_id, name, scope_type)
VALUES (1, 2, 'Eco-Repair Shop Vacuum Override', 'ORGANIZATION');

-- 3. Create Override Version
INSERT INTO configuration_version (configuration_set_id, version_number, status, created_by_user_id, published_at, change_summary)
VALUES (2, 1, 'PUBLISHED', 2, now(), 'Organization override: Added Serial Number check and restricted filter replacement.');

-- 4. Define Sections for Override
-- Note: 'safety_gates' is LOCKED in the base, so we don't override it here.
INSERT INTO configuration_section (configuration_version_id, section_key, section_type, override_mode, sort_order)
VALUES 
(2, 'inspection_points', 'WORKFLOW', 'APPEND', 20), -- Append new points to the base list
(2, 'approved_actions', 'WORKFLOW', 'REPLACE', 30); -- Replace the actions list entirely for this org

-- 5. Add Extra Rule (Definition and Join)
-- First create a new definition (could be proprietary to this org)
INSERT INTO rule_definition (rule_key, rule_type, name, description, metadata, is_global, organization_id)
VALUES ('serial_number', 'INSPECTION_POINT', 'Validate and Photo Serial Number Tag', NULL, '{"photo_required": true}', false, 2);

-- Link it to the device family
INSERT INTO rule_device_family (rule_definition_id, device_family_id)
VALUES (lastval(), 1);

-- Join it to the version
INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
VALUES (2, lastval(), 100);

-- 6. Redefine Rules (REPLACE mode)
-- Here we link to existing global definitions
INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
SELECT 2, id, 10 FROM rule_definition WHERE rule_key = 'clean_container';

INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
SELECT 2, id, 20 FROM rule_definition WHERE rule_key = 'clear_blockage';

INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
SELECT 2, id, 30 FROM rule_definition WHERE rule_key = 'replace_filter';

INSERT INTO config_version_rule (configuration_version_id, rule_definition_id, sort_order)
SELECT 2, id, 40 FROM rule_definition WHERE rule_key = 'clean_brush';
```

## 3. Override Resolution logic

When the application requests a configuration for **Organization 2 (Eco-Repair Shop)** on **Device Family 1 (Vacuum Cleaners)**:

1.  **Identify Active Versions:**
    *   Base: `configuration_version.id = 1` (Global).
    *   Override: `configuration_version.id = 2` (Organization).
2.  **Process Sections:**
    *   **Safety Gates:** The base section is marked `LOCKED`. The organization version cannot override it. The final config uses the base rule links for safety gates from version 1.
    *   **Inspection Points:** The organization override uses `APPEND`. The final config combines the base rule links for inspection points with the new "Serial Number" rule link defined specifically for version 2.
    *   **Approved Actions:** The organization override uses `REPLACE`. The base rule links for actions are ignored, and the rule links from version 2 are used.
3.  **Result:** The application generates an **Effective Configuration** by querying the join tables for both active versions and applying the merging logic based on `override_mode`. The final runtime JSON object contains the resolved rule content from the definition table.
