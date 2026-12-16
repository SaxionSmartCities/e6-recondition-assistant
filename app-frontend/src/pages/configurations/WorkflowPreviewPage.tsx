import { useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Container,
  Group,
  Select,
  Stack,
  Text,
  Textarea,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type {
  DeviceType,
  User,
  WorkflowPreviewCreated,
  WorkflowPreviewEvent,
  WorkflowPreviewState,
} from '@api/model';
import { useAuth } from '../../context/useAuth';
import { appServerApi } from '../../services/api';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';

interface PreviewReviewPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

function PreviewReviewPanel({ cursor, busy, onApply }: PreviewReviewPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <>
      <Textarea
        label={t('preview.justification')}
        maxLength={4096}
        value={justification}
        onChange={(e) => setJustification(e.currentTarget.value)}
      />
      <Group>
        {(['RESUME', 'REPAIR', 'SCRAP_DEVICE', 'TERMINATE'] as const).map((decision) => (
          <Button
            key={decision}
            disabled={busy || !justification.trim()}
            onClick={() =>
              void onApply({
                type: 'REVIEW',
                cursor,
                decision,
                justification: justification.trim(),
              })
            }
          >
            {t(`preview.values.${decision}`)}
          </Button>
        ))}
      </Group>
    </>
  );
}

interface PreviewRepairPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

function PreviewRepairPanel({ cursor, busy, onApply }: PreviewRepairPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <Stack gap="xs">
      <Title order={3}>{t('preview.repairTitle')}</Title>
      <Textarea
        label={t('preview.repairJustification')}
        maxLength={4096}
        value={justification}
        onChange={(e) => setJustification(e.currentTarget.value)}
      />
      <Group>
        <Button
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'REPAIR_DONE',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairDone')}
        </Button>
        <Button
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'HOLD',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairHold')}
        </Button>
        <Button
          color="red"
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'SCRAP_DEVICE',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairScrap')}
        </Button>
      </Group>
    </Stack>
  );
}

