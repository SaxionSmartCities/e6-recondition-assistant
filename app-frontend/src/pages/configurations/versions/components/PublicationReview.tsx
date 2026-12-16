import { useState } from 'react';
import { Alert, Button, Checkbox, Stack, Text, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import axios from 'axios';
import type {
  PublicationImpactReport,
  PublicationConflict,
  PublicationAssignment,
} from '@api/model';
import { publicationImpact, publishVersion } from '../../../../services/configurations.service';
import { Message } from '../../utils/errorHandling';

export function PublicationReview({
  setId,
  versionId,
  onPublished,
}: {
  setId: number;
  versionId: number;
  onPublished: () => void;
}) {
  const { t } = useTranslation();
  const [report, setReport] = useState<PublicationImpactReport>();
  const [error, setError] = useState<unknown>();
  const [notice, setNotice] = useState<'' | 'stale' | 'ambiguous' | 'confirmationRequired'>('');
  const [conflicts, setConflicts] = useState<PublicationConflict[]>([]);
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const hasGaps = !!report && report.newlyUnavailable.length > 0;
  async function review(stale = false) {
    setBusy(true);
    setReport(undefined);
    setConfirmed(false);
    setError(undefined);
    setConflicts([]);
    setNotice(stale ? 'stale' : '');
    try {
      setReport(await publicationImpact(versionId));
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }
  async function publish() {
    if (!report || report.conflicts.length || conflicts.length || (hasGaps && !confirmed)) return;
    setBusy(true);
    setError(undefined);
    setNotice('');
    try {
      await publishVersion(setId, versionId, {
        candidateRevision: report.candidateRevision,
        fingerprint: report.fingerprint,
        confirmGaps: confirmed,
      });
      setReport(undefined);
      onPublished();
    } catch (e) {
      const body =
        axios.isAxiosError(e) && e.response?.status === 409 ? e.response.data : undefined;
      if (body?.code === 'STALE_REPORT') {
        await review(true);
        return;
      }
      if (body?.code === 'AMBIGUOUS_ASSIGNMENTS') {
        setConflicts(body.conflicts ?? []);
        setNotice('ambiguous');
        setReport(undefined);
      } else if (body?.code === 'GAP_CONFIRMATION_REQUIRED') {
        setConfirmed(false);
        setNotice('confirmationRequired');
      } else setError(e);
    } finally {
      setBusy(false);
    }
  }
  const assignment = (value: PublicationAssignment) =>
    value.conflictingSetIds.length
      ? t('publication.sets', { ids: value.conflictingSetIds.join(', ') })
      : value.setId == null
        ? t('publication.none')
        : t('publication.assignment', { set: value.setId, version: value.versionId });
  const conflictList = (items: PublicationConflict[]) =>
    items.map((item) => (
      <Text
        key={`${item.layer}-${item.typeId}-${item.organizationId ?? 'none'}-${item.setIds.join(',')}`}
      >
        {t('publication.context', {
          type: item.typeId,
          layer: t(`publication.${item.layer}`),
          organization: item.organizationId ?? '—',
        })}{' '}
        — {t('publication.sets', { ids: item.setIds.join(', ') })}
      </Text>
    ));
  return (
    <Stack>
      <Button onClick={() => void review()} loading={busy} disabled={busy}>
        {t('publication.review')}
      </Button>
      {notice && (
        <Alert color="yellow" role="alert">
          {t(`publication.${notice}`)}
        </Alert>
      )}
      <Message error={error} retry={() => void review()} />
      {conflicts.length > 0 && <Alert color="red">{conflictList(conflicts)}</Alert>}
      {report && (
        <Stack>
          <Title order={2}>{t('publication.title')}</Title>
          <Text>{t('publication.scopeNote')}</Text>
          <Title order={3}>{t('publication.changes')}</Title>
          {report.changes.length === 0 && <Text>{t('publication.noChanges')}</Text>}
          {report.changes.map((change) => (
            <Text key={`${change.layer}-${change.typeId}-${change.organizationId ?? 'none'}`}>
              {t('publication.context', {
                type: change.typeId,
                layer: t(`publication.${change.layer}`),
                organization: change.organizationId ?? '—',
              })}
              : {assignment(change.before)} → {assignment(change.after)}{' '}
              {change.lost && t('publication.lost')}
            </Text>
          ))}
          <Title order={3}>{t('publication.availability')}</Title>
          {report.availability.map((item) => (
            <Text key={`${item.organizationId}-${item.typeId}`}>
              {t('publication.unavailableContext', {
                type: item.typeId,
                organization: item.organizationId,
              })}
              : {t(item.available ? 'publication.available' : 'publication.notAvailable')}
            </Text>
          ))}
          <Title order={3}>{t('publication.unavailable')}</Title>
          {report.newlyUnavailable.length === 0 ? (
            <Text>{t('publication.noUnavailable')}</Text>
          ) : (
            report.newlyUnavailable.map((context) => (
              <Text key={`${context.organizationId ?? 'none'}-${context.typeId}`}>
                {t('publication.unavailableContext', {
                  type: context.typeId,
                  organization: context.organizationId,
                })}
              </Text>
            ))
          )}
          {report.conflicts.length > 0 && (
            <Alert color="red">
              <Text>{t('publication.ambiguous')}</Text>
              {conflictList(report.conflicts)}
            </Alert>
          )}
          {hasGaps && (
            <Checkbox
              label={t('publication.confirmGaps')}
              checked={confirmed}
              onChange={(e) => setConfirmed(e.currentTarget.checked)}
            />
          )}
          <Button
            disabled={busy || report.conflicts.length > 0 || (hasGaps && !confirmed)}
            loading={busy}
            onClick={() => void publish()}
          >
            {t('publication.publish')}
          </Button>
        </Stack>
      )}
    </Stack>
  );
}
