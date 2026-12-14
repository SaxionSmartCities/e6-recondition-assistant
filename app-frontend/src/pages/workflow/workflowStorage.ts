import type { WorkflowJobState, WorkflowReviewRequest, WorkflowStartRequest } from '@api/model';
import type { WorkflowPayload } from '../../services/workflow.service';
import type { Photo } from './PhotoCapture';
import { getPhoto, putPhoto } from './photoStore';
import type translations from '../../../public/locales/en/translation.json';

export const START_PENDING = 'restricted-workflow-start-pending';

export function parseJobId(value: string | undefined): number | undefined {
  if (!value || !/^[1-9][0-9]*$/.test(value)) return undefined;
  const id = Number(value);
  return Number.isSafeInteger(id) ? id : undefined;
}

export type SavedIntake = { id: string; name: string; type: string; data?: string; storageKey?: string };
export type PendingStart = WorkflowStartRequest & { intakePhotos?: SavedIntake[]; intakeStaged?: boolean };

export type PendingJob = {
  jobId: number; revision: number; photos: (SavedIntake & { context: 'DEFECT' | 'FINAL'; revision?: number })[];
  action: { kind: 'answer'; cursor: NonNullable<WorkflowJobState['cursor']>; answer: 'PASS' | 'FAIL' } |
    { kind: 'review'; decision: WorkflowReviewRequest['decision']; justification: string } |
    { kind: 'repair'; decision: 'SCRAP_DEVICE'; justification: string };
  actionStarted?: boolean;
  actionRejected?: boolean;
};
export const jobPendingKey = (id: number) => `restricted-workflow-job-evidence:${id}`;

export class PhotoError extends Error {
  constructor(public key: `photo.${Exclude<keyof typeof translations.photo, 'context'>}`) { super(key); }
}

export function readPendingJob(id: number): PendingJob | 'unrecoverable' | null {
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

export async function savePhoto(photo: Photo): Promise<SavedIntake> {
  try {
    const storageKey = Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('');
    await putPhoto(storageKey, photo.file);
    return { id: photo.id, name: photo.file.name, type: photo.file.type, storageKey };
  } catch { throw new PhotoError('photo.storageSaveError'); }
}

export async function restorePhoto(photo: SavedIntake): Promise<File> {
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

export type Rule = { ruleId: string; type: string; displayName: string; instructions?: string | null; hazardousAnswer?: string | null };
export type Section = { occurrenceId: string; displayName: string; rules: Rule[] };

export const instructionStatuses = ['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'COMPLETED', 'SCRAPPED', 'FAILED', 'TERMINATED'] as const;
export function hasInstruction(status: string): status is typeof instructionStatuses[number] {
  return (instructionStatuses as readonly string[]).includes(status);
}

export function currentRule(state: WorkflowJobState, snapshot: WorkflowPayload | null): { section: Section; rule: Rule } | null {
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

export function findRuleDisplayName(
  snapshot: WorkflowPayload | null | undefined,
  cursor: { occurrenceId?: string | null; ruleId?: string | null } | undefined | null
): string | null {
  if (!snapshot?.sections || !cursor?.ruleId) return null;
  if (cursor.occurrenceId) {
    const section = snapshot.sections.find((s) => s.occurrenceId === cursor.occurrenceId);
    const rule = section?.rules?.find((r) => r.ruleId === cursor.ruleId);
    if (rule?.displayName) return rule.displayName;
  }
  for (const section of snapshot.sections) {
    const rule = section.rules?.find((r) => r.ruleId === cursor.ruleId);
    if (rule?.displayName) return rule.displayName;
  }
  return null;
}

export function canGoBack(state: WorkflowJobState, snapshot: WorkflowPayload | null): boolean {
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
