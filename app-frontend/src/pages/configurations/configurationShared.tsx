import { useCallback, useEffect } from 'react';
import { useBlocker } from 'react-router-dom';
import { Alert, Button } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import axios from 'axios';
import type { ConfigurationSetRead, RuleType } from '@api/model';
import { useAuth } from '../../context/useAuth';
import { usersService } from '../../services/users.service';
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

export function errorKey(
  error: unknown,
): 'validation' | 'denied' | 'missing' | 'conflict' | 'network' {
  if (axios.isAxiosError(error)) {
    switch (error.response?.status) {
      case 400:
        return 'validation';
      case 403:
        return 'denied';
      case 404:
        return 'missing';
      case 409:
        return 'conflict';
    }
  }
  return 'network';
}

export function Message({ error, retry }: { error: unknown; retry?: () => void }) {
  const { t } = useTranslation();
  if (!error) return null;
  return (
    <Alert color="red" role="alert">
      {t(`configuration.${errorKey(error)}`)}{' '}
      {retry && (
        <Button size="xs" onClick={retry}>
          {t('configuration.retry')}
        </Button>
      )}
    </Alert>
  );
}

export function useUnsavedChanges(dirty: boolean) {
  const { t } = useTranslation();
  useBlocker(useCallback(() => dirty && !window.confirm(t('configuration.discard')), [dirty, t]));
  useEffect(() => {
    const handler = (e: BeforeUnloadEvent) => {
      if (dirty) e.preventDefault();
    };
    window.addEventListener('beforeunload', handler);
    return () => window.removeEventListener('beforeunload', handler);
  }, [dirty]);
}

export function ruleTypeForPhase(phaseType: string | undefined): RuleType | undefined {
  switch (phaseType) {
    case 'SAFETY_CHECK':
      return 'SAFETY_GATE';
    case 'INSPECTION':
      return 'INSPECTION_POINT';
    case 'ACTION':
      return 'APPROVED_ACTION';
    default:
      return undefined;
  }
}
