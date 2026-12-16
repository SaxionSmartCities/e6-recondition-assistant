import { Alert, Badge, Group, SimpleGrid, Stack, Text, ThemeIcon, UnstyledButton } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowPreviewEvent, WorkflowPreviewState } from '@api/model';
import classes from '../styles/PreviewAnswerTiles.module.css';

interface RuleLike {
  ruleId: string;
  displayName: string;
  type: string;
  instructions?: string | null;
  hazardousAnswer?: string | null;
  scrapOnFailure?: boolean | null;
}

export interface PreviewAnswerTilesProps {
  rule: RuleLike;
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

export function PreviewAnswerTiles({ rule, cursor, busy, onApply }: PreviewAnswerTilesProps) {
  const { t } = useTranslation();

  if (!cursor) return null;

  if (rule.type === 'SAFETY_GATE') {
    if (rule.hazardousAnswer !== 'YES' && rule.hazardousAnswer !== 'NO') {
      return <Alert role="alert">{t('preview.missingHazardousAnswer')}</Alert>;
    }

    return (
      <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
        {(['YES', 'NO'] as const).map((answer) => {
          const isHazardous = answer === rule.hazardousAnswer;
          const outcome = isHazardous ? 'FAIL' : 'PASS';
          return (
            <UnstyledButton
              key={answer}
              type="button"
              role="button"
              aria-label={t(`preview.values.${answer}`)}
              disabled={busy}
              onClick={() => void onApply({ type: 'ANSWER', cursor, outcome })}
              className={classes.answerTile}
              data-tone={isHazardous ? 'fail' : 'pass'}
            >
              <ThemeIcon
                size={36}
                radius="xl"
                color={isHazardous ? 'danger' : 'teal'}
                variant="light"
                fw={700}
                fz="lg"
              >
                {isHazardous ? '⚠' : '✓'}
              </ThemeIcon>
              <Stack gap={2} flex={1} miw={0}>
                <Group justify="space-between" wrap="nowrap">
                  <Text fw={700} size="md">
                    {t(`preview.values.${answer}`)}
                  </Text>
                  <Badge
                    size="sm"
                    color={isHazardous ? 'danger' : 'teal'}
                    variant={isHazardous ? 'light' : 'outline'}
                  >
                    {isHazardous ? 'Hazardous' : 'Safe'}
                  </Badge>
                </Group>
                <Text size="xs" c="dimmed">
                  {isHazardous
                    ? 'Hazardous outcome — triggers escalation'
                    : 'Safe outcome — advances to next rule'}
                </Text>
              </Stack>
            </UnstyledButton>
          );
        })}
      </SimpleGrid>
    );
  }

  return (
    <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
      {(['PASS', 'FAIL'] as const).map((outcome) => {
        const isPass = outcome === 'PASS';
        const subtext = isPass
          ? 'Advances to next rule'
          : rule.scrapOnFailure
            ? 'Triggers direct scrap'
            : 'Records defect / failure';

        return (
          <UnstyledButton
            key={outcome}
            type="button"
            role="button"
            aria-label={t(`preview.values.${outcome}`)}
            disabled={busy}
            onClick={() => void onApply({ type: 'ANSWER', cursor, outcome })}
            className={classes.answerTile}
            data-tone={isPass ? 'pass' : 'fail'}
          >
            <ThemeIcon
              size={36}
              radius="xl"
              color={isPass ? 'teal' : 'danger'}
              variant="light"
              fw={700}
              fz="lg"
            >
              {isPass ? '✓' : '⚠'}
            </ThemeIcon>
            <Stack gap={2} flex={1} miw={0}>
              <Group justify="space-between" wrap="nowrap">
                <Text fw={700} size="md">
                  {t(`preview.values.${outcome}`)}
                </Text>
                <Badge
                  size="sm"
                  color={isPass ? 'teal' : 'danger'}
                  variant={isPass ? 'light' : 'outline'}
                >
                  {isPass ? 'Pass' : 'Fail'}
                </Badge>
              </Group>
              <Text size="xs" c="dimmed">
                {subtext}
              </Text>
            </Stack>
          </UnstyledButton>
        );
      })}
    </SimpleGrid>
  );
}

export default PreviewAnswerTiles;
