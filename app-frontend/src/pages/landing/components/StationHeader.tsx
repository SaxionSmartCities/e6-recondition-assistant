import React from 'react';
import { Paper, Group, Stack, Avatar, Title, Text, Badge } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { RolePerspective } from '../../../models/landing';
import RolePerspectiveSelector from './RolePerspectiveSelector';
import type OidcUser from '../../../models/oidc-user';

export interface StationHeaderProps {
  user: OidcUser | null;
  currentPerspective: RolePerspective;
  onPerspectiveChange: (perspective: RolePerspective) => void;
  facilityName?: string;
  stationId?: string;
  availableRoles?: RolePerspective[];
}

export const StationHeader: React.FC<StationHeaderProps> = ({
  user,
  currentPerspective,
  onPerspectiveChange,
  facilityName,
  stationId = 'STATION-01',
  availableRoles,
}) => {
  const { t } = useTranslation();

  const displayName = user?.name || user?.email || 'Operator';
  const orgName = facilityName || user?.organization?.displayName || user?.organization?.name || 'Recondition Center Enschede';

  const userInitials = displayName
    .split(' ')
    .map((part) => part[0])
    .filter(Boolean)
    .slice(0, 2)
    .join('')
    .toUpperCase() || 'RA';

  // Determine allowed perspectives based on user roles if not explicitly supplied
  const effectiveAvailableRoles: RolePerspective[] = availableRoles || (() => {
    const roles: RolePerspective[] = [];
    if (!user || user.roles.length === 0) return ['OPERATOR', 'TECHNICIAN', 'SUPERVISOR'];
    if (user.hasRole('supervisor') || user.hasRole('administrator')) {
      return ['SUPERVISOR', 'TECHNICIAN', 'OPERATOR'];
    }
    if (user.hasRole('technician')) {
      roles.push('TECHNICIAN');
    }
    if (user.hasRole('operator')) {
      roles.push('OPERATOR');
    }
    return roles.length > 0 ? roles : ['OPERATOR'];
  })();

  const roleColorMap: Record<RolePerspective, string> = {
    OPERATOR: 'brand',
    TECHNICIAN: 'secondary',
    SUPERVISOR: 'danger',
  };

  return (
    <Paper
      withBorder
      p="md"
      radius="md"
      shadow="xs"
      className="bg-white/95 dark:bg-slate-900/90 backdrop-blur-sm border-slate-200 dark:border-slate-800"
    >
      <Group justify="space-between" align="center" wrap="wrap" gap="md">
        <Group gap="sm" align="center">
          <Avatar color="brand" radius="xl" size="lg" variant="light">
            {userInitials}
          </Avatar>
          <Stack gap={2}>
            <Group gap="xs" align="center">
              <Title order={3} className="text-slate-900 dark:text-white font-bold tracking-tight">
                {t('landing.stationHeader.greeting', { name: displayName })}
              </Title>
              <Badge
                color={roleColorMap[currentPerspective]}
                variant="filled"
                size="sm"
                radius="sm"
              >
                {t(`landing.roles.${currentPerspective.toLowerCase()}`, currentPerspective)}
              </Badge>
            </Group>
            <Group gap="xs" align="center">
              <Text size="xs" c="dimmed">
                <span className="font-semibold text-slate-700 dark:text-slate-300">
                  {t('landing.stationHeader.facility')}:
                </span>{' '}
                {orgName}
              </Text>
              <Text size="xs" c="dimmed">
                •
              </Text>
              <Text size="xs" c="dimmed">
                <span className="font-semibold text-slate-700 dark:text-slate-300">
                  {t('landing.stationHeader.station')}:
                </span>{' '}
                {stationId}
              </Text>
            </Group>
          </Stack>
        </Group>

        <Group gap="sm" align="center">
          <RolePerspectiveSelector
            value={currentPerspective}
            onChange={onPerspectiveChange}
            availableRoles={effectiveAvailableRoles}
          />
        </Group>
      </Group>
    </Paper>
  );
};

export default StationHeader;
