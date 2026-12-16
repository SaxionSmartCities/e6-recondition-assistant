import { useCallback, useEffect, useRef, useState } from 'react';
import axios from 'axios';
import { useTranslation } from 'react-i18next';
import type { WorkflowJobState, WorkflowRepairRequest, WorkflowReviewRequest } from '@api/model';
import { workflowService, type WorkflowCommand, type WorkflowPayload } from '../../../services/workflow.service';
import { useAuth } from '../../../context/useAuth';
import type { Photo } from '../PhotoCapture';
import { correctionKey } from '../EvidenceLinks';
import { resolutionKey } from '../EvidenceRequirements';
import { deletePhoto } from '../photoStore';
import {
  canGoBack,
  currentRule,
  jobPendingKey,
  PhotoError,
  readPendingJob,
  restorePhoto,
  savePhoto,
  type PendingJob,
  type Rule,
  type Section,
} from '../workflowStorage';

export interface UseWorkflowJobReturn {
  state: WorkflowJobState | null;
  setState: React.Dispatch<React.SetStateAction<WorkflowJobState | null>>;
  payload: WorkflowPayload | null;
  currentRule: { section: Section; rule: Rule } | null;
  supported: boolean;
  canGoBack: boolean;
  busy: boolean;
  blocked: boolean;
  error: string;
  setError: (err: string) => void;
  urgent: boolean;
  technicians: { jobId: number; status: 'loading' | 'loaded' | 'error'; names: string[] } | null;
  activePreview: { key: string; status: 'ready' | 'error'; final: boolean } | null;
  previewKey: string;
  pendingJob: PendingJob | 'unrecoverable' | null;
  investigatedPending: string | null;
  pendingResolution: boolean;
  pendingCorrection: boolean;
  setPendingResolution: React.Dispatch<React.SetStateAction<boolean>>;
  setPendingCorrection: React.Dispatch<React.SetStateAction<boolean>>;
  payloadResult: { identity: string; id: number; payload?: WorkflowPayload; error?: boolean } | null;
  payloadId: number | undefined;
  identity: string;

  // Form states
  answer: string;
  setAnswer: (answer: string) => void;
  defectPhotos: Photo[];
  setDefectPhotos: React.Dispatch<React.SetStateAction<Photo[]>>;
  finalPhotos: Photo[];
  setFinalPhotos: React.Dispatch<React.SetStateAction<Photo[]>>;
  decision: WorkflowReviewRequest['decision'];
  setDecision: (decision: WorkflowReviewRequest['decision']) => void;
  repairDecision: WorkflowRepairRequest['decision'];
  setRepairDecision: (decision: WorkflowRepairRequest['decision']) => void;
  justification: string;
  setJustification: (justification: string) => void;
  terminationJustification: string;
  setTerminationJustification: (justification: string) => void;

  // Actions
  submitAnswer: (answerVal?: string, defectPhotosVal?: Photo[], finalPhotosVal?: Photo[]) => Promise<void>;
  executeCommand: (cmd: WorkflowCommand['command'], customJustification?: string) => Promise<void>;
  submitReview: (customDecision?: WorkflowReviewRequest['decision'], customJustification?: string, customPhotos?: Photo[]) => Promise<void>;
  submitRepair: (customDecision?: WorkflowRepairRequest['decision'], customJustification?: string, customPhotos?: Photo[]) => Promise<void>;
  retryPendingJob: () => Promise<void>;
  recoverPendingJob: (mode: 'abandon' | 'investigate' | 'acknowledge') => Promise<void>;
  reload: () => Promise<void>;
  retryPayload: () => void;
  retryPreview: () => void;
}

