ALTER TABLE configuration_set ALTER COLUMN device_type_id DROP NOT NULL;
ALTER TABLE configuration_set ADD COLUMN device_family_id bigint;
ALTER TABLE configuration_set ADD COLUMN applicability_mode varchar(255)
    CHECK (applicability_mode IN ('ALL_EXCEPT', 'ONLY_INCLUDED'));
ALTER TABLE configuration_set ADD CONSTRAINT ck_config_set_target
    CHECK ((device_type_id IS NOT NULL) <> (device_family_id IS NOT NULL));
ALTER TABLE configuration_set ADD CONSTRAINT fk_config_set_device_family
    FOREIGN KEY (device_family_id) REFERENCES device_family(id);

CREATE UNIQUE INDEX uq_configuration_set_family_organization
    ON configuration_set (device_family_id, organization_id, scope_type)
    WHERE organization_id IS NOT NULL;
CREATE UNIQUE INDEX uq_configuration_set_family_global
    ON configuration_set (device_family_id, scope_type)
    WHERE organization_id IS NULL;

CREATE TABLE configuration_set_device_type (
    configuration_set_id bigint NOT NULL,
    device_type_id bigint NOT NULL,
    PRIMARY KEY (configuration_set_id, device_type_id),
    CONSTRAINT fk_config_set_device_type_set FOREIGN KEY (configuration_set_id)
        REFERENCES configuration_set(id),
    CONSTRAINT fk_config_set_device_type_type FOREIGN KEY (device_type_id)
        REFERENCES device_type(id)
);