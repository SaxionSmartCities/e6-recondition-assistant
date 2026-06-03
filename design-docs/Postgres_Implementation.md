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
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    family_code text UNIQUE NOT NULL,
    name text NOT NULL,
    description text,
    is_active boolean DEFAULT true,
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

CREATE TABLE configuration_section_value (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_section_id bigint REFERENCES configuration_section(id) ON DELETE CASCADE,
    value_json jsonb,
    value_text text,
    value_bool boolean,
    value_int integer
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

CREATE TABLE safety_gate_definition (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gate_key text NOT NULL,
    question_text text NOT NULL,
    risk_action text NOT NULL,
    description text,
    is_global boolean DEFAULT false,
    organization_id bigint REFERENCES organization(id),
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

CREATE TABLE inspection_point_definition (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    point_key text NOT NULL,
    name text NOT NULL,
    instructions text,
    photo_required boolean DEFAULT false,
    is_global boolean DEFAULT false,
    organization_id bigint REFERENCES organization(id),
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

CREATE TABLE approved_action_definition (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    action_key text NOT NULL,
    name text NOT NULL,
    description text,
    is_global boolean DEFAULT false,
    organization_id bigint REFERENCES organization(id),
    created_at timestamptz DEFAULT now(),
    updated_at timestamptz DEFAULT now()
);

-- ---
-- 7. Rule-to-Family Scoping
-- ---

CREATE TABLE safety_gate_device_family (
    safety_gate_definition_id bigint REFERENCES safety_gate_definition(id) ON DELETE CASCADE,
    device_family_id bigint REFERENCES device_family(id) ON DELETE CASCADE,
    PRIMARY KEY (safety_gate_definition_id, device_family_id)
);

CREATE TABLE inspection_point_device_family (
    inspection_point_definition_id bigint REFERENCES inspection_point_definition(id) ON DELETE CASCADE,
    device_family_id bigint REFERENCES device_family(id) ON DELETE CASCADE,
    PRIMARY KEY (inspection_point_definition_id, device_family_id)
);

CREATE TABLE approved_action_device_family (
    approved_action_definition_id bigint REFERENCES approved_action_definition(id) ON DELETE CASCADE,
    device_family_id bigint REFERENCES device_family(id) ON DELETE CASCADE,
    PRIMARY KEY (approved_action_definition_id, device_family_id)
);

-- ---
-- 8. Config Version Assignments (Join Tables)
-- ---

CREATE TABLE config_version_safety_gate (
    configuration_version_id bigint REFERENCES configuration_version(id) ON DELETE CASCADE,
    safety_gate_definition_id bigint REFERENCES safety_gate_definition(id) ON DELETE CASCADE,
    sort_order integer DEFAULT 0,
    is_local_override boolean DEFAULT false,
    override_context jsonb,
    PRIMARY KEY (configuration_version_id, safety_gate_definition_id)
);

CREATE TABLE config_version_inspection_point (
    configuration_version_id bigint REFERENCES configuration_version(id) ON DELETE CASCADE,
    inspection_point_definition_id bigint REFERENCES inspection_point_definition(id) ON DELETE CASCADE,
    sort_order integer DEFAULT 0,
    is_local_override boolean DEFAULT false,
    PRIMARY KEY (configuration_version_id, inspection_point_definition_id)
);

CREATE TABLE config_version_approved_action (
    configuration_version_id bigint REFERENCES configuration_version(id) ON DELETE CASCADE,
    approved_action_definition_id bigint REFERENCES approved_action_definition(id) ON DELETE CASCADE,
    sort_order integer DEFAULT 0,
    allowed_roles text, -- Roles can be context-specific
    PRIMARY KEY (configuration_version_id, approved_action_definition_id)
);

-- ---
-- 9. Performance Indexes
-- ---

CREATE INDEX idx_config_set_lookup ON configuration_set (device_family_id, organization_id);
CREATE INDEX idx_config_version_status ON configuration_version (status, published_at);
CREATE INDEX idx_config_section_version ON configuration_section (configuration_version_id);
CREATE INDEX idx_cv_safety_gate ON config_version_safety_gate (configuration_version_id);
CREATE INDEX idx_cv_inspection_point ON config_version_inspection_point (configuration_version_id);
CREATE INDEX idx_cv_approved_action ON config_version_approved_action (configuration_version_id);
CREATE INDEX ix_configuration_section_value_json_gin
    ON configuration_section_value
    USING gin (value_json);```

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
INSERT INTO device_family (family_code, name, description)
VALUES ('VAC-HH-01', 'Vacuum Cleaners', 'Consumer-grade canister, upright, and stick vacuums.');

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
    "family_id": "VAC-HH-01",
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
INSERT INTO safety_gate_definition (gate_key, question_text, risk_action, is_global)
VALUES 
('power_cable', 'Is the power cable, plug, or battery connector damaged?', 'LOCK_JOB', true),
('burnt_smell', 'Are there signs of burning, melting, or strong burnt smell?', 'LOCK_JOB', true),
('leaking_battery', 'Is the battery swollen, leaking, or cracked?', 'LOCK_JOB', true),
('liquid_inside', 'Is liquid visible inside the dust compartment or motor area?', 'LOCK_JOB', true);

INSERT INTO inspection_point_definition (point_key, name, photo_required, is_global)
VALUES 
('housing', 'Housing (Cracks/Seams)', true, true),
('wheels', 'Wheels (Rotation)', true, true),
('buttons', 'Buttons / Switch', true, true),
('hose', 'Hose / Nozzle (Tears/Blockages)', true, true);

INSERT INTO approved_action_definition (action_key, name, is_global)
VALUES 
('clean_container', 'Clean dust container', true),
('clear_blockage', 'Clear hose and nozzle blockages', true),
('replace_filter', 'Replace filter (pre-approved type only)', true),
('clean_brush', 'Remove wrapped debris from brush roll (manual)', true);

-- 8. Assign Rules to Device Family (Scoping)
INSERT INTO safety_gate_device_family (safety_gate_definition_id, device_family_id)
SELECT id, 1 FROM safety_gate_definition;

INSERT INTO inspection_point_device_family (inspection_point_definition_id, device_family_id)
SELECT id, 1 FROM inspection_point_definition;

INSERT INTO approved_action_device_family (approved_action_definition_id, device_family_id)
SELECT id, 1 FROM approved_action_definition;

-- 9. Link Rules to Version 1 (Join Tables)
INSERT INTO config_version_safety_gate (configuration_version_id, safety_gate_definition_id, sort_order)
SELECT 1, id, row_number() OVER () * 10 FROM safety_gate_definition;

INSERT INTO config_version_inspection_point (configuration_version_id, inspection_point_definition_id, sort_order)
SELECT 1, id, row_number() OVER () * 10 FROM inspection_point_definition;

INSERT INTO config_version_approved_action (configuration_version_id, approved_action_definition_id, sort_order, allowed_roles)
SELECT 1, id, row_number() OVER () * 10, 'OPERATOR' FROM approved_action_definition;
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

-- 5. Add Extra Inspection Point (Definition and Join)
-- First create a new definition (could be proprietary to this org)
INSERT INTO inspection_point_definition (point_key, name, photo_required, is_global, organization_id)
VALUES ('serial_number', 'Validate and Photo Serial Number Tag', true, false, 2);

-- Link it to the device family
INSERT INTO inspection_point_device_family (inspection_point_definition_id, device_family_id)
VALUES (lastval(), 1);

-- Join it to the version
INSERT INTO config_version_inspection_point (configuration_version_id, inspection_point_definition_id, sort_order)
VALUES (2, lastval(), 100);

-- 6. Redefine Approved Actions (REPLACE mode)
-- Here we link to existing global definitions but override the 'allowed_roles' for 'replace_filter'
INSERT INTO config_version_approved_action (configuration_version_id, approved_action_definition_id, sort_order, allowed_roles)
SELECT 2, id, 10, 'OPERATOR' FROM approved_action_definition WHERE action_key = 'clean_container';

INSERT INTO config_version_approved_action (configuration_version_id, approved_action_definition_id, sort_order, allowed_roles)
SELECT 2, id, 20, 'OPERATOR' FROM approved_action_definition WHERE action_key = 'clear_blockage';

INSERT INTO config_version_approved_action (configuration_version_id, approved_action_definition_id, sort_order, allowed_roles)
SELECT 2, id, 30, 'TECHNICIAN' FROM approved_action_definition WHERE action_key = 'replace_filter';

INSERT INTO config_version_approved_action (configuration_version_id, approved_action_definition_id, sort_order, allowed_roles)
SELECT 2, id, 40, 'OPERATOR' FROM approved_action_definition WHERE action_key = 'clean_brush';
```

## 3. Override Resolution logic

When the application requests a configuration for **Organization 2 (Eco-Repair Shop)** on **Device Family 1 (Vacuum Cleaners)**:

1.  **Identify Active Versions:**
    *   Base: `configuration_version.id = 1` (Global).
    *   Override: `configuration_version.id = 2` (Organization).
2.  **Process Sections:**
    *   **Safety Gates:** The base section is marked `LOCKED`. The organization version cannot override it. The final config uses the 4 gate links from version 1, resolving them to their shared definitions.
    *   **Inspection Points:** The organization override uses `APPEND`. The final config combines the 4 base point links (Housing, Wheels, etc.) with the new "Serial Number" point link defined specifically for version 2.
    *   **Approved Actions:** The organization override uses `REPLACE`. The base action links are ignored, and the 4 action links from version 2 are used (linking back to the same shared definitions as base, but with modified `allowed_roles`).
3.  **Result:** The application generates an **Effective Configuration** by querying the join tables for both active versions and applying the merging logic based on `override_mode`. The final runtime JSON object contains the resolved rule content from the definition tables.
