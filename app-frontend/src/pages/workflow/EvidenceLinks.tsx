import { useEffect, useState } from 'react';
import axios from 'axios';
import { Alert, Anchor, Group, List, Stack, Text, Textarea, Title, Button } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceAssociation, WorkflowEvidenceCorrectionRequest, WorkflowEvidenceHistory, WorkflowJobState } from '@api/model';
import { workflowService } from '../../services/workflow.service';
import { PhotoCapture, type Photo } from './PhotoCapture';
import { deletePhoto, getPhoto, putPhoto } from './photoStore';

export const correctionKey = (jobId: number) => `restricted-workflow-correction:${jobId}`;
type Pending = { request: WorkflowEvidenceCorrectionRequest; photo: { id: string; name: string; type: string; context: WorkflowEvidenceAssociation['context']; revision: number }; staged: boolean };

export function EvidenceLinks({ jobId, revision, disabled = false, onPending, onState, onReload }: { jobId: number; revision: number; disabled?: boolean; onPending?: (pending: boolean) => void; onState?: (state: WorkflowJobState) => void; onReload?: () => void }) {
  const { t } = useTranslation();
  const [history, setHistory] = useState<WorkflowEvidenceHistory | null>(null);
  const [failed, setFailed] = useState(false);
  const [prevParams, setPrevParams] = useState({ jobId, revision });
  if (prevParams.jobId !== jobId || prevParams.revision !== revision) {
    setPrevParams({ jobId, revision });
    setHistory(null);
    setFailed(false);
  }
  const [pending, setPending] = useState(() => localStorage.getItem(correctionKey(jobId)) !== null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [conflicted, setConflicted] = useState<string | null>(null);
  const [photos, setPhotos] = useState<Record<string, Photo[]>>({});
  const [reasons, setReasons] = useState<Record<string, string>>({});

  useEffect(() => {
    onPending?.(pending);
  }, [pending, onPending]);

  useEffect(() => {
    const listener = (event: StorageEvent) => {
      if (event.key === correctionKey(jobId) || event.key === null) {
        setPending(localStorage.getItem(correctionKey(jobId)) !== null);
      }
    };
    window.addEventListener('storage', listener);
    return () => window.removeEventListener('storage', listener);
  }, [jobId]);
  const run = async (initial?: Pending, photo?: File) => {
    if (busy || !navigator.locks) { setError(t('evidenceRequirements.lockError')); return; }
    setBusy(true); setError('');
    if (initial) onPending?.(true);
    try {
      await navigator.locks.request(correctionKey(jobId), { ifAvailable: true }, async (lock) => {
        if (!lock) throw new Error('lock');
        const key = correctionKey(jobId);
        const saved = localStorage.getItem(key);
        if (initial && saved) throw new Error('pending');
        let operation: Pending = initial ?? JSON.parse(saved ?? 'null');
        if (!operation?.request || !operation.photo || typeof operation.staged !== 'boolean') throw new Error('pending');
        if (initial && photo) {
          await putPhoto(operation.photo.id, photo);
          try { localStorage.setItem(key, JSON.stringify(operation)); } catch (e) { void deletePhoto(operation.photo.id).catch(() => {}); throw e; }
          setPending(true); onPending?.(true);
        }
        if (!operation.staged) {
          const p = operation.photo;
          const file = new File([await getPhoto(p.id)], p.name, { type: p.type });
          const staged = await workflowService.stageJobEvidence(jobId, p.id, p.revision, p.context, file);
          if (!Number.isSafeInteger(staged.revision) || staged.revision! < 0) throw new Error('revision');
          operation = { ...operation, staged: true, request: { ...operation.request, revision: staged.revision! } };
          localStorage.setItem(key, JSON.stringify(operation));
        }
        const result = await workflowService.correctEvidence(jobId, operation.request);
        localStorage.removeItem(key); setPending(false); onPending?.(false);
        void deletePhoto(operation.photo.id).catch(() => {});
        setPhotos({}); setReasons({}); setConflicted(null); onState?.(result);
      });
    } catch (e) {
      if (initial && localStorage.getItem(correctionKey(jobId)) === null) onPending?.(false);
      const conflict = axios.isAxiosError(e) && e.response?.status === 409;
      setConflicted(conflict ? localStorage.getItem(correctionKey(jobId)) : null);
      setError(conflict ? t('evidenceRequirements.stalePending') : t('evidenceRequirements.retryError'));
    } finally { setBusy(false); }
  };
  const clearConflict = async () => {
    if (!navigator.locks || busy) return;
    setBusy(true);
    try {
      await navigator.locks.request(correctionKey(jobId), { ifAvailable: true }, async (lock) => {
        const key = correctionKey(jobId); const saved = localStorage.getItem(key);
        if (!lock || !saved || saved !== conflicted) throw new Error('changed');
        const operation: Pending = JSON.parse(saved);
        localStorage.removeItem(key); void deletePhoto(operation.photo.id).catch(() => {});
        setPending(false); onPending?.(false); setConflicted(null); setError(''); onReload?.();
      });
    } catch { setError(t('evidenceRequirements.lockError')); } finally { setBusy(false); }
  };
  useEffect(() => {
    let active = true;
    void workflowService.evidenceHistory(jobId).then((result) => { if (active) { if (result.revision === revision) setHistory(result); else setFailed(true); } })
      .catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, [jobId, revision]);
  const prefix = import.meta.env.VITE_FILE_SYSTEM_URL;
  const link = (item: WorkflowEvidenceAssociation) => (
    <>
      {t(`photo.context.${item.context}`)}:{' '}
      {prefix && (
        <Anchor href={`${prefix.replace(/\/+$/, '')}/${item.filePath.replace(/^\/+/, '')}`} target="_blank" rel="noreferrer" fw={500}>
          {t('photo.open')}
        </Anchor>
      )}{' '}
      <Text span c="dimmed" size="sm">{item.actorIssuer} / {item.actorSubject} — {item.recordedAt}</Text>
    </>
  );
  return (
    <Stack component="section" gap="sm">
      {failed && <Alert color="danger" variant="light">{t('photo.error')}</Alert>}
      {error && <Alert color="danger" variant="light">{error}</Alert>}
      {pending && (
        <Group gap="xs">
          <Text role="status" size="sm">{t('evidenceHistory.pending')}</Text>
          <Button type="button" size="xs" variant="light" color="brand" disabled={busy || disabled} onClick={() => void run()}>{t('evidenceHistory.retry')}</Button>
          {conflicted && <Button type="button" size="xs" variant="light" color="warning" disabled={busy || disabled} onClick={() => void clearConflict()}>{t('evidenceClearConflict')}</Button>}
        </Group>
      )}
      {history && history.items.length > 0 && (
        <>
          <Title order={2} size="h4">{t('photo.associated')}</Title>
          <Text size="sm" c="dimmed">{t('photo.public')}</Text>
          <List spacing="md" listStyleType="none">
            {history.items.map((item) => (
              <List.Item key={item.original.evidenceId}>
                <Stack gap="xs">
                  <Text>{t('evidenceHistory.original')}: {link(item.original)}</Text>
                  <Text>{t('evidenceHistory.current')}: {link(item.current)}</Text>
                  {item.corrections.length > 0 && (
                    <List size="sm" withPadding>
                      {item.corrections.map((correction) => (
                        <List.Item key={correction.id}>
                          {link(correction.replacement)} — {correction.actorIssuer} / {correction.actorSubject} — {correction.recordedAt} — {correction.reason}
                        </List.Item>
                      ))}
                    </List>
                  )}
                  {history.canCorrect && (
                    <>
                      <PhotoCapture label={t('evidenceHistory.photo')} photos={photos[item.original.evidenceId] ?? []} onChange={(value) => setPhotos({ ...photos, [item.original.evidenceId]: value.slice(-1) })} disabled={disabled || pending || busy} />
                      <Textarea label={t('evidenceHistory.reason')} autosize minRows={2} disabled={disabled || pending || busy} value={reasons[item.original.evidenceId] ?? ''} onChange={(e) => setReasons({ ...reasons, [item.original.evidenceId]: e.currentTarget.value })} />
                      <Group>
                        <Button type="button" size="sm" color="brand" disabled={disabled || pending || busy || !photos[item.original.evidenceId]?.length || !reasons[item.original.evidenceId]?.trim()} onClick={() => {
                          const photo = photos[item.original.evidenceId][0];
                          void run({ request: { revision, originalId: item.original.evidenceId, currentId: item.current.evidenceId, replacementId: photo.id, reason: reasons[item.original.evidenceId].trim(), idempotencyToken: crypto.randomUUID() }, photo: { id: photo.id, name: photo.file.name, type: photo.file.type, context: item.original.context, revision }, staged: false }, photo.file);
                        }}>{t('evidenceHistory.correct')}</Button>
                      </Group>
                    </>
                  )}
                </Stack>
              </List.Item>
            ))}
          </List>
        </>
      )}
    </Stack>
  );
}
