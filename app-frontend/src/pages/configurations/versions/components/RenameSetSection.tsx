import { useState } from 'react';
import { Button, Group, TextInput } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationSetRead } from '@api/model';
import { useUnsavedChanges } from '../../hooks/useUnsavedChanges';

export interface RenameSetSectionProps {
  set: ConfigurationSetRead;
  renameConflict: boolean;
  onRename: (newName: string) => Promise<void>;
  onDirtyChange: (dirty: boolean) => void;
}

export function RenameSetSection({
  set: _set,
  renameConflict,
  onRename,
  onDirtyChange,
}: RenameSetSectionProps) {
  const { t } = useTranslation();
  const [name, setName] = useState('');
  const [saving, setSaving] = useState(false);
  useUnsavedChanges(!!name.trim());

  const handleNameChange = (val: string) => {
    setName(val);
    onDirtyChange(!!val.trim());
  };

  const handleRename = async () => {
    if (!name.trim()) return;
    setSaving(true);
    try {
      await onRename(name.trim());
      setName('');
      onDirtyChange(false);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Group align="end">
      <TextInput
        label={t('configuration.rename')}
        value={name}
        onChange={(e) => handleNameChange(e.currentTarget.value)}
      />
      <Button
        disabled={renameConflict || !name.trim()}
        loading={saving}
        onClick={() => void handleRename()}
      >
        {t('configuration.save')}
      </Button>
    </Group>
  );
}
