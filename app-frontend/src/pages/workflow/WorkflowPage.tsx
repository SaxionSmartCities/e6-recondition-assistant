import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import type { StepAction, StepSubmission } from '@api/model';
import axios from 'axios';
import { jobsService } from '../../services/jobs.service';

export default function WorkflowPage() {
  const { jobId = '' } = useParams();
  const [action, setAction] = useState<StepAction | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [answer, setAnswer] = useState<boolean | null>(null);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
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
    setLoading(true);
    setAction(null);
    try {
      const current = await jobsService.getCurrentAction(jobId);
      if (uncertain.current !== null && current.actionRevision > uncertain.current) rememberUncertain(null);
      setAction(current);
      setAnswer(null);
    } catch (e) {
      setError(`Could not load current action: ${e instanceof Error ? e.message : 'Unknown error'}`);
    } finally {
      setLoading(false);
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

  const submit = async () => {
    if (!action || !canSubmit || inFlight.current || uncertain.current !== null) return;
    const rule = action.rules?.[0];
    const submission: StepSubmission = {
      stepKey: action.stepKey,
      actionRevision: action.actionRevision,
      ...(rule ? { answers: { [rule.ruleKey]: answer } } : {}),
    };
    inFlight.current = true;
    rememberUncertain(action.actionRevision);
    setBusy(true);
    setError('');
    try {
      const next = await jobsService.submitStepAction(jobId, crypto.randomUUID(), submission);
      rememberUncertain(null);
      setAction(next);
      setAnswer(null);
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

  const rules = action?.rules ?? [];
  const rule = rules[0];
  const type = rule?.ruleType?.toUpperCase();
  const completed = action?.status === 'COMPLETED' || action?.status === 'SCRAPPED';
  const locked = action && !completed && action.status !== 'IN_PROGRESS';
  const unsupported = rules.length > 1 || (rule && !['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'].includes(type ?? ''));
  const unsupportedRisk = type === 'SAFETY_GATE' && answer === true &&
    String(rule?.metadata?.risk_action ?? '').toUpperCase() !== 'LOCK_JOB';
  const evidenceBlocked = !!action?.photoRequired;
  const canSubmit = action && !locked && !completed && !unsupported && !unsupportedRisk && !evidenceBlocked &&
    uncertain.current === null && (!rule || answer !== null);

  return (
    <div className="mx-auto w-full max-w-3xl p-6 space-y-4">
      <Link to="/">Back to jobs</Link>
      <h1 className="text-2xl font-bold">Job {jobId}</h1>
      {loading && <p role="status">Loading current action…</p>}
      {error && <p role="alert">{error}</p>}
      {!loading && !action && <button type="button" onClick={() => { setError(''); void load(); }}>Reload</button>}
      {!loading && action && <section className="space-y-4 rounded border p-5">
        <h2 className="text-xl font-semibold">{action.displayName || action.stepKey}</h2>
        <p>{action.instructionText}</p>
        {completed && <p role="status">{action.status === 'COMPLETED' ? 'Completed' : 'Scrapped'}: {action.completionMessage}</p>}
        {locked && <p role="status">Locked or unavailable: {action.status.replaceAll('_', ' ')}. Await the appropriate resolution.</p>}
        {!locked && !completed && <>
          {rule && <><h3>{rule.promptText}</h3><p>{rule.description}</p></>}
          {unsupported && <p role="alert">Blocked: unsupported rule action.</p>}
          {unsupportedRisk && <p role="alert">Blocked: unsupported safety risk action.</p>}
          {evidenceBlocked && <p role="alert">Blocked: required photo evidence cannot yet be stored durably. Contact a supervisor.</p>}
          {uncertain.current !== null && <p role="alert">The previous submission may still be processing. Reload until the action changes; do not submit it again.</p>}
          {!unsupported && !evidenceBlocked && rule && (type !== 'APPROVED_ACTION' ?
            <fieldset><legend>Answer</legend><label><input type="radio" name="answer" checked={answer === true} onChange={() => setAnswer(true)} /> {type === 'INSPECTION_POINT' ? 'Pass' : 'Yes'}</label>{' '}<label><input type="radio" name="answer" checked={answer === false} onChange={() => setAnswer(false)} /> {type === 'INSPECTION_POINT' ? 'Defect' : 'No'}</label></fieldset> :
            <label><input type="checkbox" checked={answer === true} onChange={(e) => setAnswer(e.target.checked ? true : null)} /> Done</label>)}
          <button className="rounded bg-blue-700 px-4 py-2 text-white disabled:opacity-50" type="button" disabled={!canSubmit || busy} onClick={() => void submit()}>{busy ? 'Submitting…' : 'Submit'}</button>
        </>}
        <button className="block underline" type="button" disabled={busy} onClick={() => { setError(''); void load(); }}>Reload current action</button>
      </section>}
    </div>
  );
}