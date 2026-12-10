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
  onSubmit: () => void;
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

  const labels = current?.rule.type === 'SAFETY_GATE'
    ? [['YES', 'Yes'], ['NO', 'No']]
    : current?.rule.type === 'APPROVED_ACTION'
      ? [['PASS', t('workflow.issueCorrected')], ['FAIL', t('workflow.issueNotCorrected')]]
      : [['PASS', t('workflow.noDefectFound')], ['FAIL', t('workflow.defectFound')]];

  const isHazardous = current?.rule.type === 'SAFETY_GATE' && answer === current.rule.hazardousAnswer;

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

            <fieldset disabled={busy || blocked} className="border border-slate-200 p-4 rounded-md">
              <legend className="px-2 font-semibold text-gray-700">Answer</legend>
              <div className="flex gap-6 mt-2">
                {labels.map(([value, label]) => (
                  <label key={value} className="flex items-center gap-2 cursor-pointer py-2 px-3 border border-slate-300 rounded hover:bg-slate-50 min-h-[48px]">
                    <input
                      type="radio"
                      name="answer"
                      value={value}
                      checked={answer === value}
                      onChange={() => {
                        onAnswerChange(value);
                        onFinalPhotosChange([]);
                      }}
                      className="w-5 h-5 text-blue-600"
                    />{' '}
                    <span className="text-base font-medium">{label}</span>{' '}
                  </label>
                ))}
              </div>
            </fieldset>

            {current.rule.type === 'INSPECTION_POINT' && answer === 'FAIL' && (
              <PhotoCapture
                label={t('photo.defect')}
                photos={defectPhotos}
                onChange={onDefectPhotosChange}
                disabled={busy || blocked}
              />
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
              <PhotoCapture
                label={t('photo.final')}
                photos={finalPhotos}
                onChange={onFinalPhotosChange}
                disabled={busy || blocked}
              />
            )}

            <div>
              <Button
                type="button"
                size="lg"
                color="brand"
                className="mt-4 min-h-[48px]"
                disabled={busy || blocked || !answer}
                onClick={onSubmit}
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
