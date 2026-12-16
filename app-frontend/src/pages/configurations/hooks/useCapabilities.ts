import { useCallback } from 'react';
import type { ConfigurationSetRead } from '@api/model';
import { useAuth } from '../../../context/useAuth';
import { usersService } from '../../../services/users.service';
import { useRequest } from './useRequest';

export function useCapabilities() {
  const { user } = useAuth();
  const load = useCallback(() => usersService.whoAmI(), []);
  const identity = useRequest(
    load,
    !!user?.hasRole('supervisor') && !user.hasRole('administrator'),
  );
  const admin = !!user?.hasRole('administrator');
  const organizationId =
    identity.data?.status === 'ACTIVE' ? identity.data.organization?.id : undefined;
  const supervisor = !!user?.hasRole('supervisor') && organizationId != null;
  return {
    admin,
    organizationId,
    identity,
    canWriteSet: (set?: ConfigurationSetRead) =>
      !!set &&
      set.scopeType !== 'SITE' &&
      (admin ||
        (supervisor && set.scopeType === 'ORGANIZATION' && set.organizationId === organizationId)),
    canWriteRule: (owner?: number | null) =>
      admin || (supervisor && owner != null && owner === organizationId),
  };
}
