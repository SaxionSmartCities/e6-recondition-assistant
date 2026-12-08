import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import axios from 'axios';
import { useTranslation } from 'react-i18next';
import type { DeviceType, WorkflowJobState, WorkflowRepairRequest, WorkflowReviewRequest, WorkflowStartRequest } from '@api/model';
import { workflowService, type WorkflowCommand, type WorkflowPayload } from '../../services/workflow.service';
import { deviceTypesService } from '../../services/device-types.service';
import { useAuth } from '../../context/useAuth';
import { PhotoCapture, type Photo } from './PhotoCapture';
import { correctionKey, EvidenceLinks } from './EvidenceLinks';
import { EvidenceRequirements, resolutionKey } from './EvidenceRequirements';
import { deletePhoto, getPhoto, putPhoto } from './photoStore';
import type translations from '../../../public/locales/en/translation.json';

export const START_PENDING = 'restricted-workflow-start-pending';

export function parseJobId(value: string | undefined): number | undefined {
  if (!value || !/^[1-9][0-9]*$/.test(value)) return undefined;
  const id = Number(value);
  return Number.isSafeInteger(id) ? id : undefined;
}

type SavedIntake = { id: string; name: string; type: string; data?: string; storageKey?: string };
type PendingStart = WorkflowStartRequest & { intakePhotos?: SavedIntake[]; intakeStaged?: boolean };

type PendingJob = {
  jobId: number; revision: number; photos: (SavedIntake & { context: 'DEFECT' | 'FINAL'; revision?: number })[];
  action: { kind: 'answer'; cursor: NonNullable<WorkflowJobState['cursor']>; answer: 'PASS' | 'FAIL' } |
    { kind: 'review'; decision: WorkflowReviewRequest['decision']; justification: string } |
    { kind: 'repair'; decision: 'SCRAP_DEVICE'; justification: string };
  actionStarted?: boolean;
  actionRejected?: boolean;
};
const jobPendingKey = (id: number) => `restricted-workflow-job-evidence:${id}`;

class PhotoError extends Error {
  constructor(public key: `photo.${Exclude<keyof typeof translations.photo, 'context'>}`) { super(key); }
}

function readPendingJob(id: number): PendingJob | 'unrecoverable' | null {
  const saved = localStorage.getItem(jobPendingKey(id));
  if (!saved) return null;
  try {
    const value = JSON.parse(saved);
    if (value.jobId === id && Number.isSafeInteger(value.revision) && value.revision >= 0 &&
        Array.isArray(value.photos) && value.photos.length > 0 && value.photos.every((p: PendingJob['photos'][number]) =>
          p && typeof p.id === 'string' && typeof p.name === 'string' && typeof p.type === 'string' && (typeof p.data === 'string' || typeof p.storageKey === 'string') &&
          ['DEFECT', 'FINAL'].includes(p.context) && (p.revision === undefined || (Number.isSafeInteger(p.revision) && p.revision >= 0))) &&
        ((value.action?.kind === 'answer' && ['PASS', 'FAIL'].includes(value.action.answer) &&
          typeof value.action.cursor?.occurrenceId === 'string' && typeof value.action.cursor?.ruleId === 'string') ||
         (value.action?.kind === 'review' && ['SCRAP_DEVICE', 'TERMINATE'].includes(value.action.decision) && typeof value.action.justification === 'string' && value.action.justification.trim()) ||
         (value.action?.kind === 'repair' && value.action.decision === 'SCRAP_DEVICE' && typeof value.action.justification === 'string' && value.action.justification.trim())) &&
        (value.actionStarted === undefined || typeof value.actionStarted === 'boolean') &&
        (value.actionRejected === undefined || typeof value.actionRejected === 'boolean')) return value;
  } catch { /* Do not discard an unreadable pending upload. */ }
  return 'unrecoverable';
}

async function savePhoto(photo: Photo): Promise<SavedIntake> {
  try {
    const storageKey = Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('');
    await putPhoto(storageKey, photo.file);
    return { id: photo.id, name: photo.file.name, type: photo.file.type, storageKey };
  } catch { throw new PhotoError('photo.storageSaveError'); }
}

async function restorePhoto(photo: SavedIntake): Promise<File> {
  try {
    if (photo.storageKey) return new File([await getPhoto(photo.storageKey)], photo.name, { type: photo.type });
    const encoded = photo.data?.split(',')[1];
    if (!encoded) throw new Error();
    const bytes = Uint8Array.from(atob(encoded), (char) => char.charCodeAt(0));
    return new File([bytes], photo.name, { type: photo.type });
  } catch { throw new PhotoError('photo.storageReadError'); }
}

