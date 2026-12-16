import { useTranslation } from 'react-i18next';
import { Alert, Button, Card, Group, Paper, Radio, SimpleGrid, Stack, Text, ThemeIcon, Title, UnstyledButton, VisuallyHidden } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowPayload } from '../../../services/workflow.service';
import { PhotoCapture, type Photo } from '../PhotoCapture';
import type { Rule, Section } from '../workflowStorage';
import classes from './RuleExecutionCard.module.css';
import tone from '../tone.module.css';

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
            <Alert color="danger" variant="light">
              <Group gap="xs">
                <Text size="sm">Could not load workflow configuration.</Text>
                <Button type="button" variant="light" size="xs" color="brand" onClick={onRetryPayload}>
                  Retry configuration
                </Button>
              </Group>
            </Alert>
          ) : (
            <Text role="status" c="dimmed">Loading workflow configuration…</Text>
          )
        )}

        {payload && !supported && (
          <Alert color="danger" variant="light">Unsupported or invalid pinned workflow rule; answering is unavailable.</Alert>
        )}

        {supported && current && (
          <>
            <Stack gap={4}>
              <Title order={2} size="sm" fw={700} tt="uppercase" c="brand" style={{ letterSpacing: '0.05em' }}>
                {current.section.displayName}
              </Title>
              <Title order={3} size="h3" fw={600}>
                {current.rule.displayName}
              </Title>
              {current.rule.instructions && (
                <Text c="dimmed" mt="xs">
                  {current.rule.instructions}
                </Text>
              )}
            </Stack>

            {/* Accessible radio controls for screen readers and keyboard navigation */}
            <VisuallyHidden>
              <Radio.Group
                name="answer"
                label="Answer"
                value={answer}
                onChange={(value) => {
                  onAnswerChange(value);
                  onFinalPhotosChange([]);
                }}
              >
                {labels.map(([value, label]) => (
                  <Radio key={value} value={value} label={label} disabled={busy || blocked} />
                ))}
              </Radio.Group>
            </VisuallyHidden>

            {/* Alternative 1: Split Direct Action Touch Cards */}
            <SimpleGrid cols={{ base: 1, md: 2 }} spacing="md" mt="xs">
              <UnstyledButton
                type="button"
                disabled={busy || blocked}
                onClick={handlePassClick}
                className={classes.answerTile}
                mod={{ tone: 'pass', selected: isPassSelected }}
              >
                <ThemeIcon size={32} radius="xl" color="teal" variant={isPassSelected ? 'filled' : 'light'} fw={700} fz="lg">
                  ✓
                </ThemeIcon>
                <Stack gap={0} flex={1} miw={0}>
                  <Text fw={600} lh={1.3}>{passLabel}</Text>
                  <Text size="xs" c="dimmed">
                    {activePreview?.final ? 'Requires final photo' : 'Advances to next rule'}
                  </Text>
                </Stack>
              </UnstyledButton>

              <UnstyledButton
                type="button"
                disabled={busy || blocked}
                onClick={handleFailClick}
                className={classes.answerTile}
                mod={{ tone: 'fail', selected: isFailSelected }}
              >
                <ThemeIcon size={32} radius="xl" color="danger" variant={isFailSelected ? 'filled' : 'light'} fw={700} fz="lg">
                  ⚠
                </ThemeIcon>
                <Stack gap={0} flex={1} miw={0}>
                  <Text fw={600} lh={1.3}>{failLabel}</Text>
                  <Text size="xs" c="dimmed">
                    {current.rule.type === 'INSPECTION_POINT'
                      ? 'Requires defect photo'
                      : isSafetyGate
                        ? 'Escalates to technician'
                        : 'Record exception'}
                  </Text>
                </Stack>
              </UnstyledButton>
            </SimpleGrid>

            {/* Expandable Exception Panel (Alternative 1) */}
            {isFailSelected && (
              <Paper withBorder p="md" className={tone.panel} mod={{ tone: 'danger' }}>
                <Stack gap="md">
                  <Group gap="xs" wrap="nowrap">
                    <Text fw={700} aria-hidden>⚠</Text>
                    <Text size="sm" fw={600}>
                      {isSafetyGate
                        ? 'Hazard identified — submitting will escalate this job for technician review.'
                        : current.rule.type === 'APPROVED_ACTION'
                          ? 'Issue not corrected — you may optionally attach photos before proceeding.'
                          : 'Defect identified — stage required evidence before proceeding.'}
                    </Text>
                  </Group>

                  {(current.rule.type === 'INSPECTION_POINT' || current.rule.type === 'APPROVED_ACTION') && (
                    <PhotoCapture
                      label={t('photo.defect')}
                      photos={defectPhotos}
                      onChange={onDefectPhotosChange}
                      disabled={busy || blocked}
                    />
                  )}
                </Stack>
              </Paper>
            )}

            {previewKey && !activePreview && <Text role="status" size="sm" c="dimmed">{t('photo.previewLoading')}</Text>}

            {activePreview?.status === 'error' && (
              <Alert color="danger" variant="light">
                <Group gap="xs">
                  <Text size="sm">{t('photo.previewError')}</Text>
                  <Button type="button" variant="light" size="xs" color="brand" onClick={onRetryPreview}>
                    {t('photo.previewRetry')}
                  </Button>
                </Group>
              </Alert>
            )}

            {activePreview?.final && !isHazardous && (
              <Paper withBorder p="md" className={tone.panel} mod={{ tone: 'brand' }}>
                <PhotoCapture
                  label={t('photo.final')}
                  photos={finalPhotos}
                  onChange={onFinalPhotosChange}
                  disabled={busy || blocked}
                />
              </Paper>
            )}

            <Group mt="md">
              <Button
                type="button"
                size="lg"
                color={isFailSelected ? 'danger' : 'brand'}
                mih={48}
                disabled={busy || blocked || !answer}
                onClick={() => onSubmit()}
              >
                Submit
              </Button>
            </Group>
          </>
        )}
      </Stack>
    </Card>
  );
}

export default RuleExecutionCard;
