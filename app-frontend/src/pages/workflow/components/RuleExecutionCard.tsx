import { useTranslation } from 'react-i18next';
import { Card, Stack } from '@mantine/core';
import { Button } from './WorkflowButton';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowPayload } from '../../../services/workflow.service';
import { PhotoCapture, type Photo } from '../PhotoCapture';
import type { Rule, Section } from '../workflowStorage';

export interface RuleExecutionCardProps {
  state: WorkflowJobState;
  payload: WorkflowPayload | null;
  payloadId: number | undefined;
  payloadResult: { identity: string; id: number; payload?: WorkflowPayload; error?: boolean } | null;
  identity: string;
  currentRule: { section: Section; rule: Rule } | null;
  supported: boolean;
  busy: boolean;
  blocked: boolean;
  answer: string;
  onAnswerChange: (answer: string) => void;
  defectPhotos: Photo[];
  onDefectPhotosChange: React.Dispatch<React.SetStateAction<Photo[]>>;
  finalPhotos: Photo[];
  onFinalPhotosChange: React.Dispatch<React.SetStateAction<Photo[]>>;
  previewKey: string;
  activePreview: { key: string; status: 'ready' | 'error'; final: boolean } | null;
  onRetryPayload: () => void;
  onRetryPreview: () => void;
  onSubmit: (overrideAnswer?: string) => void;
}

