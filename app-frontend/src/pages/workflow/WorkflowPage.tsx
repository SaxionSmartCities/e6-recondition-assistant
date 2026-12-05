import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import axios from 'axios';
import { useTranslation } from 'react-i18next';
import type { DeviceType, WorkflowCommandRequest, WorkflowJobState, WorkflowReviewRequest, WorkflowStartRequest } from '@api/model';
import { workflowService } from '../../services/workflow.service';
import { deviceTypesService } from '../../services/device-types.service';
import { useAuth } from '../../context/useAuth';

export const START_PENDING = 'restricted-workflow-start-pending';

export function readPendingStart(): WorkflowStartRequest | 'unrecoverable' | null {
  const saved = localStorage.getItem(START_PENDING);
  if (saved === null) return null;
  try {
    const request = JSON.parse(saved);
    if (Number.isSafeInteger(request.deviceTypeId) && request.deviceTypeId > 0 &&
        typeof request.deviceIdentifier === 'string' && request.deviceIdentifier.trim() &&
        typeof request.idempotencyToken === 'string' && /^[a-zA-Z0-9._~-]{1,128}$/.test(request.idempotencyToken)) return request;
  } catch { /* Older pending markers do not contain a recoverable request. */ }
  return 'unrecoverable';
}

type Rule = { ruleId: string; type: string; displayName: string; instructions?: string | null; hazardousAnswer?: string | null };
type Section = { occurrenceId: string; displayName: string; rules: Rule[] };

