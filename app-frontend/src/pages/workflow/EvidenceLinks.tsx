import { useEffect, useRef, useState } from 'react';
import axios from 'axios';
import { Alert, Anchor, Button, Card, Group, Image, List, Modal, Stack, Text, Title, Tooltip } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceAssociation, WorkflowEvidenceCorrectionRequest, WorkflowEvidenceHistory, WorkflowEvidenceHistoryItem, WorkflowJobState } from '@api/model';
import { workflowService } from '../../services/workflow.service';
import { deletePhoto, getPhoto, putPhoto } from './photoStore';
import { EvidenceThumbnail, type EvidencePreviewData } from './EvidenceThumbnail';
import { EvidenceCorrectionModal } from './EvidenceCorrectionModal';
import { DateDisplay } from '../../components/DateDisplay';
import type { WorkflowPayload } from '../../services/workflow.service';
import { findRuleDisplayName } from './workflowStorage';

export const correctionKey = (jobId: number) => `restricted-workflow-correction:${jobId}`;
type Pending = { request: WorkflowEvidenceCorrectionRequest; photo: { id: string; name: string; type: string; context: WorkflowEvidenceAssociation['context']; revision: number }; staged: boolean };

export function EvidenceLinks({
  jobId,
  revision,
  disabled = false,
  onPending,
  onState,
  onReload,
  payload,
  onCountChange,
}: {
  jobId: number;
  revision: number;
  disabled?: boolean;
  onPending?: (pending: boolean) => void;
  onState?: (state: WorkflowJobState) => void;
  onReload?: () => void;
  payload?: WorkflowPayload | null;
  onCountChange?: (count: number) => void;
}) {
  const { t } = useTranslation();
  const countChangeRef = useRef(onCountChange);
  countChangeRef.current = onCountChange;
  const [history, setHistory] = useState<WorkflowEvidenceHistory | null>(null);
  const [failed, setFailed] = useState(false);
  const [prevParams, setPrevParams] = useState({ jobId, revision });
  if (prevParams.jobId !== jobId || prevParams.revision !== revision) {
    setPrevParams({ jobId, revision });
    setHistory(null);
    setFailed(false);
    countChangeRef.current?.(0);
  }
  const [pending, setPending] = useState(() => localStorage.getItem(correctionKey(jobId)) !== null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [conflicted, setConflicted] = useState<string | null>(null);
  const [correctingItem, setCorrectingItem] = useState<WorkflowEvidenceHistoryItem | null>(null);
  const [preview, setPreview] = useState<EvidencePreviewData | null>(null);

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
        setConflicted(null); onState?.(result);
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
    void workflowService.evidenceHistory(jobId).then((result) => {
      if (active) {
        if (result.revision === revision) {
          setHistory(result);
          countChangeRef.current?.(result.items.length);
        } else {
          setFailed(true);
          countChangeRef.current?.(0);
        }
      }
    }).catch(() => {
      if (active) {
        setFailed(true);
        countChangeRef.current?.(0);
      }
    });
    return () => { active = false; };
  }, [jobId, revision]);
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
          <List spacing="md" listStyleType="none" p={0}>
            {history.items.map((item) => {
              const isCorrected = item.original.evidenceId !== item.current.evidenceId || item.corrections.length > 0;
              const ruleDisplayName = item.original.context === 'DEFECT'
                ? findRuleDisplayName(payload, item.original.cursor ?? item.current.cursor)
                : null;
              const baseContext = t(`photo.context.${item.original.context}`);
              const header = ruleDisplayName ? `${baseContext} — ${ruleDisplayName}` : baseContext;

              return (
                <List.Item key={item.original.evidenceId}>
                  <Card withBorder p="sm" radius="md">
                    <Stack gap="sm">
                      <Group justify="space-between" align="center">
                        <Text fw={500}>{header}</Text>
                        {history.canCorrect && (
                          <Button
                            type="button"
                            size="xs"
                            variant="light"
                            color="brand"
                            disabled={disabled || pending || busy}
                            onClick={() => setCorrectingItem(item)}
                          >
                            {t('evidenceHistory.correct')}
                          </Button>
                        )}
                      </Group>
                      {!isCorrected ? (
                        <EvidenceThumbnail item={item.current} label={header} onPreview={setPreview} />
                      ) : (
                        <Group gap="md" wrap="wrap">
                          <EvidenceThumbnail
                            item={item.original}
                            badgeText={t('evidenceHistory.original')}
                            badgeColor="gray"
                            label={header}
                            onPreview={setPreview}
                          />
                          <EvidenceThumbnail
                            item={item.current}
                            badgeText={t('evidenceHistory.current')}
                            badgeColor="teal"
                            label={header}
                            onPreview={setPreview}
                          />
                        </Group>
                      )}
                      {item.corrections.length > 0 && (
                        <List size="sm" withPadding>
                          {item.corrections.map((correction) => {
                            const actor = correction.actorDisplayName || correction.actorSubject;
                            return (
                              <List.Item key={correction.id}>
                                <Group gap="xs" wrap="wrap">
                                  <Tooltip label={`Issuer: ${correction.actorIssuer}`}>
                                    <Text span size="sm" c="dimmed" style={{ cursor: 'help' }}>
                                      {actor}
                                    </Text>
                                  </Tooltip>
                                  <Text span size="sm" c="dimmed">
                                    — <DateDisplay date={correction.recordedAt} /> — {correction.reason}
                                  </Text>
                                </Group>
                              </List.Item>
                            );
                          })}
                        </List>
                      )}
                    </Stack>
                  </Card>
                </List.Item>
              );
            })}
          </List>
          <EvidenceCorrectionModal
            opened={correctingItem !== null}
            item={correctingItem}
            label={
              correctingItem && correctingItem.original.context === 'DEFECT'
                ? (findRuleDisplayName(payload, correctingItem.original.cursor ?? correctingItem.current.cursor)
                    ? `${t('photo.context.DEFECT')} — ${findRuleDisplayName(payload, correctingItem.original.cursor ?? correctingItem.current.cursor)}`
                    : undefined)
                : undefined
            }
            onClose={() => setCorrectingItem(null)}
            disabled={disabled || pending}
            busy={busy}
            onSubmit={async ({ photo, reason, item }) => {
              const original = item.original;
              const current = item.current;
              await run(
                {
                  request: {
                    revision,
                    originalId: original.evidenceId,
                    currentId: current.evidenceId,
                    replacementId: photo.id,
                    reason,
                    idempotencyToken: crypto.randomUUID(),
                  },
                  photo: {
                    id: photo.id,
                    name: photo.file.name,
                    type: photo.file.type,
                    context: original.context,
                    revision,
                  },
                  staged: false,
                },
                photo.file
              );
              setCorrectingItem(null);
            }}
          />
        </>
      )}
      <Modal
        opened={preview !== null}
        onClose={() => setPreview(null)}
        size="xl"
        centered
        title={preview?.label}
      >
        {preview ? (
          <Stack align="center" gap="sm">
            <Image
              src={preview.url}
              alt={preview.label}
              fit="contain"
              mah="75vh"
              radius="sm"
            />
            <Group justify="space-between" w="100%">
              <Text size="xs" c="dimmed">
                {preview.details}
              </Text>
              {preview.url ? (
                <Anchor href={preview.url} target="_blank" rel="noreferrer" size="xs">
                  {t('photo.open')}
                </Anchor>
              ) : null}
            </Group>
          </Stack>
        ) : null}
      </Modal>
    </Stack>
  );
}
