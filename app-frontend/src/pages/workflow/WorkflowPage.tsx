import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import type { JobTechnician, StepAction, StepRulePrompt, StepSubmission, UnacceptableResponse } from '@api/model';
import axios from 'axios';
import { jobsService } from '../../services/jobs.service';
import { sectionLabel, statusLabel } from '../../models/job-display';

export default function WorkflowPage() {
  const { jobId = '' } = useParams();
  const [action, setAction] = useState<StepAction | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [answer, setAnswer] = useState<boolean | null>(null);
  const [hazardReported, setHazardReported] = useState(false);
  const [response, setResponse] = useState<UnacceptableResponse | null>(null);
  const [holdReason, setHoldReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [technicians, setTechnicians] = useState<JobTechnician[] | null>(null);
  const [technicianError, setTechnicianError] = useState(false);
  const inFlight = useRef(false);
  const generation = useRef(0);
  const uncertain = useRef<number | null>(null);
  const storageKey = `workflow-uncertain:${jobId}`;

  const rememberUncertain = useCallback((revision: number | null) => {
    uncertain.current = revision;
    try {
      if (revision === null) sessionStorage.removeItem(storageKey);
      else sessionStorage.setItem(storageKey, String(revision));
    } catch {
      // The in-memory guard still applies if browser storage is unavailable.
    }
  }, [storageKey]);

  const load = useCallback(async () => {
    const request = ++generation.current;
    setLoading(true);
    setAction(null);
    try {
      const current = await jobsService.getCurrentAction(jobId);
      if (request !== generation.current) return;
      if (uncertain.current !== null && current.actionRevision > uncertain.current) rememberUncertain(null);
      setAction(current);
      setAnswer(null);
      setHazardReported(false);
      setResponse(null);
    } catch (e) {
      if (request !== generation.current) return;
      setError(`Could not load current action: ${e instanceof Error ? e.message : 'Unknown error'}`);
    } finally {
      if (request === generation.current) setLoading(false);
    }
  }, [jobId, rememberUncertain]);

  useEffect(() => {
    try {
      const saved = sessionStorage.getItem(storageKey);
      uncertain.current = saved !== null && Number.isSafeInteger(Number(saved)) ? Number(saved) : null;
    } catch {
      uncertain.current = null;
    }
    void load();
  }, [load, storageKey]);

  useEffect(() => {
    if (!action || ['IN_PROGRESS', 'COMPLETED', 'SCRAPPED', 'REJECTED'].includes(action.status)) return;
    let active = true;
    let timer: ReturnType<typeof setTimeout>;
    const refresh = async () => {
      const request = generation.current;
      try {
        const current = await jobsService.getCurrentAction(jobId);
        if (active && request === generation.current && !inFlight.current) {
          if (uncertain.current !== null && current.actionRevision > uncertain.current) rememberUncertain(null);
          setAction(current);
        }
      } catch {
        // Keep the stopped action visible and try again later.
      }
      if (active) timer = setTimeout(refresh, 5000);
    };
    timer = setTimeout(refresh, 5000);
    return () => { active = false; clearTimeout(timer); };
  }, [action?.status, action?.actionRevision, jobId, rememberUncertain]);

  const stopped = !!action && !['IN_PROGRESS', 'COMPLETED', 'SCRAPPED', 'REJECTED'].includes(action.status);
  useEffect(() => {
    if (!stopped) return;
    let active = true;
    setTechnicians(null);
    setTechnicianError(false);
    void jobsService.getTechnicians(jobId).then((result) => {
      if (active) setTechnicians(result);
    }).catch(() => {
      if (active) setTechnicianError(true);
    });
    return () => { active = false; };
  }, [jobId, stopped]);

  const submit = async () => {
    if (!action || !canSubmit || inFlight.current || uncertain.current !== null) return;
    const rule = action.rules?.[0];
    const submission: StepSubmission = {
      stepKey: action.stepKey,
      actionRevision: action.actionRevision,
      ...(!hazardReported && rule ? { answers: { [rule.ruleKey]: answer } } : {}),
      ...(hazardReported ? { hazardReported: true } : {}),
      ...(!hazardReported && response && choices.includes(response) ? { unacceptableResponse: response } : {}),
    };
    inFlight.current = true;
    generation.current++;
    rememberUncertain(action.actionRevision);
    setBusy(true);
    setError('');
    try {
      const next = await jobsService.submitStepAction(jobId, crypto.randomUUID(), submission);
      rememberUncertain(null);
      setAction(next);
      setAnswer(null);
      setHazardReported(false);
      setResponse(null);
    } catch (e) {
      const rejected = axios.isAxiosError(e) && [400, 401, 403, 404].includes(e.response?.status ?? 0);
      if (rejected) rememberUncertain(null);
      setError(`Submission ${rejected ? 'rejected' : 'failed or its result is uncertain'}: ${e instanceof Error ? e.message : 'Unknown error'}. Reloading the current action.`);
      await load();
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  };

  const changeHold = async (operation: 'PAUSE' | 'RESUME') => {
    if (!action || inFlight.current || uncertain.current !== null || hazardReported ||
        (operation === 'PAUSE' ? action.status !== 'IN_PROGRESS' : action.status !== 'ON_HOLD')) return;
    inFlight.current = true;
    generation.current++;
    rememberUncertain(action.actionRevision);
    setBusy(true);
    setError('');
    try {
      const next = await jobsService.changeJobHold(jobId, crypto.randomUUID(), {
        operation, actionRevision: action.actionRevision, ...(holdReason.trim() ? { reason: holdReason.trim() } : {}),
      });
      rememberUncertain(null);
      setAction(next);
      setAnswer(null);
      setResponse(null);
      setHoldReason('');
    } catch (e) {
      const rejected = axios.isAxiosError(e) && [400, 401, 403, 404].includes(e.response?.status ?? 0);
      if (rejected) rememberUncertain(null);
      setError(`Hold command ${rejected ? 'rejected' : 'failed or its result is uncertain'}: ${e instanceof Error ? e.message : 'Unknown error'}. Reloading the current action.`);
      await load();
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  };

  const rules = action?.rules ?? [];
  const rule = rules[0] as (StepRulePrompt & { safetyRelated?: boolean }) | undefined;
  const type = rule?.ruleType?.toUpperCase();
  const corrective = action?.stepKey === 'corrective-actions' && rule?.ruleKey === 'corrective-fix-confirm';
  const completed = action?.status === 'COMPLETED' || action?.status === 'SCRAPPED' || action?.status === 'REJECTED';
  const locked = action && !completed && action.status !== 'IN_PROGRESS';
  const unsupported = rules.length > 1 || (rule && !['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'].includes(type ?? ''));
  const unacceptable = (type === 'SAFETY_GATE' && answer === true) || ((type === 'INSPECTION_POINT' || (type === 'APPROVED_ACTION' && !corrective)) && answer === false);
  const choices: UnacceptableResponse[] = unacceptable && !unsupported && !hazardReported && !rule?.safetyRelated && !rule?.lockJobOnUnacceptableOutcome
    ? ['ESCALATE', 'HOLD', 'SCRAP', 'REJECT', ...(type === 'INSPECTION_POINT' && rule?.fixable === true ? ['CORRECT_AND_RETEST' as const] : [])] : [];
  const unsupportedRisk = !hazardReported && ((type === 'SAFETY_GATE' && answer === true) || (type === 'APPROVED_ACTION' && unacceptable)) &&
    !rule?.safetyRelated && !rule?.lockJobOnUnacceptableOutcome && !(response && choices.includes(response));
  const evidenceBlocked = !!action?.photoRequired || (!!unacceptable && rule?.photoRequired === 'ON_UNACCEPTABLE_OUTCOME');
  const canSubmit = action && !locked && !completed && !unsupported && !unsupportedRisk && !evidenceBlocked &&
    uncertain.current === null && (hazardReported || !rule || answer !== null);

  return (
    <div className="mx-auto w-full max-w-3xl p-6 space-y-4">
      <Link to="/">Back to jobs</Link>
      <h1 className="text-2xl font-bold">Job {jobId}</h1>
      {loading && <p role="status">Loading current action…</p>}
      {error && <p role="alert">{error}</p>}
      {!loading && !action && <button type="button" onClick={() => { setError(''); void load(); }}>Reload</button>}
      {!loading && action && <section className="space-y-4 rounded border p-5">
        <p>Current section: {sectionLabel(action)}</p>
        <p>Status: {statusLabel(action.status)}</p>
        <h2 className="text-xl font-semibold">{action.displayName || action.stepKey}</h2>
        <p>{action.instructionText}</p>
        {action.reviewHandoff && <div role="status" className="rounded border-2 border-blue-700 bg-blue-50 p-4 text-slate-900">
          <h3 className="font-bold">Review decision: {statusLabel(action.reviewHandoff.decision)}</h3>
          {action.reviewHandoff.operatorInstructions && <p className="whitespace-pre-wrap">Instructions for operator: {action.reviewHandoff.operatorInstructions}</p>}
        </div>}
        {completed && <p role="status">{action.status === 'COMPLETED' ? 'Completed' : action.status === 'SCRAPPED' ? 'Scrapped' : 'Rejected'}: {action.completionMessage}</p>}
        {locked && <p role="status">Locked or unavailable: {statusLabel(action.status)}. {rule?.lockedOutcomeMessage || action.completionMessage || 'Await the appropriate resolution.'}</p>}
        {locked && <section aria-label="Technicians">
          <h3 className="font-semibold">Organization technicians</h3>
          <p>These names are for reference; no technician has been assigned or notified by this lookup.</p>
          {technicianError ? <p role="alert">Technicians could not be loaded.</p> :
            technicians === null ? <p role="status">Loading technicians…</p> :
              technicians.length === 0 ? <p>No active technicians found.</p> :
                <ul>{technicians.map((technician) => <li key={technician.id}>{technician.displayName}</li>)}</ul>}
        </section>}
        {!locked && !completed && <>
          {rule && <><h3>{rule.promptText}</h3><p>{rule.description}</p></>}
          {rule?.safetyRelated && <p>Safety-related: an unacceptable result stops the job for review.</p>}
          <label><input type="checkbox" checked={hazardReported} onChange={(e) => { setHazardReported(e.target.checked); setResponse(null); }} /> Report an observed hazard and stop the job</label>
          {unsupported && <p role="alert">Blocked: unsupported rule action.</p>}
          {unsupportedRisk && <p role="alert">{type === 'APPROVED_ACTION' ? 'Blocked: select an allowed unacceptable response.' : 'Blocked: unsupported safety risk action.'}</p>}
          {evidenceBlocked && <p role="alert">Blocked: required photo evidence cannot yet be stored durably. Contact a supervisor.</p>}
          {uncertain.current !== null && <p role="alert">The previous submission may still be processing. Reload until the action changes; do not submit it again.</p>}
          {!hazardReported && !unsupported && rule && (!corrective ?
            <fieldset><legend>Answer</legend><label><input type="radio" name="answer" checked={answer === true} onChange={() => { setAnswer(true); setResponse(null); }} /> {type === 'INSPECTION_POINT' ? 'Pass' : 'Yes'}</label>{' '}<label><input type="radio" name="answer" checked={answer === false} onChange={() => { setAnswer(false); setResponse(null); }} /> {type === 'INSPECTION_POINT' ? 'Defect' : 'No'}</label></fieldset> :
            <label><input type="checkbox" checked={answer === true} onChange={(e) => setAnswer(e.target.checked ? true : null)} /> Done</label>)}
          {choices.length > 0 && <fieldset><legend>Unacceptable response (optional)</legend>{choices.map((choice) => <label key={choice}><input type="radio" name="response" checked={response === choice} onChange={() => setResponse(choice)} /> {choice === 'ESCALATE' ? 'Escalate for review' : choice === 'HOLD' ? 'Hold job' : choice === 'SCRAP' ? 'Scrap device' : choice === 'CORRECT_AND_RETEST' ? 'Correct and retest' : 'Reject device'}</label>)}</fieldset>}
          <button className="rounded bg-blue-700 px-4 py-2 text-white disabled:opacity-50" type="button" disabled={!canSubmit || busy} onClick={() => void submit()}>{busy ? 'Submitting…' : 'Submit'}</button>
        </>}
        {(action.status === 'IN_PROGRESS' || action.status === 'ON_HOLD') && <div>
          <label>Hold reason (optional) <input value={holdReason} onChange={(e) => setHoldReason(e.target.value)} /></label>{' '}
          <button type="button" disabled={busy || hazardReported || uncertain.current !== null} onClick={() => void changeHold(action.status === 'IN_PROGRESS' ? 'PAUSE' : 'RESUME')}>{action.status === 'IN_PROGRESS' ? 'Pause job' : 'Resume job'}</button>
        </div>}
        {locked && uncertain.current !== null && <p role="alert">The previous submission may still be processing. Reload until the action changes; do not submit it again.</p>}
        <button className="block underline" type="button" disabled={busy} onClick={() => { setError(''); void load(); }}>Reload current action</button>
      </section>}
    </div>
  );
}