const instructionStatuses = ['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'COMPLETED', 'SCRAPPED', 'FAILED', 'TERMINATED'] as const;
function hasInstruction(status: string): status is typeof instructionStatuses[number] {
  return (instructionStatuses as readonly string[]).includes(status);
}

function currentRule(state: WorkflowJobState): { section: Section; rule: Rule } | null {
  try {
    const snapshot = JSON.parse(state.snapshot);
    if (snapshot.formatVersion !== 1 || !Array.isArray(snapshot.sections) || !state.cursor) return null;
    const section = snapshot.sections.find((item: Section) => item.occurrenceId === state.cursor?.occurrenceId);
    if (!section || !Array.isArray(section.rules)) return null;
    const rule = section.rules.find((item: Rule) => item.ruleId === state.cursor?.ruleId);
    if (!rule || typeof rule.displayName !== 'string' || typeof section.displayName !== 'string') return null;
    return { section, rule };
  } catch {
    return null;
  }
}

function canGoBack(state: WorkflowJobState): boolean {
  try {
    const snapshot = JSON.parse(state.snapshot);
    if (snapshot?.formatVersion !== 1 || !Array.isArray(snapshot.sections) ||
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

function errorText(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status;
    if (status === 409) return 'Stale workflow state. Reload before continuing.';
    if (status === 404) return 'Workflow unavailable: the requested resource was not found.';
    if (status && status >= 400 && status < 500) return `Request rejected (${status}).`;
  }
  return 'Server or network error. The result may be uncertain; reload before continuing.';
}

export default function WorkflowPage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { jobId } = useParams();
  const navigate = useNavigate();
  const [state, setState] = useState<WorkflowJobState | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [deviceTypeId, setDeviceTypeId] = useState('');
  const [deviceIdentifier, setDeviceIdentifier] = useState('');
  const [search, setSearch] = useState('');
  const [deviceTypes, setDeviceTypes] = useState<DeviceType[]>([]);
  const [searchError, setSearchError] = useState('');
  const [resumeId, setResumeId] = useState('');
  const [answer, setAnswer] = useState<string>('');
  const [decision, setDecision] = useState<WorkflowReviewRequest['decision']>('RESUME');
  const [justification, setJustification] = useState('');
  const [blocked, setBlocked] = useState(false);
  const [pendingStart, setPendingStart] = useState(readPendingStart);
  const [availability, setAvailability] = useState<{ id: string; status: 'pending' | 'available' | 'unavailable' | 'error' } | null>(null);
  const [availabilityRetry, setAvailabilityRetry] = useState(0);
  const [technicians, setTechnicians] = useState<{ jobId: string; status: 'loading' | 'loaded' | 'error'; names: string[] } | null>(null);
  const flight = useRef(false);
  const uncertainKey = `restricted-workflow-uncertain:${jobId}`;
  const load = useCallback(async () => {
    if (!jobId) return;
    setBusy(true);
    try {
      const next = await workflowService.get(jobId);
      const saved = sessionStorage.getItem(uncertainKey);
      const uncertain = saved !== null && next.revision <= Number(saved);
      if (!uncertain) sessionStorage.removeItem(uncertainKey);
      setState(next); setAnswer(''); setBlocked(uncertain);
      if (uncertain) setError(t('workflow.uncertain'));
    }
    catch (e) { setState(null); setError(errorText(e)); setBlocked(true); }
    finally { setBusy(false); }
  }, [jobId, uncertainKey, t]);
  useEffect(() => { void load(); }, [load]);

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
      if (!navigator.locks || !crypto.randomUUID) throw new Error('Safe start requires browser lock and secure random support.');
      await navigator.locks.request(START_PENDING, { ifAvailable: true }, async (lock) => {
        if (!lock) { setError('A start is already running in another tab. Try again shortly.'); return; }
        let request = readPendingStart();
        setPendingStart(request);
        if (request === 'unrecoverable') { setError('The previous start has no recoverable request. Check it independently before clearing browser storage.'); return; }
        const fresh = request === null;
        if (!request) {
          if (!deviceTypes.some((type) => String(type.id) === deviceTypeId) || !deviceIdentifier.trim() || availability?.id !== deviceTypeId || availability.status !== 'available') return;
          request = { deviceTypeId: Number(deviceTypeId), deviceIdentifier: deviceIdentifier.trim(), idempotencyToken: crypto.randomUUID() };
          localStorage.setItem(START_PENDING, JSON.stringify(request));
          setPendingStart(request);
        }
        try {
          const result = await workflowService.start(request);
          localStorage.removeItem(START_PENDING);
          setPendingStart(null);
          navigate(`/workflow-jobs/${result.jobId}`);
        } catch (e) {
          const status = axios.isAxiosError(e) ? e.response?.status : undefined;
          if (fresh && status && [400, 403, 404, 422].includes(status)) {
            localStorage.removeItem(START_PENDING);
            setPendingStart(null);
          }
          setError(status === 409 ? 'Start token conflict. The saved request has been retained; investigate before clearing browser storage.' : errorText(e));
        }
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to safely save or coordinate the start request.');
    }
    finally { flight.current = false; setBusy(false); }
  };

  const submit = async () => {
    if (state?.lifecycle !== 'IN_PROGRESS' || !state.cursor || !answer || flight.current || blocked || busy) return;
    const current = currentRule(state);
    if (!current) return;
    const result = current.rule.type === 'SAFETY_GATE' ? (answer === current.rule.hazardousAnswer ? 'FAIL' : 'PASS') : answer;
    if (result !== 'PASS' && result !== 'FAIL') return;
    flight.current = true; setBusy(true); setError('');
    try { setState(await workflowService.answer(state.jobId, { revision: state.revision, cursor: state.cursor, answer: result })); setAnswer(''); }
    catch (e) {
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
    }
    finally { flight.current = false; setBusy(false); }
  };
  const command = async (value: WorkflowCommandRequest['command']) => {
    if (!state || (value === 'RESUME' ? state.lifecycle !== 'ON_HOLD' : state.lifecycle !== 'IN_PROGRESS') || !state.cursor?.occurrenceId || !state.cursor.ruleId || (value === 'GO_BACK' && !canGoBack(state)) || flight.current || blocked || busy) return;
    flight.current = true; setBusy(true); setError('');
    try { setState(await workflowService.command(state.jobId, { revision: state.revision, cursor: state.cursor, command: value })); setAnswer(''); }
    catch (e) {
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
    }
    finally { flight.current = false; setBusy(false); }
  };
  const review = async () => {
    if (!state || state.lifecycle !== 'ESCALATED' || !justification.trim() || flight.current || blocked || busy ||
        !user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role))) return;
    flight.current = true; setBusy(true); setError('');
    try {
      setState(await workflowService.review(state.jobId, { revision: state.revision, decision, justification: justification.trim() }));
      setJustification('');
    } catch (e) {
      const status = axios.isAxiosError(e) ? e.response?.status : undefined;
      if (!status || status >= 500) sessionStorage.setItem(uncertainKey, String(state.revision));
      setError(errorText(e)); setBlocked(true);
      if (status === 409) await load();
    } finally { flight.current = false; setBusy(false); }
  };
  const current = state && state.lifecycle === 'IN_PROGRESS' ? currentRule(state) : null;
  const canHandover = user?.roles.some((role) => ['operator', 'technician', 'supervisor', 'administrator'].includes(role)) ?? false;
  const supported = current && ['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'].includes(current.rule.type) &&
    (current.rule.type !== 'SAFETY_GATE' || ['YES', 'NO'].includes(current.rule.hazardousAnswer ?? ''));
  const labels = current?.rule.type === 'SAFETY_GATE' ? [['YES', 'Yes'], ['NO', 'No']] :
    current?.rule.type === 'APPROVED_ACTION' ? [['PASS', t('workflow.issueCorrected')], ['FAIL', t('workflow.issueNotCorrected')]] :
      [['PASS', t('workflow.noDefectFound')], ['FAIL', t('workflow.defectFound')]];

  return <div className="mx-auto w-full max-w-3xl p-6 space-y-4">
    <Link to="/">Back to jobs</Link>
    <h1 className="text-2xl font-bold">Workflow</h1>
    {error && <p role="alert">{error}</p>}
    {!jobId ? <section className="space-y-4">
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
      {pendingStart === 'unrecoverable' ? <p role="alert">An older start has no saved request. Check it independently before clearing browser storage.</p> : pendingStart && <p>The start result may be unknown. Retry the saved request for device {pendingStart.deviceIdentifier} (type {pendingStart.deviceTypeId}); it will reuse the same token.</p>}
      <button type="button" disabled={busy || pendingStart === 'unrecoverable' || (!pendingStart && (!deviceIdentifier.trim() || !deviceTypes.some((type) => String(type.id) === deviceTypeId) || availability?.id !== deviceTypeId || availability.status !== 'available'))} onClick={() => void start()}>{pendingStart && pendingStart !== 'unrecoverable' ? 'Retry saved start' : 'Start workflow'}</button>
      <div><label>Resume job ID <input value={resumeId} onChange={(e) => setResumeId(e.target.value)} /></label>{' '}
        <button type="button" disabled={!resumeId.trim()} onClick={() => navigate(`/workflow-jobs/${encodeURIComponent(resumeId.trim())}`)}>Open workflow</button></div>
    </section> : <section className="space-y-4">
      <p>Job {jobId}</p>
      {busy && <p role="status">Loading…</p>}
      {state && <><p>Status: {state.lifecycle}</p>
        {state.lifecycle !== 'IN_PROGRESS' && state.lifecycle !== 'ON_HOLD' && <p role="status">Workflow stopped: {state.lifecycle}. {state.lifecycle === 'ESCALATED' && user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) ? 'Review is available below.' : 'No further actions are available here.'}</p>}
        {hasInstruction(state.lifecycle) && <p>{!['REPAIRED', 'FAILED', 'TERMINATED'].includes(state.lifecycle) && state.statusInstruction?.trim() ? state.statusInstruction : t(`workflowPresentation.statusInstruction.${state.lifecycle}`)}</p>}
        {state.lifecycle === 'ESCALATED' && state.safetyEscalationPriority && <p>{t('workflow.safetyPriority')}: {t(`workflow.priority.${state.safetyEscalationPriority}`)}</p>}
        {state.lifecycle === 'ESCALATED' && state.escalationPriority && <><p>{t('workflow.escalationPriority')}: {t(`workflow.priority.${state.escalationPriority}`)}</p>
          <p>{t(state.escalationPriority === 'URGENT' ? 'workflow.urgentGuidance' : 'workflow.reviewGuidance')}</p></>}
        {state.lifecycle === 'ESCALATED' && user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) && <div>
          <label>Review decision <select value={decision} onChange={(e) => setDecision(e.target.value as WorkflowReviewRequest['decision'])}>
            <option value="RESUME">Resume</option><option value="REPAIR">Repair</option><option value="SCRAP_DEVICE">Scrap device</option><option value="TERMINATE">Terminate</option>
          </select></label>{' '}
          <label>Justification <textarea value={justification} onChange={(e) => setJustification(e.target.value)} /></label>{' '}
          <button type="button" disabled={busy || blocked || !justification.trim()} onClick={() => void review()}>Apply review decision</button>
        </div>}
        {urgent && <div>
          <p>{t('workflowPresentation.technicians')}</p>
          {(!technicians || technicians.jobId !== jobId || technicians.status === 'loading') && <p role="status">{t('workflowPresentation.techniciansLoading')}</p>}
          {technicians?.jobId === jobId && technicians.status === 'error' && <p role="alert">{t('workflowPresentation.techniciansError')}</p>}
          {technicians?.jobId === jobId && technicians.status === 'loaded' && (technicians.names.length ? <ul>{technicians.names.map((name, index) => <li key={index}>{name}</li>)}</ul> : <p>{t('workflowPresentation.techniciansEmpty')}</p>)}
        </div>}
        {state.lifecycle === 'IN_PROGRESS' && !supported && <p role="alert">Unsupported or invalid pinned workflow rule; answering is unavailable.</p>}
        {supported && current && <><h2>{current.section.displayName}</h2><h3>{current.rule.displayName}</h3><p>{current.rule.instructions}</p>
          <fieldset disabled={busy || blocked}><legend>Answer</legend>{labels.map(([value, label]) => <label key={value}><input type="radio" name="answer" checked={answer === value} onChange={() => setAnswer(value)} /> {label} </label>)}</fieldset>
          <button type="button" disabled={busy || blocked || !answer} onClick={() => void submit()}>Submit</button>
        </>}
        {state.lifecycle === 'IN_PROGRESS' && <div>
          <button type="button" disabled={busy || blocked || !canGoBack(state)} onClick={() => void command('GO_BACK')}>{t('goBack')}</button>{' '}
          <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('HELP')}>{t('workflow.requestHelp')}</button>{' '}
          <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command('TECH_REVIEW')}>{t('workflow.requestReview')}</button>
        </div>}
        {canHandover && ['IN_PROGRESS', 'ON_HOLD'].includes(state.lifecycle) && <button type="button" disabled={busy || blocked || !state.cursor?.occurrenceId || !state.cursor.ruleId} onClick={() => void command(state.lifecycle === 'ON_HOLD' ? 'RESUME' : 'HOLD')}>{t(state.lifecycle === 'ON_HOLD' ? 'workflow.resume' : 'workflow.hold')}</button>}
      </>}
      <button type="button" disabled={busy} onClick={() => { setError(''); void load(); }}>Reload workflow</button>
    </section>}
  </div>;
}
