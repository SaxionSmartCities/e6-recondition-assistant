-- NULL preserves the unknown policy of existing configurations.
ALTER TABLE configuration_version ADD COLUMN intake_photo_required boolean;
ALTER TABLE configuration_version ADD COLUMN final_photo_required boolean;