export function readPendingStart(): PendingStart | 'unrecoverable' | null {
  const saved = localStorage.getItem(START_PENDING);
  if (saved === null) return null;
  try {
    const request = JSON.parse(saved);
    if (Number.isSafeInteger(request.deviceTypeId) && request.deviceTypeId > 0 &&
        typeof request.deviceIdentifier === 'string' && request.deviceIdentifier.trim() &&
        typeof request.idempotencyToken === 'string' && /^[a-zA-Z0-9._~-]{1,128}$/.test(request.idempotencyToken) &&
        (request.intakePhotos === undefined || (Array.isArray(request.intakePhotos) && request.intakePhotos.every((photo: SavedIntake) =>
          photo && typeof photo.id === 'string' && typeof photo.name === 'string' && typeof photo.type === 'string' && (typeof photo.data === 'string' || typeof photo.storageKey === 'string')))) &&
        (request.intakeStaged === undefined || typeof request.intakeStaged === 'boolean')) return request;
  } catch { /* Older pending markers do not contain a recoverable request. */ }
  return 'unrecoverable';
}

type Rule = { ruleId: string; type: string; displayName: string; instructions?: string | null; hazardousAnswer?: string | null };
type Section = { occurrenceId: string; displayName: string; rules: Rule[] };

const instructionStatuses = ['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'COMPLETED', 'SCRAPPED', 'FAILED', 'TERMINATED'] as const;
function hasInstruction(status: string): status is typeof instructionStatuses[number] {
  return (instructionStatuses as readonly string[]).includes(status);
}

function currentRule(state: WorkflowJobState, snapshot: WorkflowPayload | null): { section: Section; rule: Rule } | null {
  try {
    if (!snapshot || !state.cursor) return null;
    const section = snapshot.sections.find((item: Section) => item.occurrenceId === state.cursor?.occurrenceId);
    if (!section || !Array.isArray(section.rules)) return null;
    const rule = section.rules.find((item: Rule) => item.ruleId === state.cursor?.ruleId);
    if (!rule || typeof rule.displayName !== 'string' || typeof section.displayName !== 'string') return null;
    return { section, rule };
  } catch {
    return null;
  }
}


function canGoBack(state: WorkflowJobState, snapshot: WorkflowPayload | null): boolean {
  try {
    if (!snapshot || ![1, 2, 3].includes(snapshot.formatVersion) || !Array.isArray(snapshot.sections) ||
        typeof state.cursor?.occurrenceId !== 'string' || !state.cursor.occurrenceId.trim() ||
        typeof state.cursor.ruleId !== 'string' || !state.cursor.ruleId.trim()) return false;
    const occurrences = new Set<string>();
    let index = 0;
    let currentIndex = -1;
    for (const section of snapshot.sections) {
      if (!section || typeof section.occurrenceId !== 'string' || !section.occurrenceId.trim() ||
          occurrences.has(section.occurrenceId) || !Array.isArray(section.rules)) return false;
      occurrences.add(section.occurrenceId);
      const rules = new Set<string>();
      for (const rule of section.rules) {
        if (!rule || typeof rule.ruleId !== 'string' || !rule.ruleId.trim() || rules.has(rule.ruleId)) return false;
        rules.add(rule.ruleId);
        if (section.occurrenceId === state.cursor.occurrenceId && rule.ruleId === state.cursor.ruleId) currentIndex = index;
        index++;
      }
    }
    return currentIndex > 0;
  } catch {
    return false;
  }
}

export default function WorkflowPage() {
  const { t } = useTranslation();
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
  const { user } = useAuth();
  const { jobId: routeJobId } = useParams();
  const jobId = parseJobId(routeJobId);
  const navigate = useNavigate();
  const [state, setState] = useState<WorkflowJobState | null>(null);
  const identity = JSON.stringify([user?.managedId, user?.organization?.managedId]);
  const cache = useRef<{ identity: string; values: Map<number, WorkflowPayload> }>({ identity, values: new Map() });
  if (cache.current.identity !== identity) cache.current = { identity, values: new Map() };
  const [payloadResult, setPayloadResult] = useState<{ identity: string; id: number; payload?: WorkflowPayload; error?: boolean } | null>(null);
  const [payloadRetry, setPayloadRetry] = useState(0);
  const payloadId = state && state.jobId === jobId ? state.configurationPayloadId : undefined;
  const payload = payloadResult?.identity === identity && payloadResult.id === payloadId ? payloadResult.payload ?? null : null;
  useEffect(() => {
    if (payloadId === undefined) return;
    let active = true;
    const store = cache.current;
    const saved = store.values.get(payloadId);
    if (saved) setPayloadResult({ identity, id: payloadId, payload: saved });
    else {
      setPayloadResult(null);
      void workflowService.payload(payloadId).then((value) => {
        if (active && cache.current === store) { store.values.set(payloadId, value); setPayloadResult({ identity, id: payloadId, payload: value }); }
      }).catch(() => { if (active && cache.current === store) setPayloadResult({ identity, id: payloadId, error: true }); });
    }
    return () => { active = false; };
  }, [identity, payloadId, payloadRetry]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [deviceTypeId, setDeviceTypeId] = useState('');
  const [deviceIdentifier, setDeviceIdentifier] = useState('');
  const [intakePhotos, setIntakePhotos] = useState<Photo[]>([]);
  const [search, setSearch] = useState('');
  const [deviceTypes, setDeviceTypes] = useState<DeviceType[]>([]);
  const [searchError, setSearchError] = useState('');
  const [resumeId, setResumeId] = useState('');
  const [answer, setAnswer] = useState<string>('');
  const [preview, setPreview] = useState<{ key: string; status: 'ready' | 'error'; final: boolean } | null>(null);
  const [previewRetry, setPreviewRetry] = useState(0);
  const [decision, setDecision] = useState<WorkflowReviewRequest['decision']>('RESUME');
  const [repairDecision, setRepairDecision] = useState<WorkflowRepairRequest['decision']>('COMPLETE');
  const [justification, setJustification] = useState('');
  const [terminationJustification, setTerminationJustification] = useState('');
  const [defectPhotos, setDefectPhotos] = useState<Photo[]>([]);
  const [finalPhotos, setFinalPhotos] = useState<Photo[]>([]);
  const [blocked, setBlocked] = useState(false);
  const [pendingStart, setPendingStart] = useState(readPendingStart);
  const [pendingJob, setPendingJob] = useState<PendingJob | 'unrecoverable' | null>(() => jobId ? readPendingJob(jobId) : null);
  const [pendingResolution, setPendingResolution] = useState(() => !!jobId && localStorage.getItem(resolutionKey(jobId)) !== null);
  const [pendingCorrection, setPendingCorrection] = useState(() => !!jobId && localStorage.getItem(correctionKey(jobId)) !== null);
  const [investigatedPending, setInvestigatedPending] = useState<string | null>(null);
  const [availability, setAvailability] = useState<{ id: string; status: 'pending' | 'available' | 'unavailable' | 'error' } | null>(null);
  const [availabilityRetry, setAvailabilityRetry] = useState(0);
  const [technicians, setTechnicians] = useState<{ jobId: number; status: 'loading' | 'loaded' | 'error'; names: string[] } | null>(null);
  const flight = useRef(false);
  const loadGeneration = useRef(0);
  const previewRule = state && state.lifecycle === 'IN_PROGRESS' ? currentRule(state, payload) : null;
  const hazardous = previewRule?.rule.type === 'SAFETY_GATE' && answer === previewRule.rule.hazardousAnswer;
  const previewResult = previewRule?.rule.type === 'SAFETY_GATE' ? (hazardous ? 'FAIL' : 'PASS') : answer;
  const previewKey = state && state.jobId === jobId && state.cursor && answer && previewRule && !hazardous && ['PASS', 'FAIL'].includes(previewResult)
    ? JSON.stringify([state.jobId, state.revision, state.cursor.occurrenceId, state.cursor.ruleId, previewResult]) : '';
  useEffect(() => {
    if (!previewKey) return;
    let active = true;
    const [id, revision, occurrenceId, ruleId, result] = JSON.parse(previewKey);
    void workflowService.previewAnswer(id, { revision, cursor: { occurrenceId, ruleId }, answer: result }).then((value) => {
      if (active) setPreview({ key: previewKey, status: 'ready', final: value.disposition === 'COMPLETED' || value.disposition === 'SCRAPPED' });
    }).catch(() => { if (active) setPreview({ key: previewKey, status: 'error', final: false }); });
    return () => { active = false; };
  }, [previewKey, previewRetry]);
  const activePreview = preview?.key === previewKey && previewKey ? preview : null;
  const uncertainKey = `restricted-workflow-uncertain:${jobId}`;
  const load = useCallback(async () => {
    if (!jobId) return;
    const generation = ++loadGeneration.current;
    setBusy(true);
    try {
      const next = await workflowService.get(jobId);
      if (generation !== loadGeneration.current) return;
      const saved = sessionStorage.getItem(uncertainKey);
      const uncertain = saved !== null && next.revision <= Number(saved);
      if (!uncertain) sessionStorage.removeItem(uncertainKey);
      setState(next); setAnswer(''); setBlocked(uncertain);
      if (uncertain) setError(t('workflow.uncertain'));
    }
    catch (e) { if (generation === loadGeneration.current) { setState(null); setError(errorText(e)); setBlocked(true); } }
    finally { if (generation === loadGeneration.current) setBusy(false); }
  }, [jobId, uncertainKey, t, errorText]);
  useEffect(() => { void load(); return () => { loadGeneration.current++; }; }, [load, identity]);
  useEffect(() => { setPendingJob(jobId ? readPendingJob(jobId) : null); }, [jobId]);
  useEffect(() => {
    const sync = (event: StorageEvent) => { if (jobId && (event.key === jobPendingKey(jobId) || event.key === null)) setPendingJob(readPendingJob(jobId)); };
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, [jobId]);

  const urgent = state?.jobId === jobId && state?.lifecycle === 'ESCALATED' && state.escalationPriority === 'URGENT';
  useEffect(() => {
    if (!jobId || !urgent) { setTechnicians(null); return; }
    let active = true;
    setTechnicians({ jobId, status: 'loading', names: [] });
    void workflowService.getTechnicians(jobId).then((people) => {
      if (active) setTechnicians({ jobId, status: 'loaded', names: people.map((person) => person.displayName) });
    }).catch(() => {
      if (active) setTechnicians({ jobId, status: 'error', names: [] });
    });
    return () => { active = false; };
  }, [jobId, urgent]);

  useEffect(() => {
    if (jobId || !deviceTypeId || pendingStart) return;
    let active = true;
    setAvailability({ id: deviceTypeId, status: 'pending' });
    void workflowService.availability(Number(deviceTypeId)).then((result) => {
      if (active) setAvailability({ id: deviceTypeId, status: result.available ? 'available' : 'unavailable' });
    }).catch(() => {
      if (active) setAvailability({ id: deviceTypeId, status: 'error' });
    });
    return () => { active = false; };
  }, [deviceTypeId, jobId, pendingStart, availabilityRetry]);

  useEffect(() => {
    const sync = (event: StorageEvent) => { if (event.key === START_PENDING || event.key === null) setPendingStart(readPendingStart()); };
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, []);

  const start = async () => {
    if (flight.current) return;
    flight.current = true; setBusy(true); setError('');
    try {
      if (!navigator.locks || !crypto.randomUUID) throw new PhotoError('photo.startUnsupported');
      await navigator.locks.request(START_PENDING, { ifAvailable: true }, async (lock) => {
        if (!lock) { setError(t('photo.startBusy')); return; }
        let request = readPendingStart();
        setPendingStart(request);
        if (request === 'unrecoverable') { setError(t('photo.startUnreadable')); return; }
        const fresh = request === null;
        if (!request) {
          if (!deviceTypes.some((type) => String(type.id) === deviceTypeId) || !deviceIdentifier.trim() || availability?.id !== deviceTypeId || availability.status !== 'available') return;
          const photos = await Promise.all(intakePhotos.map(savePhoto));
          request = { deviceTypeId: Number(deviceTypeId), deviceIdentifier: deviceIdentifier.trim(), idempotencyToken: crypto.randomUUID(),
            ...(photos.length ? { intakePhotos: photos } : {}) };
          localStorage.setItem(START_PENDING, JSON.stringify(request));
          setPendingStart(request);
        }
        if (request.intakePhotos?.length && !request.intakeStaged) {
          try {
            for (const photo of request.intakePhotos) await workflowService.stageIntake(photo.id, request.idempotencyToken, await restorePhoto(photo));
            request = { ...request, intakeStaged: true };
            localStorage.setItem(START_PENDING, JSON.stringify(request));
            setPendingStart(request);
          } catch (e) { setError(errorText(e)); return; }
        }
        try {
          const { intakePhotos: photos, intakeStaged: _staged, ...startRequest } = request;
          const result = await workflowService.start({ ...startRequest, ...(photos?.length ? { intakeEvidenceIds: photos.map((photo) => photo.id) as unknown as Set<string> } : {}) });
          localStorage.removeItem(START_PENDING);
          setPendingStart(null);
          for (const photo of photos ?? []) if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
          navigate(`/workflow-jobs/${result.jobId}`);
        } catch (e) {
          const status = axios.isAxiosError(e) ? e.response?.status : undefined;
          if (fresh && status && [400, 403, 404, 422].includes(status)) {
            localStorage.removeItem(START_PENDING);
            setPendingStart(null);
          }
          setError(status === 409 ? t('photo.startConflict') : errorText(e));
        }
      });
    } catch (e) {
      setError(e instanceof PhotoError ? t(e.key) : t('photo.startStorageError'));
    }
    finally { flight.current = false; setBusy(false); }
  };

  const runPendingJob = async (initial: PendingJob, fresh = false) => {
    if (!navigator.locks) throw new PhotoError('photo.uploadLockRequired');
    await navigator.locks.request(jobPendingKey(initial.jobId), { ifAvailable: true }, async (lock) => {
      if (!lock) throw new PhotoError('photo.uploadBusy');
      let pending = readPendingJob(initial.jobId);
      if (fresh) {
        if (pending) throw new PhotoError('photo.uploadExists');
        localStorage.setItem(jobPendingKey(initial.jobId), JSON.stringify(initial));
        pending = initial; setPendingJob(initial);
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
      try { next = action.kind === 'answer'
        ? await workflowService.answer(pending.jobId, { revision: pending.revision, cursor: action.cursor, answer: action.answer,
          ...(pending.photos.some((p) => p.context === 'DEFECT') ? { defectEvidenceIds: ids('DEFECT') } : {}),
          ...(pending.photos.some((p) => p.context === 'FINAL') ? { finalEvidenceIds: ids('FINAL') } : {}) })
        : action.kind === 'repair'
          ? await workflowService.repair(pending.jobId, { revision: pending.revision, decision: action.decision, justification: action.justification, finalEvidenceIds: ids('FINAL') })
          : await workflowService.review(pending.jobId, { revision: pending.revision, decision: action.decision, justification: action.justification, finalEvidenceIds: ids('FINAL') });
      } catch (e) {
        const status = axios.isAxiosError(e) ? e.response?.status : undefined;
        if (status && [400, 403, 404, 409, 422].includes(status)) { pending.actionRejected = true; persist(); }
        throw e;
      }
      localStorage.removeItem(jobPendingKey(initial.jobId));
      for (const photo of pending.photos) if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
      setPendingJob(null); setState(next); setAnswer(''); setDefectPhotos([]); setFinalPhotos([]); setJustification('');
    });
  };

  const retryJob = async () => {
    if (!pendingJob || pendingJob === 'unrecoverable' || pendingJob.actionStarted || flight.current || busy) return;
    flight.current = true; setBusy(true); setError('');
    try { await runPendingJob(pendingJob); }
    catch (e) { setError(errorText(e)); setPendingJob(readPendingJob(pendingJob.jobId)); }
    finally { flight.current = false; setBusy(false); }
  };

  const recoverJob = async (mode: 'abandon' | 'investigate' | 'acknowledge') => {
    if (!jobId || flight.current || busy) return;
    flight.current = true; setBusy(true); setError('');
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
        setState(next); setBlocked(stillUncertain); setAnswer(''); setDefectPhotos([]); setFinalPhotos([]); setJustification('');
        if (stillUncertain) setError(t('workflow.uncertain'));
        if (mode === 'investigate') { setInvestigatedPending(raw); return; }
        localStorage.removeItem(jobPendingKey(jobId));
        setPendingJob(null); setInvestigatedPending(null);
        for (const photo of pending.photos) if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
      });
    } catch (e) { setInvestigatedPending(null); setError(errorText(e)); }
    finally { flight.current = false; setBusy(false); }
  };

  const submit = async () => {
    if (state?.lifecycle !== 'IN_PROGRESS' || !state.cursor || !answer || flight.current || blocked || busy || pendingJob || readPendingJob(state.jobId)) return;
    const current = currentRule(state, payload);
    if (!current) return;
    const result = current.rule.type === 'SAFETY_GATE' ? (answer === current.rule.hazardousAnswer ? 'FAIL' : 'PASS') : answer;
    if (result !== 'PASS' && result !== 'FAIL') return;
    flight.current = true; setBusy(true); setError('');
    try {
      const photos = [
        ...(current.rule.type === 'INSPECTION_POINT' && result === 'FAIL' ? defectPhotos.map((photo) => ({ photo, context: 'DEFECT' as const })) : []),
        ...(activePreview?.final && !hazardous ? finalPhotos.map((photo) => ({ photo, context: 'FINAL' as const })) : []),
      ];
      if (photos.length) {
        const saved: PendingJob = { jobId: state.jobId, revision: state.revision, photos: await Promise.all(photos.map(async ({ photo, context }) => ({ ...await savePhoto(photo), context }))), action: { kind: 'answer', cursor: state.cursor, answer: result } };
        await runPendingJob(saved, true); return;
      }
      setState(await workflowService.answer(state.jobId, { revision: state.revision, cursor: state.cursor, answer: result }));
      setAnswer(''); setDefectPhotos([]); setFinalPhotos([]);
    }
    catch (e) {
      if (readPendingJob(state.jobId)) { setPendingJob(readPendingJob(state.jobId)); setError(errorText(e)); return; }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
    }
    finally { flight.current = false; setBusy(false); }
  };
  const command = async (value: WorkflowCommand['command']) => {
    const technician = user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) ?? false;
    const operator = user?.roles.some((role) => ['operator', 'technician', 'supervisor', 'administrator'].includes(role)) ?? false;
    const eligible = state && (value === 'UNDO' ? technician && ['COMPLETED', 'SCRAPPED'].includes(state.lifecycle)
      : value === 'TERMINATE' ? !!terminationJustification.trim() && (technician && ['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE'].includes(state.lifecycle) || operator && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle))
        : value === 'RESUME' ? operator && ['ON_HOLD', 'REPAIRED'].includes(state.lifecycle) : state.lifecycle === 'IN_PROGRESS');
    if (!state || state.jobId !== jobId || pendingJob || pendingResolution || pendingCorrection || readPendingJob(state.jobId) || !eligible || !state.cursor?.occurrenceId || !state.cursor.ruleId || (value === 'GO_BACK' && !canGoBack(state, payload)) || flight.current || blocked || busy) return;
    flight.current = true; setBusy(true); setError('');
    try { setState(await workflowService.command(state.jobId, { revision: state.revision, cursor: state.cursor, command: value, ...(value === 'TERMINATE' ? { justification: terminationJustification.trim() } : {}) })); setAnswer(''); setTerminationJustification(''); }
    catch (e) {
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
      if (status === 409 && (value === 'TERMINATE' || value === 'UNDO')) await load();
    }
    finally { flight.current = false; setBusy(false); }
  };
  const review = async () => {
    if (!state || pendingJob || readPendingJob(state.jobId) || state.lifecycle !== 'ESCALATED' || !justification.trim() || flight.current || blocked || busy ||
        !user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role))) return;
    flight.current = true; setBusy(true); setError('');
    try {
      if ((decision === 'SCRAP_DEVICE' || decision === 'TERMINATE') && finalPhotos.length) {
        const saved: PendingJob = { jobId: state.jobId, revision: state.revision, photos: await Promise.all(finalPhotos.map(async (photo) => ({ ...await savePhoto(photo), context: 'FINAL' as const }))), action: { kind: 'review', decision, justification: justification.trim() } };
        await runPendingJob(saved, true); return;
      }
      let revision = state.revision;
      const ids: string[] = [];
      if (decision === 'SCRAP_DEVICE' || decision === 'TERMINATE') {
        for (const photo of finalPhotos) {
          photo.revision ??= revision;
          const staged = await workflowService.stageJobEvidence(state.jobId, photo.id, photo.revision, 'FINAL', photo.file);
          if (staged.revision == null) throw new PhotoError('photo.missingRevision');
          revision = staged.revision;
          ids.push(photo.id);
        }
      }
      setState(await workflowService.review(state.jobId, { revision, decision, justification: justification.trim(), ...(ids.length ? { finalEvidenceIds: ids as unknown as Set<string> } : {}) }));
      setJustification('');
      setFinalPhotos([]);
    } catch (e) {
      if (readPendingJob(state.jobId)) { setPendingJob(readPendingJob(state.jobId)); setError(errorText(e)); return; }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
      if (status === 409) await load();
    } finally { flight.current = false; setBusy(false); }
  };
  const repair = async () => {
    if (!state || state.jobId !== jobId || pendingJob || pendingResolution || pendingCorrection || readPendingJob(state.jobId) || state.lifecycle !== 'IN_REPAIR' || !justification.trim() || flight.current || blocked || busy ||
        !user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role))) return;
    flight.current = true; setBusy(true); setError('');
    try {
      if (repairDecision === 'SCRAP_DEVICE' && finalPhotos.length) {
        const saved: PendingJob = { jobId: state.jobId, revision: state.revision, photos: await Promise.all(finalPhotos.map(async (photo) => ({ ...await savePhoto(photo), context: 'FINAL' as const }))), action: { kind: 'repair', decision: 'SCRAP_DEVICE', justification: justification.trim() } };
        await runPendingJob(saved, true); return;
      }
      setState(await workflowService.repair(state.jobId, { revision: state.revision, decision: repairDecision, justification: justification.trim() }));
      setJustification(''); setFinalPhotos([]);
    } catch (e) {
      if (readPendingJob(state.jobId)) { setPendingJob(readPendingJob(state.jobId)); setError(errorText(e)); return; }
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
      if (status === 409) await load();
    } finally { flight.current = false; setBusy(false); }
  };
  const current = state && state.lifecycle === 'IN_PROGRESS' ? currentRule(state, payload) : null;
  const canHandover = user?.roles.some((role) => ['operator', 'technician', 'supervisor', 'administrator'].includes(role)) ?? false;
  const canReview = user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) ?? false;
  const supported = current && ['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'].includes(current.rule.type) &&
    (current.rule.type !== 'SAFETY_GATE' || ['YES', 'NO'].includes(current.rule.hazardousAnswer ?? ''));
  const labels = current?.rule.type === 'SAFETY_GATE' ? [['YES', 'Yes'], ['NO', 'No']] :
    current?.rule.type === 'APPROVED_ACTION' ? [['PASS', t('workflow.issueCorrected')], ['FAIL', t('workflow.issueNotCorrected')]] :
      [['PASS', t('workflow.noDefectFound')], ['FAIL', t('workflow.defectFound')]];

  return <div className="mx-auto w-full max-w-3xl p-6 space-y-4">
    <Link to="/">Back to jobs</Link>
    <h1 className="text-2xl font-bold">Workflow</h1>
    {error && <p role="alert">{error}</p>}
    {routeJobId !== undefined && jobId === undefined ? <p role="alert">Invalid job ID.</p> : !jobId ? <section className="space-y-4">
      <label>Search device types <input disabled={!!pendingStart} value={search} onChange={(e) => setSearch(e.target.value)} /></label>{' '}
      <button type="button" disabled={busy || !!pendingStart} onClick={() => {
        setDeviceTypeId(''); setAvailability(null); setSearchError(''); setBusy(true);
        void deviceTypesService.searchDeviceTypes(search.trim()).then(setDeviceTypes).catch(() => {
          setDeviceTypes([]); setSearchError('Device type search is unavailable. Try again when connected.');
        }).finally(() => setBusy(false));
      }}>Search</button>{' '}
      {searchError && <p role="alert">{searchError}</p>}
      <label>Device type <select disabled={busy || !!pendingStart} value={deviceTypeId} onChange={(e) => { setAvailability(null); setDeviceTypeId(e.target.value); }}>
        <option value="">Select device type...</option>
        {deviceTypes.filter((type) => Number.isSafeInteger(type.id) && type.id! > 0).map((type) => <option key={type.id} value={type.id}>{type.displayName || `Device type ${type.id}`}</option>)}
      </select></label>{' '}
      {!pendingStart && deviceTypeId && availability?.id === deviceTypeId && <>
        {availability.status === 'pending' && <p role="status">Checking workflow availability…</p>}
        {availability.status === 'unavailable' && <p role="status">No workflow is available for this device type.</p>}
        {availability.status === 'error' && <p role="alert">Could not check workflow availability. Check your connection and try again.</p>}
        {(availability.status === 'error' || availability.status === 'unavailable') && <button type="button" onClick={() => { setAvailability({ id: deviceTypeId, status: 'pending' }); setAvailabilityRetry((value) => value + 1); }}>Retry availability</button>}
      </>}
      <label>Device identifier <input disabled={!!pendingStart} value={deviceIdentifier} onChange={(e) => setDeviceIdentifier(e.target.value)} /></label>{' '}
      <PhotoCapture label={t('photoIntake')} photos={intakePhotos} onChange={setIntakePhotos} disabled={busy || !!pendingStart} />
      {pendingStart === 'unrecoverable' ? <p role="alert">{t('photo.startUnreadable')}</p> : pendingStart && <p>{t('photo.startPending', { device: pendingStart.deviceIdentifier, type: pendingStart.deviceTypeId })}</p>}
      <button type="button" disabled={busy || pendingStart === 'unrecoverable' || (!pendingStart && (!deviceIdentifier.trim() || !deviceTypes.some((type) => String(type.id) === deviceTypeId) || availability?.id !== deviceTypeId || availability.status !== 'available'))} onClick={() => void start()}>{pendingStart && pendingStart !== 'unrecoverable' ? t('photo.retryStart') : 'Start workflow'}</button>
      <div><label>Resume job ID <input value={resumeId} onChange={(e) => setResumeId(e.target.value)} /></label>{' '}
        <button type="button" disabled={parseJobId(resumeId) === undefined} onClick={() => navigate(`/workflow-jobs/${parseJobId(resumeId)}`)}>Open workflow</button></div>
    </section> : <section className="space-y-4">
      <p>Job {jobId}</p>
      {pendingJob && <div role="status"><p>{t(pendingJob === 'unrecoverable' ? 'photo.uploadUnreadable' : pendingJob.actionRejected ? 'photo.actionRejected' : pendingJob.actionStarted ? 'photo.actionUncertain' : 'photo.uploadPending')}</p>
        {pendingJob !== 'unrecoverable' && !pendingJob.actionStarted && <button type="button" disabled={busy} onClick={() => void retryJob()}>{t('photo.retryUpload')}</button>}
        {pendingJob !== 'unrecoverable' && (!pendingJob.actionStarted || pendingJob.actionRejected) && <button type="button" disabled={busy} onClick={() => void recoverJob('abandon')}>{t('photo.abandon')}</button>}
        {pendingJob !== 'unrecoverable' && pendingJob.actionStarted && !pendingJob.actionRejected && <><button type="button" disabled={busy} onClick={() => void recoverJob('investigate')}>{t('photo.investigate')}</button>{investigatedPending && <button type="button" disabled={busy} onClick={() => void recoverJob('acknowledge')}>{t('photo.acknowledge')}</button>}</>}</div>}
      {busy && <p role="status">Loading…</p>}
      {state && state.jobId === jobId && <><EvidenceRequirements state={state} disabled={busy || blocked || !!pendingJob || pendingCorrection} onState={setState} onPending={setPendingResolution} onReload={() => void load()} />
        <EvidenceLinks jobId={state.jobId} revision={state.revision} disabled={busy || blocked || !!pendingJob || pendingResolution} onPending={setPendingCorrection} onState={setState} onReload={load} />
        <fieldset disabled={!!pendingJob || pendingResolution || pendingCorrection}><p>Status: {state.lifecycle}</p>
        {state.lifecycle !== 'IN_PROGRESS' && state.lifecycle !== 'ON_HOLD' && <p role="status">Workflow stopped: {state.lifecycle}.</p>}
        {hasInstruction(state.lifecycle) && <p>{!['REPAIRED', 'FAILED', 'TERMINATED'].includes(state.lifecycle) && state.statusInstruction?.trim() ? state.statusInstruction : t(`workflowPresentation.statusInstruction.${state.lifecycle}`)}</p>}
        {state.lifecycle === 'ESCALATED' && state.safetyEscalationPriority && <p>{t('workflow.safetyPriority')}: {t(`workflow.priority.${state.safetyEscalationPriority}`)}</p>}
        {state.lifecycle === 'ESCALATED' && state.escalationPriority && <><p>{t('workflow.escalationPriority')}: {t(`workflow.priority.${state.escalationPriority}`)}</p>
          <p>{t(state.escalationPriority === 'URGENT' ? 'workflow.urgentGuidance' : 'workflow.reviewGuidance')}</p></>}
        {state.lifecycle === 'ESCALATED' && user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) && <div>
          <label>Review decision <select value={decision} onChange={(e) => setDecision(e.target.value as WorkflowReviewRequest['decision'])}>
            <option value="RESUME">Resume</option><option value="REPAIR">Repair</option><option value="SCRAP_DEVICE">Scrap device</option><option value="TERMINATE">Terminate</option>
          </select></label>{' '}
          <label>Justification <textarea value={justification} onChange={(e) => setJustification(e.target.value)} /></label>{' '}
          {['SCRAP_DEVICE', 'TERMINATE'].includes(decision) && <PhotoCapture label={t('photo.final')} photos={finalPhotos} onChange={setFinalPhotos} disabled={busy || blocked} />}
          <button type="button" disabled={busy || blocked || !justification.trim()} onClick={() => void review()}>Apply review decision</button>
        </div>}
        {state.lifecycle === 'IN_REPAIR' && canReview && <div>
          <label>{t('repair.decision')} <select value={repairDecision} onChange={(e) => { setRepairDecision(e.target.value as WorkflowRepairRequest['decision']); setFinalPhotos([]); }}>
            <option value="COMPLETE">{t('repair.complete')}</option><option value="CANCEL">{t('repair.cancel')}</option><option value="SCRAP_DEVICE">{t('repair.scrap')}</option>
          </select></label>{' '}
          <label>{t('repair.justification')} <textarea value={justification} onChange={(e) => setJustification(e.target.value)} /></label>{' '}
          {repairDecision === 'SCRAP_DEVICE' && <PhotoCapture label={t('photo.final')} photos={finalPhotos} onChange={setFinalPhotos} disabled={busy || blocked} />}
          <button type="button" disabled={busy || blocked || !justification.trim()} onClick={() => void repair()}>{t('repair.apply')}</button>
        </div>}
        {state.history.some((event) => event.repair) && <div><h2>{t('repair.history')}</h2><ul>{state.history.map((event, index) => event.repair && <li key={index}>{t(`repair.values.${event.repair.decision}`)} — {event.repair.cursor.occurrenceId} / {event.repair.cursor.ruleId} — {event.repair.issuer} / {event.repair.subject}: {event.repair.justification}</li>)}</ul></div>}
        {urgent && <div>
          <p>{t('workflowPresentation.technicians')}</p>
          {(!technicians || technicians.jobId !== jobId || technicians.status === 'loading') && <p role="status">{t('workflowPresentation.techniciansLoading')}</p>}
          {technicians?.jobId === jobId && technicians.status === 'error' && <p role="alert">{t('workflowPresentation.techniciansError')}</p>}
          {technicians?.jobId === jobId && technicians.status === 'loaded' && (technicians.names.length ? <ul>{technicians.names.map((name, index) => <li key={index}>{name}</li>)}</ul> : <p>{t('workflowPresentation.techniciansEmpty')}</p>)}
        </div>}
        {payloadId !== undefined && !payload && (payloadResult?.identity === identity && payloadResult.id === payloadId && payloadResult.error ? <p role="alert">Could not load workflow configuration. <button type="button" onClick={() => setPayloadRetry((value) => value + 1)}>Retry configuration</button></p> : <p role="status">Loading workflow configuration…</p>)}
        {state.lifecycle === 'IN_PROGRESS' && payload && !supported && <p role="alert">Unsupported or invalid pinned workflow rule; answering is unavailable.</p>}
        {supported && current && <><h2>{current.section.displayName}</h2><h3>{current.rule.displayName}</h3><p>{current.rule.instructions}</p>
          <fieldset disabled={busy || blocked}><legend>Answer</legend>{labels.map(([value, label]) => <label key={value}><input type="radio" name="answer" checked={answer === value} onChange={() => { setAnswer(value); setFinalPhotos([]); }} /> {label} </label>)}</fieldset>
          {current.rule.type === 'INSPECTION_POINT' && answer === 'FAIL' && <PhotoCapture label={t('photo.defect')} photos={defectPhotos} onChange={setDefectPhotos} disabled={busy || blocked} />}
          {previewKey && !activePreview && <p role="status">{t('photo.previewLoading')}</p>}
          {activePreview?.status === 'error' && <p role="alert">{t('photo.previewError')} <button type="button" onClick={() => { setPreview(null); setPreviewRetry((value) => value + 1); }}>{t('photo.previewRetry')}</button></p>}
          {activePreview?.final && !hazardous && <PhotoCapture label={t('photo.final')} photos={finalPhotos} onChange={setFinalPhotos} disabled={busy || blocked} />}
          <button type="button" disabled={busy || blocked || !answer} onClick={() => void submit()}>Submit</button>
        </>}
        {state.lifecycle === 'IN_PROGRESS' && <div>
          <button type="button" disabled={busy || blocked || !canGoBack(state, payload)} onClick={() => void command('GO_BACK')}>{t('goBack')}</button>{' '}
          <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('HELP')}>{t('workflow.requestHelp')}</button>{' '}
          <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('TECH_REVIEW')}>{t('workflow.requestReview')}</button>
        </div>}
        {canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle) && <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command(state.lifecycle === 'IN_PROGRESS' ? 'HOLD' : 'RESUME')}>{t(state.lifecycle === 'IN_PROGRESS' ? 'workflow.hold' : 'workflow.resume')}</button>}
        {canReview && ['COMPLETED', 'SCRAPPED'].includes(state.lifecycle) && <div><p>{t('lifecycleActions.undoInstruction')}</p><button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('UNDO')}>{t('lifecycleActions.undo')}</button></div>}
        {((canReview && ['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE'].includes(state.lifecycle)) || (canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle))) && <div>
          <label>{t('lifecycleActions.terminationJustification')} <textarea value={terminationJustification} onChange={(e) => setTerminationJustification(e.target.value)} /></label>{' '}
          <button type="button" disabled={busy || blocked || !terminationJustification.trim() || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('TERMINATE')}>{t('lifecycleActions.terminate')}</button>
        </div>}
      </fieldset></>}
      <button type="button" disabled={busy} onClick={() => { setError(''); void load(); }}>Reload workflow</button>
    </section>}
  </div>;
}