export function useWorkflowJob(jobId: number | undefined): UseWorkflowJobReturn {
  const { t } = useTranslation();
  const { user } = useAuth();

  const errorText = useCallback((error: unknown): string => {
    if (error instanceof PhotoError) return t(error.key);
    if (axios.isAxiosError(error)) {
      const status = error.response?.status;
      if (status === 409) return t('photo.stale');
      if (status === 404) return t('photo.notFound');
      if (status && status >= 400 && status < 500) return t('photo.rejected', { status });
    }
    return t('photo.networkError');
  }, [t]);

  const [state, setState] = useState<WorkflowJobState | null>(null);
  const identity = JSON.stringify([user?.managedId, user?.organization?.managedId]);
  const cacheRef = useRef<{ identity: string; values: Map<number, WorkflowPayload> }>({ identity, values: new Map() });
  if (cacheRef.current.identity !== identity) cacheRef.current = { identity, values: new Map() };

  const [payloadResult, setPayloadResult] = useState<{ identity: string; id: number; payload?: WorkflowPayload; error?: boolean } | null>(null);
  const [_payloadRetry, setPayloadRetry] = useState(0);
  const payloadId = state && state.jobId === jobId ? state.configurationPayloadId : undefined;
  const payload = payloadResult?.identity === identity && payloadResult.id === payloadId ? payloadResult.payload ?? null : null;

  useEffect(() => {
    if (payloadId === undefined) return;
    let active = true;
    const store = cacheRef.current;
    const saved = store.values.get(payloadId);
    if (saved) setPayloadResult({ identity, id: payloadId, payload: saved });
    else {
      setPayloadResult(null);
      void workflowService.payload(payloadId).then((value) => {
        if (active && cacheRef.current === store) { store.values.set(payloadId, value); setPayloadResult({ identity, id: payloadId, payload: value }); }
      }).catch(() => { if (active && cacheRef.current === store) setPayloadResult({ identity, id: payloadId, error: true }); });
    }
    return () => { active = false; };
  }, [identity, payloadId, _payloadRetry]);

  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [blocked, setBlocked] = useState(false);

  const [answer, setAnswer] = useState<string>('');
  const [preview, setPreview] = useState<{ key: string; status: 'ready' | 'error'; final: boolean } | null>(null);
  const [_previewRetry, setPreviewRetry] = useState(0);

  const [decision, setDecision] = useState<WorkflowReviewRequest['decision']>('RESUME');
  const [repairDecision, setRepairDecision] = useState<WorkflowRepairRequest['decision']>('REPAIR_DONE');
  const [justification, setJustification] = useState('');
  const [terminationJustification, setTerminationJustification] = useState('');

  const [defectPhotos, setDefectPhotos] = useState<Photo[]>([]);
  const [finalPhotos, setFinalPhotos] = useState<Photo[]>([]);

  const [pendingJob, setPendingJob] = useState<PendingJob | 'unrecoverable' | null>(() => jobId ? readPendingJob(jobId) : null);
  const [prevJobId, setPrevJobId] = useState(jobId);
  if (prevJobId !== jobId) {
    setPrevJobId(jobId);
    setPendingJob(jobId ? readPendingJob(jobId) : null);
  }
  const [pendingResolution, setPendingResolution] = useState(() => !!jobId && localStorage.getItem(resolutionKey(jobId)) !== null);
  const [pendingCorrection, setPendingCorrection] = useState(() => !!jobId && localStorage.getItem(correctionKey(jobId)) !== null);
  const [investigatedPending, setInvestigatedPending] = useState<string | null>(null);

  const [techniciansResponse, setTechniciansResponse] = useState<{ jobId: number; status: 'loaded' | 'error'; names: string[] } | null>(null);

  const flightRef = useRef(false);
  const loadGenerationRef = useRef(0);

  const current = state && state.lifecycle === 'IN_PROGRESS' ? currentRule(state, payload) : null;
  const hazardous = current?.rule.type === 'SAFETY_GATE' && answer === current.rule.hazardousAnswer;
  const previewResult = current?.rule.type === 'SAFETY_GATE' ? (hazardous ? 'FAIL' : 'PASS') : answer;
  const previewKey = state && state.jobId === jobId && state.cursor && answer && current && !hazardous && ['PASS', 'FAIL'].includes(previewResult) && !flightRef.current && !busy
    ? JSON.stringify([state.jobId, state.revision, state.cursor.occurrenceId, state.cursor.ruleId, previewResult]) : '';

  useEffect(() => {
    if (!previewKey || flightRef.current || busy) return;
    const controller = new AbortController();
    let active = true;
    const [id, revision, occurrenceId, ruleId, result] = JSON.parse(previewKey);
    void workflowService
      .previewAnswer(
        id,
        { revision, cursor: { occurrenceId, ruleId }, answer: result },
        controller.signal,
      )
      .then((value) => {
        if (active) {
          setPreview({
            key: previewKey,
            status: 'ready',
            final: value.disposition === 'COMPLETED' || value.disposition === 'SCRAPPED',
          });
        }
      })
      .catch((err) => {
        if (axios.isCancel(err) || !active) return;
        if (axios.isAxiosError(err) && err.response?.status === 409) return;
        if (active) setPreview({ key: previewKey, status: 'error', final: false });
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [previewKey, _previewRetry, busy]);

  const activePreview = preview?.key === previewKey && previewKey ? preview : null;
  const uncertainKey = `restricted-workflow-uncertain:${jobId}`;

  const load = useCallback(async () => {
    if (!jobId) return;
    const generation = ++loadGenerationRef.current;
    setBusy(true);
    try {
      const next = await workflowService.get(jobId);
      if (generation !== loadGenerationRef.current) return;
      const saved = sessionStorage.getItem(uncertainKey);
      const uncertain = saved !== null && next.revision <= Number(saved);
      if (!uncertain) sessionStorage.removeItem(uncertainKey);
      setState(next);
      setAnswer('');
      setBlocked(uncertain);
      if (uncertain) setError(t('workflow.uncertain'));
    }
    catch (e) {
      if (generation === loadGenerationRef.current) {
        setState(null);
        setError(errorText(e));
        setBlocked(true);
      }
    }
    finally {
      if (generation === loadGenerationRef.current) setBusy(false);
    }
  }, [jobId, uncertainKey, t, errorText]);

  useEffect(() => {
    void load();
    const generationRef = loadGenerationRef;
    return () => { generationRef.current += 1; };
  }, [load, identity]);

  useEffect(() => {
    const sync = (event: StorageEvent) => {
      if (jobId && (event.key === jobPendingKey(jobId) || event.key === null)) {
        setPendingJob(readPendingJob(jobId));
      }
    };
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, [jobId]);

  const urgent = state?.jobId === jobId && state?.lifecycle === 'ESCALATED' && state.escalationPriority === 'URGENT';
  const technicians = !jobId || !urgent
    ? null
    : techniciansResponse?.jobId === jobId
      ? { jobId, status: techniciansResponse.status, names: techniciansResponse.names }
      : { jobId, status: 'loading' as const, names: [] };

  useEffect(() => {
    if (!jobId || !urgent) return;
    let active = true;
    void workflowService.getTechnicians(jobId).then((people) => {
      if (active) setTechniciansResponse({ jobId, status: 'loaded', names: people.map((person) => person.displayName) });
    }).catch(() => {
      if (active) setTechniciansResponse({ jobId, status: 'error', names: [] });
    });
    return () => { active = false; };
  }, [jobId, urgent]);

  const runPendingJob = async (initial: PendingJob, fresh = false) => {
    if (!navigator.locks) throw new PhotoError('photo.uploadLockRequired');
    await navigator.locks.request(jobPendingKey(initial.jobId), { ifAvailable: true }, async (lock) => {
      if (!lock) throw new PhotoError('photo.uploadBusy');
      let pending = readPendingJob(initial.jobId);
      if (fresh) {
        if (pending) throw new PhotoError('photo.uploadExists');
        localStorage.setItem(jobPendingKey(initial.jobId), JSON.stringify(initial));
        pending = initial;
        setPendingJob(initial);
      }
      if (!pending || pending === 'unrecoverable' || pending.actionStarted) throw new PhotoError('photo.uploadCannotResume');
      const persist = () => { localStorage.setItem(jobPendingKey(initial.jobId), JSON.stringify(pending)); setPendingJob(pending); };
      for (const photo of pending.photos) {
        photo.revision ??= pending.revision;
        persist();
        const staged = await workflowService.stageJobEvidence(pending.jobId, photo.id, photo.revision, photo.context, await restorePhoto(photo));
        if (!Number.isSafeInteger(staged.revision) || staged.revision! < 0) throw new PhotoError('photo.missingRevision');
        pending.revision = staged.revision!;
        persist();
      }
      pending.actionStarted = true;
      persist();
      const ids = (context: 'DEFECT' | 'FINAL') => pending!.photos.filter((photo) => photo.context === context).map((photo) => photo.id) as unknown as Set<string>;
      const action = pending.action;
      let next: WorkflowJobState;
      try {
        next = action.kind === 'answer'
          ? await workflowService.answer(pending.jobId, {
            revision: pending.revision,
            cursor: action.cursor,
            answer: action.answer,
            ...(pending.photos.some((p) => p.context === 'DEFECT') ? { defectEvidenceIds: ids('DEFECT') } : {}),
            ...(pending.photos.some((p) => p.context === 'FINAL') ? { finalEvidenceIds: ids('FINAL') } : {}),
          })
          : action.kind === 'repair'
            ? await workflowService.repair(pending.jobId, { revision: pending.revision, decision: action.decision, justification: action.justification, finalEvidenceIds: ids('FINAL') })
            : await workflowService.review(pending.jobId, { revision: pending.revision, decision: action.decision, justification: action.justification, finalEvidenceIds: ids('FINAL') });
      } catch (e) {
        const status = axios.isAxiosError(e) ? e.response?.status : undefined;
        if (status && [400, 403, 404, 409, 422].includes(status)) {
          pending.actionRejected = true;
          persist();
        }
        throw e;
      }
      localStorage.removeItem(jobPendingKey(initial.jobId));
      for (const photo of pending.photos) if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
      setPendingJob(null);
      setState(next);
      setAnswer('');
      setDefectPhotos([]);
      setFinalPhotos([]);
      setJustification('');
    });
  };

  const retryPendingJob = async () => {
    if (!pendingJob || pendingJob === 'unrecoverable' || pendingJob.actionStarted || flightRef.current || busy) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      await runPendingJob(pendingJob);
    } catch (e) {
      setError(errorText(e));
      setPendingJob(readPendingJob(pendingJob.jobId));
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const recoverPendingJob = async (mode: 'abandon' | 'investigate' | 'acknowledge') => {
    if (!jobId || flightRef.current || busy) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      if (!navigator.locks) throw new PhotoError('photo.recoveryLockRequired');
      await navigator.locks.request(jobPendingKey(jobId), { ifAvailable: true }, async (lock) => {
        if (!lock) throw new PhotoError('photo.uploadBusy');
        const raw = localStorage.getItem(jobPendingKey(jobId));
        const pending = readPendingJob(jobId);
        if (!raw || !pending || pending === 'unrecoverable') throw new PhotoError('photo.recoveryUnavailable');
        if (mode === 'abandon' && pending.actionStarted && !pending.actionRejected) throw new PhotoError('photo.investigateFirst');
        if (mode !== 'abandon' && (!pending.actionStarted || pending.actionRejected)) throw new PhotoError('photo.actionNotUncertain');
        if (mode === 'acknowledge' && investigatedPending !== raw) throw new PhotoError('photo.reloadFirst');
        const next = await workflowService.get(jobId);
        if (localStorage.getItem(jobPendingKey(jobId)) !== raw) throw new PhotoError('photo.uploadChanged');
        const savedUncertainty = sessionStorage.getItem(uncertainKey);
        const stillUncertain = savedUncertainty !== null && next.revision <= Number(savedUncertainty);
        if (!stillUncertain) sessionStorage.removeItem(uncertainKey);
        setState(next);
        setBlocked(stillUncertain);
        setAnswer('');
        setDefectPhotos([]);
        setFinalPhotos([]);
        setJustification('');
        if (stillUncertain) setError(t('workflow.uncertain'));
        if (mode === 'investigate') {
          setInvestigatedPending(raw);
          return;
        }
        localStorage.removeItem(jobPendingKey(jobId));
        setPendingJob(null);
        setInvestigatedPending(null);
        for (const photo of pending.photos) if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
      });
    } catch (e) {
      setInvestigatedPending(null);
      setError(errorText(e));
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const submitAnswer = async (answerVal?: string, defectPhotosVal?: Photo[], finalPhotosVal?: Photo[]) => {
    const effectiveAnswer = answerVal ?? answer;
    const effectiveDefectPhotos = defectPhotosVal ?? defectPhotos;
    const effectiveFinalPhotos = finalPhotosVal ?? finalPhotos;

    if (state?.lifecycle !== 'IN_PROGRESS' || !state.cursor || !effectiveAnswer || flightRef.current || blocked || busy || pendingJob || readPendingJob(state.jobId)) return;
    const currentRuleItem = currentRule(state, payload);
    if (!currentRuleItem) return;
    const result = currentRuleItem.rule.type === 'SAFETY_GATE' ? (effectiveAnswer === currentRuleItem.rule.hazardousAnswer ? 'FAIL' : 'PASS') : effectiveAnswer;
    if (result !== 'PASS' && result !== 'FAIL') return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      const isHaz = currentRuleItem.rule.type === 'SAFETY_GATE' && effectiveAnswer === currentRuleItem.rule.hazardousAnswer;
      const photos = [
        ...((currentRuleItem.rule.type === 'INSPECTION_POINT' || currentRuleItem.rule.type === 'APPROVED_ACTION') && result === 'FAIL' ? effectiveDefectPhotos.map((photo) => ({ photo, context: 'DEFECT' as const })) : []),
        ...(activePreview?.final && !isHaz ? effectiveFinalPhotos.map((photo) => ({ photo, context: 'FINAL' as const })) : []),
      ];
      if (photos.length) {
        const saved: PendingJob = {
          jobId: state.jobId,
          revision: state.revision,
          photos: await Promise.all(photos.map(async ({ photo, context }) => ({ ...await savePhoto(photo), context }))),
          action: { kind: 'answer', cursor: state.cursor, answer: result },
        };
        await runPendingJob(saved, true);
        return;
      }
      setState(await workflowService.answer(state.jobId, { revision: state.revision, cursor: state.cursor, answer: result }));
      setAnswer('');
      setDefectPhotos([]);
      setFinalPhotos([]);
    } catch (e) {
      if (readPendingJob(state.jobId)) {
        setPendingJob(readPendingJob(state.jobId));
        setError(errorText(e));
        return;
      }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e));
      setBlocked(true);
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const executeCommand = async (value: WorkflowCommand['command'], customJustification?: string) => {
    const justificationToUse = customJustification ?? terminationJustification;
    const technician = user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) ?? false;
    const operator = user?.roles.some((role) => ['operator', 'technician', 'supervisor', 'administrator'].includes(role)) ?? false;
    const eligible = state && (value === 'UNDO' ? technician && ['COMPLETED', 'SCRAPPED'].includes(state.lifecycle)
      : value === 'TERMINATE' ? !!justificationToUse.trim() && (technician && ['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE'].includes(state.lifecycle) || operator && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle))
        : value === 'RESUME' ? operator && ['ON_HOLD', 'REPAIRED'].includes(state.lifecycle) : state.lifecycle === 'IN_PROGRESS');
    if (!state || state.jobId !== jobId || pendingJob || pendingResolution || pendingCorrection || readPendingJob(state.jobId) || !eligible || !state.cursor?.occurrenceId || !state.cursor.ruleId || (value === 'GO_BACK' && !canGoBack(state, payload)) || flightRef.current || blocked || busy) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      setState(await workflowService.command(state.jobId, { revision: state.revision, cursor: state.cursor, command: value, ...(value === 'TERMINATE' ? { justification: justificationToUse.trim() } : {}) }));
      setAnswer('');
      setTerminationJustification('');
    } catch (e) {
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e));
      setBlocked(true);
      if (status === 409 && (value === 'TERMINATE' || value === 'UNDO')) await load();
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const submitReview = async (customDecision?: WorkflowReviewRequest['decision'], customJustification?: string, customPhotos?: Photo[]) => {
    const decisionToUse = customDecision ?? decision;
    const justificationToUse = customJustification ?? justification;
    const photosToUse = customPhotos ?? finalPhotos;

    if (!state || pendingJob || readPendingJob(state.jobId) || state.lifecycle !== 'ESCALATED' || !justificationToUse.trim() || flightRef.current || blocked || busy ||
        !user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role))) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      if ((decisionToUse === 'SCRAP_DEVICE' || decisionToUse === 'TERMINATE') && photosToUse.length) {
        const saved: PendingJob = {
          jobId: state.jobId,
          revision: state.revision,
          photos: await Promise.all(photosToUse.map(async (photo) => ({ ...await savePhoto(photo), context: 'FINAL' as const }))),
          action: { kind: 'review', decision: decisionToUse, justification: justificationToUse.trim() },
        };
        await runPendingJob(saved, true);
        return;
      }
      let revision = state.revision;
      const ids: string[] = [];
      if (decisionToUse === 'SCRAP_DEVICE' || decisionToUse === 'TERMINATE') {
        for (const photo of photosToUse) {
          photo.revision ??= revision;
          const staged = await workflowService.stageJobEvidence(state.jobId, photo.id, photo.revision, 'FINAL', photo.file);
          if (staged.revision == null) throw new PhotoError('photo.missingRevision');
          revision = staged.revision;
          ids.push(photo.id);
        }
      }
      setState(await workflowService.review(state.jobId, { revision, decision: decisionToUse, justification: justificationToUse.trim(), ...(ids.length ? { finalEvidenceIds: ids as unknown as Set<string> } : {}) }));
      setJustification('');
      setFinalPhotos([]);
    } catch (e) {
      if (readPendingJob(state.jobId)) {
        setPendingJob(readPendingJob(state.jobId));
        setError(errorText(e));
        return;
      }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e));
      setBlocked(true);
      if (status === 409) await load();
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const submitRepair = async (customDecision?: WorkflowRepairRequest['decision'], customJustification?: string, customPhotos?: Photo[]) => {
    const decisionToUse = customDecision ?? repairDecision;
    const justificationToUse = customJustification ?? justification;
    const photosToUse = customPhotos ?? finalPhotos;

    if (!state || state.jobId !== jobId || pendingJob || pendingResolution || pendingCorrection || readPendingJob(state.jobId) || state.lifecycle !== 'IN_REPAIR' || !justificationToUse.trim() || flightRef.current || blocked || busy ||
        !user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role))) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      if (decisionToUse === 'SCRAP_DEVICE' && photosToUse.length) {
        const saved: PendingJob = {
          jobId: state.jobId,
          revision: state.revision,
          photos: await Promise.all(photosToUse.map(async (photo) => ({ ...await savePhoto(photo), context: 'FINAL' as const }))),
          action: { kind: 'repair', decision: 'SCRAP_DEVICE', justification: justificationToUse.trim() },
        };
        await runPendingJob(saved, true);
        return;
      }
      setState(await workflowService.repair(state.jobId, { revision: state.revision, decision: decisionToUse, justification: justificationToUse.trim() }));
      setJustification('');
      setFinalPhotos([]);
    } catch (e) {
      if (readPendingJob(state.jobId)) {
        setPendingJob(readPendingJob(state.jobId));
        setError(errorText(e));
        return;
      }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e));
      setBlocked(true);
      if (status === 409) await load();
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const reload = async () => {
    setError('');
    await load();
  };

  const retryPayload = () => {
    setPayloadRetry((value) => value + 1);
  };

  const retryPreview = () => {
    setPreview(null);
    setPreviewRetry((value) => value + 1);
  };

  const supported = !!(current && ['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'].includes(current.rule.type) &&
    (current.rule.type !== 'SAFETY_GATE' || ['YES', 'NO'].includes(current.rule.hazardousAnswer ?? '')));
  const canBack = state ? canGoBack(state, payload) : false;

  return {
    state,
    setState,
    payload,
    currentRule: current,
    supported,
    canGoBack: canBack,
    busy,
    blocked,
    error,
    setError,
    urgent: !!urgent,
    technicians,
    activePreview,
    previewKey,
    pendingJob,
    investigatedPending,
    pendingResolution,
    pendingCorrection,
    setPendingResolution,
    setPendingCorrection,
    payloadResult,
    payloadId,
    identity,

    answer,
    setAnswer,
    defectPhotos,
    setDefectPhotos,
    finalPhotos,
    setFinalPhotos,
    decision,
    setDecision,
    repairDecision,
    setRepairDecision,
    justification,
    setJustification,
    terminationJustification,
    setTerminationJustification,

    submitAnswer,
    executeCommand,
    submitReview,
    submitRepair,
    retryPendingJob,
    recoverPendingJob,
    reload,
    retryPayload,
    retryPreview,
  };
}