export default function WorkflowPreviewPage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const allowed = !!user && (user.hasRole('supervisor') || user.hasRole('administrator'));
  const [identity, setIdentity] = useState<User>();
  const [types, setTypes] = useState<DeviceType[]>([]);
  const [typeId, setTypeId] = useState<string | null>(null);
  const [preview, setPreview] = useState<WorkflowPreviewCreated>();
  const [state, setState] = useState<WorkflowPreviewState>();
  const [events, setEvents] = useState<WorkflowPreviewEvent[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<'' | 'loadError' | 'startError' | 'actionError'>('');
  const [reload, setReload] = useState(0);

  useEffect(() => {
    if (!allowed) return;
    let active = true;
    Promise.all([usersService.whoAmI(), deviceTypesService.searchDeviceTypes()])
      .then(([me, list]) => {
        if (active) {
          setIdentity(me);
          setTypes(list);
        }
      })
      .catch(() => {
        if (active) setError('loadError');
      });
    return () => {
      active = false;
    };
  }, [allowed, user, reload]);

  async function start() {
    if (!typeId || busy) return;
    setBusy(true);
    setError('');
    setPreview(undefined);
    setState(undefined);
    setEvents([]);
    try {
      const result = (await appServerApi.workflowPreviews.createWorkflowPreview(Number(typeId)))
        .data;
      setPreview(result);
      setState(result.state);
    } catch {
      setError('startError');
    } finally {
      setBusy(false);
    }
  }

  async function apply(event: WorkflowPreviewEvent) {
    if (!preview || busy) return;
    const next = [...events, event];
    setBusy(true);
    setError('');
    try {
      const result = (
        await appServerApi.workflowPreviews.replayWorkflowPreview({
          token: preview.token,
          events: next,
        })
      ).data;
      setEvents(next);
      setState(result);
    } catch {
      setError('actionError');
    } finally {
      setBusy(false);
    }
  }

  if (!user) return null;
  if (!allowed)
    return (
      <Container>
        <Alert role="alert">{t('preview.accessDenied')}</Alert>
      </Container>
    );
  const ownOrg = identity?.status === 'ACTIVE' && identity.organization?.id != null;
  const section = preview?.snapshot.sections.find(
    (s) => s.occurrenceId === state?.cursor?.occurrenceId,
  );
  const rule = section?.rules.find((r) => r.ruleId === state?.cursor?.ruleId);
  const cursor = state?.cursor;
  const previous =
    preview &&
    cursor &&
    preview.snapshot.sections
      .flatMap((s) => s.rules.map((r) => `${s.occurrenceId}:${r.ruleId}`))
      .indexOf(`${cursor.occurrenceId}:${cursor.ruleId}`) > 0;

  return (
    <Container size="lg" ml={0} py="lg">
      <Stack>
        <Title order={1}>{t('preview.title')}</Title>
        <Text>{t('preview.description')}</Text>
        {error && (
          <Alert color="red" role="alert">
            {t(`preview.${error}`)}{' '}
            {!identity && (
              <Button
                onClick={() => {
                  setError('');
                  setIdentity(undefined);
                  setReload((n) => n + 1);
                }}
              >
                {t('preview.retry')}
              </Button>
            )}
          </Alert>
        )}
        {identity && !ownOrg && <Alert role="alert">{t('preview.organizationRequired')}</Alert>}
        {ownOrg && (
          <>
            <Text>
              {t('preview.ownOrganization')}:{' '}
              {identity.organization?.displayName ?? identity.organization?.id}
            </Text>
            <Select
              label={t('preview.deviceType')}
              data={types
                .filter((type) => type.id != null)
                .map((type) => ({
                  value: String(type.id),
                  label: type.displayName ?? String(type.id),
                }))}
              value={typeId}
              onChange={(value) => {
                setTypeId(value);
                setPreview(undefined);
                setState(undefined);
                setEvents([]);
                setError('');
              }}
              disabled={busy}
            />
            <Button onClick={() => void start()} disabled={!typeId || busy}>
              {t(preview ? 'preview.restart' : 'preview.start')}
            </Button>
          </>
        )}
        {preview && state && (
          <>
            <Title order={2}>{t('preview.provenance')}</Title>
            {preview.snapshot.sourceConfigurations.map((source) => (
              <Text key={source.id}>
                {source.configurationSet.displayName}: {source.versionNumber}
              </Text>
            ))}
            <Text>
              {t('preview.status')}:{' '}
              {t(`preview.values.${state.status}`, { defaultValue: state.status })}
            </Text>
            {state.priority && (
              <Text>
                {t('preview.priority')}:{' '}
                {t(`preview.values.${state.priority}`, { defaultValue: state.priority })}
              </Text>
            )}
            {state.intendedDisposition && (
              <Text>
                {t('preview.disposition')}:{' '}
                {t(`preview.values.${state.intendedDisposition}`, {
                  defaultValue: state.intendedDisposition,
                })}
              </Text>
            )}
            {state.handlingInstructions && (
              <Alert color="orange" title={t('preview.handlingInstructions')}>
                {state.handlingInstructions}
              </Alert>
            )}
            {section && rule && (
              <>
                <Title order={2}>
                  {t('preview.currentRule')}: {rule.displayName}
                </Title>
                <Text>
                  {t('preview.section')}: {section.displayName} (
                  {t(`preview.values.${section.phase}`, { defaultValue: section.phase })})
                </Text>
                <Text>
                  {t('preview.ruleType')}:{' '}
                  {t(`preview.values.${rule.type}`, { defaultValue: rule.type })}
                </Text>
                {rule.instructions && <Text>{rule.instructions}</Text>}
                {rule.handlingInstructions && !state.handlingInstructions && (
                  <Text c="orange" fw={500}>
                    {t('preview.handlingInstructions')}: {rule.handlingInstructions}
                  </Text>
                )}
                {rule.scrapOnFailure && (
                  <Text c="dimmed" size="sm">
                    {t('preview.directScrapNotice')}
                  </Text>
                )}
              </>
            )}
            <Title order={2}>{t('preview.outcomes')}</Title>
            {preview.snapshot.sections.map((s, i) => (
              <div key={s.occurrenceId}>
                <Text fw={600}>{s.displayName}</Text>
                {s.rules.map((r, j) => (
                  <Text key={r.ruleId}>
                    {r.displayName}:{' '}
                    {state.outcomes[i]?.[j]
                      ? t(`preview.values.${state.outcomes[i][j]}`, {
                          defaultValue: state.outcomes[i][j] ?? '',
                        })
                      : t('preview.notAnswered')}
                  </Text>
                ))}
                {state.scores[i] && (
                  <Text>
                    {t('preview.score')}: {state.scores[i]?.numerator} /{' '}
                    {state.scores[i]?.denominator}
                  </Text>
                )}
              </div>
            ))}
            {cursor && state.status === 'IN_PROGRESS' && (
              <Group>
                {rule?.type === 'SAFETY_GATE' ? (
                  rule.hazardousAnswer === 'YES' || rule.hazardousAnswer === 'NO' ? (
                    (['YES', 'NO'] as const).map((answer) => (
                      <Button
                        key={answer}
                        disabled={busy}
                        onClick={() =>
                          void apply({
                            type: 'ANSWER',
                            cursor,
                            outcome: answer === rule.hazardousAnswer ? 'FAIL' : 'PASS',
                          })
                        }
                      >
                        {t(`preview.values.${answer}`)}
                      </Button>
                    ))
                  ) : (
                    <Alert role="alert">{t('preview.missingHazardousAnswer')}</Alert>
                  )
                ) : (
                  rule &&
                  (['PASS', 'FAIL'] as const).map((outcome) => (
                    <Button
                      key={outcome}
                      disabled={busy}
                      onClick={() => void apply({ type: 'ANSWER', cursor, outcome })}
                    >
                      {t(`preview.values.${outcome}`)}
                    </Button>
                  ))
                )}
                {(['TECH_REVIEW', 'HOLD', 'GO_BACK'] as const).map((command) => (
                  <Button
                    key={command}
                    disabled={busy || (command === 'GO_BACK' && !previous)}
                    onClick={() => void apply({ type: 'COMMAND', cursor, command })}
                  >
                    {t(`preview.values.${command}`)}
                  </Button>
                ))}
              </Group>
            )}
            {cursor && state.status === 'ON_HOLD' && (
              <Button
                disabled={busy}
                onClick={() => void apply({ type: 'COMMAND', cursor, command: 'RESUME' })}
              >
                {t('preview.values.RESUME')}
              </Button>
            )}
            {cursor && state.status === 'ESCALATED' && (
              <PreviewReviewPanel
                key={`${cursor.occurrenceId}:${cursor.ruleId}`}
                cursor={cursor}
                busy={busy}
                onApply={apply}
              />
            )}
            {cursor && state.status === 'IN_REPAIR' && (
              <PreviewRepairPanel
                key={`${cursor.occurrenceId}:${cursor.ruleId}`}
                cursor={cursor}
                busy={busy}
                onApply={apply}
              />
            )}
            {cursor && state.status === 'REPAIRED' && (
              <Group>
                <Button
                  disabled={busy}
                  onClick={() => void apply({ type: 'COMMAND', cursor, command: 'RESUME' })}
                >
                  {t('preview.resumeWorkflow')}
                </Button>
              </Group>
            )}
            {cursor && state.status === 'PENDING_EVIDENCE' && (
              <Stack gap="xs">
                <Title order={3}>{t('preview.evidenceTitle')}</Title>
                <Group>
                  <Button
                    disabled={busy}
                    onClick={() =>
                      void apply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'ATTACH' })
                    }
                  >
                    {t('preview.simulateAttach')}
                  </Button>
                  <Button
                    variant="outline"
                    disabled={busy}
                    onClick={() =>
                      void apply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'WAIVE' })
                    }
                  >
                    {t('preview.simulateWaive')}
                  </Button>
                </Group>
              </Stack>
            )}
            <Text>{t('preview.acceptedEvents', { count: events.length })}</Text>
          </>
        )}
      </Stack>
    </Container>
  );
}
