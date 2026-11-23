-- Existing users without an organization and duplicate managed IDs must be resolved before upgrade.
ALTER TABLE app_user ALTER COLUMN organization_id SET NOT NULL;
ALTER TABLE organization ADD CONSTRAINT unique_organization_managed_id UNIQUE (managed_id);