export function RuleExecutionCard({
  state,
  payload,
  payloadId,
  payloadResult,
  identity,
  currentRule: current,
  supported,
  busy,
  blocked,
  answer,
  onAnswerChange,
  defectPhotos,
  onDefectPhotosChange,
  finalPhotos,
  onFinalPhotosChange,
  previewKey,
  activePreview,
  onRetryPayload,
  onRetryPreview,
  onSubmit,
}: RuleExecutionCardProps) {
  const { t } = useTranslation();

  if (state.lifecycle !== 'IN_PROGRESS') {
    return null;
  }

  const isSafetyGate = current?.rule.type === 'SAFETY_GATE';
  const hazardousAnswer = current?.rule.hazardousAnswer;

  const labels = isSafetyGate
    ? [['YES', 'Yes'], ['NO', 'No']]
    : current?.rule.type === 'APPROVED_ACTION'
      ? [['PASS', t('workflow.issueCorrected')], ['FAIL', t('workflow.issueNotCorrected')]]
      : [['PASS', t('workflow.noDefectFound')], ['FAIL', t('workflow.defectFound')]];

  const passValue = isSafetyGate ? (hazardousAnswer === 'YES' ? 'NO' : 'YES') : 'PASS';
  const failValue = isSafetyGate ? (hazardousAnswer === 'YES' ? 'YES' : 'NO') : 'FAIL';

  const passLabel = labels.find(([val]) => val === passValue)?.[1] ?? 'Pass';
  const failLabel = labels.find(([val]) => val === failValue)?.[1] ?? 'Fail';

  const isHazardous = isSafetyGate && answer === hazardousAnswer;
  const isPassSelected = answer === passValue;
  const isFailSelected = answer === failValue;

  const handlePassClick = () => {
    onAnswerChange(passValue);
    onFinalPhotosChange([]);
    if (!activePreview?.final && activePreview?.status !== 'error') {
      onSubmit(passValue);
    }
  };

  const handleFailClick = () => {
    onAnswerChange(failValue);
    onFinalPhotosChange([]);
  };

  return (
    <Card withBorder shadow="sm" radius="md" p="xl" mb="md">
      <Stack gap="md">
        {payloadId !== undefined && !payload && (
          payloadResult?.identity === identity && payloadResult.id === payloadId && payloadResult.error ? (
            <p role="alert">
              Could not load workflow configuration.{' '}
              <Button type="button" variant="light" size="xs" color="brand" onClick={onRetryPayload}>
                Retry configuration
              </Button>
            </p>
          ) : (
            <p role="status">Loading workflow configuration…</p>
          )
        )}

        {payload && !supported && (
          <p role="alert">Unsupported or invalid pinned workflow rule; answering is unavailable.</p>
        )}

        {supported && current && (
          <>
            <div>
              <h2 className="text-sm font-bold uppercase tracking-wider text-blue-600 mb-1">
                {current.section.displayName}
              </h2>
              <h3 className="text-xl font-semibold text-slate-800 mb-2">
                {current.rule.displayName}
              </h3>
              {current.rule.instructions && (
                <p className="text-slate-600 mb-4">
                  {current.rule.instructions}
                </p>
              )}
            </div>

            {/* Accessible radio controls for screen readers and keyboard navigation */}
            <fieldset disabled={busy || blocked} className="sr-only">
              <legend>Answer</legend>
              <div>
                {labels.map(([value, label]) => (
                  <label key={value}>
                    <input
                      type="radio"
                      name="answer"
                      value={value}
                      checked={answer === value}
                      onChange={() => {
                        onAnswerChange(value);
                        onFinalPhotosChange([]);
                      }}
                    />{' '}
                    <span>{label}</span>
                  </label>
                ))}
              </div>
            </fieldset>

            {/* Alternative 1: Split Direct Action Touch Cards */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mt-2">
              <button
                type="button"
                disabled={busy || blocked}
                onClick={handlePassClick}
                className={`p-4 rounded-lg border-2 text-left transition-all min-h-[64px] flex items-center gap-3 cursor-pointer ${
                  isPassSelected
                    ? 'border-teal-600 bg-teal-50 text-teal-900 shadow-sm'
                    : 'border-slate-200 hover:border-teal-400 hover:bg-slate-50 text-slate-800'
                } ${busy || blocked ? 'opacity-50 cursor-not-allowed' : ''}`}
              >
                <div className={`w-8 h-8 rounded-full flex items-center justify-center font-bold text-lg shrink-0 ${
                  isPassSelected ? 'bg-teal-600 text-white' : 'bg-slate-100 text-teal-600'
                }`}>
                  ✓
                </div>
                <div className="flex-1 min-w-0">
                  <div className="font-semibold text-base leading-snug">{passLabel}</div>
                  <div className="text-xs text-slate-500 font-normal">
                    {activePreview?.final ? 'Requires final photo' : 'Advances to next rule'}
                  </div>
                </div>
              </button>

              <button
                type="button"
                disabled={busy || blocked}
                onClick={handleFailClick}
                className={`p-4 rounded-lg border-2 text-left transition-all min-h-[64px] flex items-center gap-3 cursor-pointer ${
                  isFailSelected
                    ? 'border-red-600 bg-red-50 text-red-900 shadow-sm'
                    : 'border-slate-200 hover:border-red-400 hover:bg-slate-50 text-slate-800'
                } ${busy || blocked ? 'opacity-50 cursor-not-allowed' : ''}`}
              >
                <div className={`w-8 h-8 rounded-full flex items-center justify-center font-bold text-lg shrink-0 ${
                  isFailSelected ? 'bg-red-600 text-white' : 'bg-slate-100 text-red-600'
                }`}>
                  ⚠
                </div>
                <div className="flex-1 min-w-0">
                  <div className="font-semibold text-base leading-snug">{failLabel}</div>
                  <div className="text-xs text-slate-500 font-normal">
                    {current.rule.type === 'INSPECTION_POINT'
                      ? 'Requires defect photo'
                      : isSafetyGate
                        ? 'Escalates to technician'
                        : 'Record exception'}
                  </div>
                </div>
              </button>
            </div>

            {/* Expandable Exception Panel (Alternative 1) */}
            {isFailSelected && (
              <div className="p-4 border border-red-200 bg-red-50/50 rounded-lg space-y-4">
                <div className="text-sm font-semibold text-red-800 flex items-center gap-2">
                  <span className="text-base font-bold">⚠</span>
                  <span>
                    {isSafetyGate
                      ? 'Hazard identified — submitting will escalate this job for technician review.'
                      : 'Defect identified — stage required evidence before proceeding.'}
                  </span>
                </div>

                {current.rule.type === 'INSPECTION_POINT' && (
                  <PhotoCapture
                    label={t('photo.defect')}
                    photos={defectPhotos}
                    onChange={onDefectPhotosChange}
                    disabled={busy || blocked}
                  />
                )}
              </div>
            )}

            {previewKey && !activePreview && <p role="status">{t('photo.previewLoading')}</p>}

            {activePreview?.status === 'error' && (
              <p role="alert">
                {t('photo.previewError')}{' '}
                <Button type="button" variant="light" size="xs" color="brand" onClick={onRetryPreview}>
                  {t('photo.previewRetry')}
                </Button>
              </p>
            )}

            {activePreview?.final && !isHazardous && (
              <div className="p-4 border border-blue-200 bg-blue-50/40 rounded-lg">
                <PhotoCapture
                  label={t('photo.final')}
                  photos={finalPhotos}
                  onChange={onFinalPhotosChange}
                  disabled={busy || blocked}
                />
              </div>
            )}

            <div>
              <Button
                type="button"
                size="lg"
                color={isFailSelected ? 'danger' : 'brand'}
                className="mt-4 min-h-[48px]"
                disabled={busy || blocked || !answer}
                onClick={() => onSubmit()}
              >
                Submit
              </Button>
            </div>
          </>
        )}
      </Stack>
    </Card>
  );
}

export default RuleExecutionCard;
