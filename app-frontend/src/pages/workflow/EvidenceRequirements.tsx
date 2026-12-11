import { useEffect, useState } from 'react';
import axios from 'axios';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceRequirement, WorkflowEvidenceRequirements, WorkflowEvidenceResolution, WorkflowJobState } from '@api/model';
import { workflowService } from '../../services/workflow.service';
import { Button } from './components/WorkflowButton';
import { PhotoCapture, type Photo } from './PhotoCapture';
import { deletePhoto, getPhoto, putPhoto } from './photoStore';

type Pending = { requirementId: number; request: WorkflowEvidenceResolution; photo?: { id: string; name: string; type: string; context: WorkflowEvidenceRequirement['context']; revision: number }; staged?: boolean };
export const resolutionKey = (jobId: number) => `restricted-workflow-resolution:${jobId}`;

export function EvidenceRequirements({ state, disabled, onState, onPending, onReload }: {
  state: WorkflowJobState; disabled: boolean; onState: (state: WorkflowJobState) => void; onPending: (pending: boolean) => void; onReload: () => void;
}) {
  const { t } = useTranslation();
  const [data, setData] = useState<WorkflowEvidenceRequirements | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [photos, setPhotos] = useState<Record<number, Photo[]>>({});
  const [reasons, setReasons] = useState<Record<number, string>>({});
  const [pending, setPending] = useState(() => localStorage.getItem(resolutionKey(state.jobId)) !== null);
  const [prevParams, setPrevParams] = useState({ jobId: state.jobId, revision: state.revision });
  if (prevParams.jobId !== state.jobId || prevParams.revision !== state.revision) {
    setPrevParams({ jobId: state.jobId, revision: state.revision });
    setData(null);
  }
  const [retry, setRetry] = useState(0);
  const [conflicted, setConflicted] = useState<string | null>(null);
  useEffect(() => {
    let active = true;
    workflowService.requirements(state.jobId).then((value) => {
      if (active && value.revision === state.revision) { setData(value); setError(''); }
      else if (active) setError(t('evidenceRequirements.stale'));
    }).catch(() => { if (active) setError(t('evidenceRequirements.loadError')); });
    return () => { active = false; };
  }, [state.jobId, state.revision, retry, t]);
  useEffect(() => { onPending(pending); }, [pending, onPending]);

  const run = async (initial?: Pending) => {
    if (busy || !navigator.locks) { setError(t('evidenceRequirements.lockError')); return; }
    setBusy(true); setError('');
    try {
      await navigator.locks.request(resolutionKey(state.jobId), { ifAvailable: true }, async (lock) => {
        if (!lock) throw new Error('lock');
        const key = resolutionKey(state.jobId);
        const saved = localStorage.getItem(key);
        if (initial && saved) throw new Error('pending');
        let operation: Pending = initial ?? JSON.parse(saved ?? 'null');
        if (!operation || !operation.request || !Number.isSafeInteger(operation.requirementId)) throw new Error('pending');
        if (initial) { localStorage.setItem(key, JSON.stringify(operation)); setPending(true); onPending(true); }
        if (operation.photo && !operation.staged) {
          const p = operation.photo;
          const file = new File([await getPhoto(p.id)], p.name, { type: p.type });
          const staged = await workflowService.stageJobEvidence(state.jobId, p.id, p.revision, p.context, file);
          if (!Number.isSafeInteger(staged.revision) || staged.revision! < 0) throw new Error('revision');
          operation = { ...operation, staged: true, request: { ...operation.request, revision: staged.revision! } };
          localStorage.setItem(key, JSON.stringify(operation));
        }
        const next = await workflowService.resolveEvidence(state.jobId, operation.requirementId, operation.request);
        localStorage.removeItem(key); setPending(false); onPending(false);
        if (operation.photo) void deletePhoto(operation.photo.id).catch(() => {});
        setPhotos({}); setReasons({}); onState(next);
      });
    } catch (e) {
      if (initial && axios.isAxiosError(e) && e.response?.status === 409) {
        localStorage.removeItem(resolutionKey(state.jobId)); setPending(false); onPending(false);
        if (initial.photo) void deletePhoto(initial.photo.id).catch(() => {});
        onReload();
        setError(t('evidenceRequirements.stale'));
        return;
      }
      const conflict = axios.isAxiosError(e) && e.response?.status === 409;
      setConflicted(conflict ? localStorage.getItem(resolutionKey(state.jobId)) : null);
      setError(conflict ? t('evidenceRequirements.stalePending') : t('evidenceRequirements.retryError'));
    } finally { setBusy(false); }
  };
  const clearConflict = async () => {
    if (!navigator.locks || busy) { setError(t('evidenceRequirements.lockError')); return; }
    setBusy(true);
    try {
      await navigator.locks.request(resolutionKey(state.jobId), { ifAvailable: true }, async (lock) => {
        if (!lock) throw new Error('lock');
        const key = resolutionKey(state.jobId);
        const saved = localStorage.getItem(key);
        if (!saved || saved !== conflicted) throw new Error('changed');
        const operation: Pending | null = saved ? JSON.parse(saved) : null;
        localStorage.removeItem(key);
        if (operation?.photo) void deletePhoto(operation.photo.id).catch(() => {});
        setPending(false); onPending(false); setConflicted(null); setError(''); onReload();
      });
    } catch { setError(t('evidenceRequirements.lockError')); }
    finally { setBusy(false); }
  };
  const attach = async (requirement: WorkflowEvidenceRequirement) => {
    const photo = photos[requirement.id]?.[0];
    if (!data || !photo || pending || disabled || busy) return;
    try {
      await putPhoto(photo.id, photo.file);
      await run({ requirementId: requirement.id, request: { revision: data.revision, idempotencyToken: crypto.randomUUID(), evidenceId: photo.id }, photo: { id: photo.id, name: photo.file.name, type: photo.file.type, context: requirement.context, revision: data.revision } });
    } catch { setError(t('evidenceRequirements.retryError')); }
  };
  return <section>
    <h2>{t('evidenceRequirements.title')}</h2>
    {error && <p role="alert">{error}</p>}
    {pending && <><p role="status">{t('evidenceRequirements.pending')}</p><Button type="button" size="xs" variant="light" color="brand" disabled={busy || disabled} onClick={() => void run()}>{t('evidenceRequirements.retry')}</Button>{conflicted && <Button type="button" size="xs" variant="light" color="warning" className="ml-2" disabled={busy || disabled} onClick={() => void clearConflict()}>{t('evidenceClearConflict')}</Button>}</>}
    {!data && !pending && <Button type="button" size="xs" variant="light" color="brand" onClick={() => { onReload(); setRetry((n) => n + 1); }}>{t('evidenceRequirements.reload')}</Button>}
    {data && <>
      {data.pendingDisposition && <p>{t('evidenceRequirements.disposition', { value: data.pendingDisposition })}</p>}
      {data.pendingDecision && <p>{t('evidenceRequirements.decision', { value: data.pendingDecision })}</p>}
      {data.requirements.map((requirement) => <div key={requirement.id}>
        <p>{t('evidenceRequirements.requirement', { id: requirement.id, event: requirement.eventId, category: t(`photo.context.${requirement.context}`) })}</p>
        {requirement.cursor && <p>{requirement.cursor.occurrenceId} / {requirement.cursor.ruleId}</p>}
        {requirement.disposition && <p>{requirement.disposition}</p>}
        {data.canAttach && <><PhotoCapture label={t('evidenceRequirements.photo')} photos={photos[requirement.id] ?? []} onChange={(value) => setPhotos({ ...photos, [requirement.id]: value.slice(-1) })} disabled={disabled || busy || pending} /><Button type="button" size="sm" color="brand" disabled={disabled || busy || pending || !photos[requirement.id]?.length} onClick={() => void attach(requirement)}>{t('evidenceRequirements.attach')}</Button></>}
        {data.canWaive && <><label>{t('evidenceRequirements.reason')} <textarea disabled={disabled || busy || pending} value={reasons[requirement.id] ?? ''} onChange={(e) => setReasons({ ...reasons, [requirement.id]: e.target.value })} /></label><Button type="button" size="sm" color="brand" disabled={disabled || busy || pending || !reasons[requirement.id]?.trim()} onClick={() => void run({ requirementId: requirement.id, request: { revision: data.revision, idempotencyToken: crypto.randomUUID(), reason: reasons[requirement.id].trim() } })}>{t('evidenceRequirements.waive')}</Button></>}
      </div>)}
    </>}
  </section>;
}
