import React from 'react';
import { SegmentedControl, Group, Text, Badge } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { RolePerspective } from '../../../models/landing';

export interface RolePerspectiveSelectorProps {
  value: RolePerspective;
  onChange: (value: RolePerspective) => void;
  availableRoles?: RolePerspective[];
  disabled?: boolean;
}

export const RolePerspectiveSelector: React.FC<RolePerspectiveSelectorProps> = ({
  value,
  onChange,
  availableRoles = ['OPERATOR', 'TECHNICIAN', 'SUPERVISOR'],
  disabled = false,
}) => {
  const { t } = useTranslation();

  const data = availableRoles.map((role) => ({
    value: role,
    label: (
      <Group gap="xs" justify="center" wrap="nowrap" py={2}>
        <Text size="sm" fw={500}>
          {t(`landing.roles.${role.toLowerCase()}`, role)}
        </Text>
      </Group>
    ),
  }));

  if (availableRoles.length <= 1) {
    return (
      <Badge size="lg" variant="light" color="brand">
        {t(`landing.roles.${value.toLowerCase()}`, value)}
      </Badge>
    );
  }

  return (
    <Group gap="xs" align="center">
      <Text size="xs" c="dimmed" fw={600} tt="uppercase">
        {t('landing.stationHeader.perspective', 'Perspective')}:
      </Text>
      <SegmentedControl
        value={value}
        onChange={(val) => onChange(val as RolePerspective)}
        data={data}
        size="sm"
        radius="md"
        color="brand"
        disabled={disabled}
        aria-label={t('landing.stationHeader.perspective', 'Perspective')}
      />
    </Group>
  );
};

export default RolePerspectiveSelector;
