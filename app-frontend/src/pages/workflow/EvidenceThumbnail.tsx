import { Anchor, Badge, Card, Image, Stack, Text, Tooltip, UnstyledButton } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceAssociation } from '@api/model';
import { DateDisplay } from '../../components/DateDisplay';

export interface EvidencePreviewData {
  url: string;
  label: string;
  details: string;
}

export interface EvidenceThumbnailProps {
  item: WorkflowEvidenceAssociation;
  badgeText?: string;
  badgeColor?: string;
  onPreview?: (preview: EvidencePreviewData) => void;
}

export const getPhotoUrl = (filePath: string): string => {
  const prefix = import.meta.env.VITE_FILE_SYSTEM_URL;
  if (!prefix) return '';
  return `${prefix.replace(/\/+$/, '')}/${filePath.replace(/^\/+/, '')}`;
};

const FALLBACK_IMAGE =
  "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='120' height='90' viewBox='0 0 120 90' fill='%23e9ecef'%3E%3Crect width='120' height='90'/%3E%3Ctext x='50%25' y='50%25' dominant-baseline='middle' text-anchor='middle' fill='%23adb5bd' font-family='sans-serif' font-size='12'%3ENo image%3C/text%3E%3C/svg%3E";

export function EvidenceThumbnail({
  item,
  badgeText,
  badgeColor = 'brand',
  onPreview,
}: EvidenceThumbnailProps) {
  const { t } = useTranslation();
  const url = getPhotoUrl(item.filePath);
  const contextLabel = t(`photo.context.${item.context}`);
  const actor = item.actorDisplayName || item.actorSubject;
  const details = `${actor} — ${item.recordedAt}`;

  return (
    <Card withBorder padding="xs" radius="md" style={{ width: 144, maxWidth: '100%' }}>
      <Stack gap="xs" align="center">
        {badgeText ? (
          <Badge size="xs" color={badgeColor} style={{ alignSelf: 'flex-start' }}>
            {badgeText}
          </Badge>
        ) : null}
        <UnstyledButton
          onClick={() => onPreview?.({ url, label: contextLabel, details })}
          style={{
            width: 120,
            height: 90,
            overflow: 'hidden',
            borderRadius: 6,
            cursor: onPreview ? 'pointer' : 'default',
            display: 'block',
          }}
          aria-label={`${contextLabel} - ${actor}`}
        >
          <Image
            src={url}
            alt={contextLabel}
            w={120}
            h={90}
            fit="cover"
            fallbackSrc={FALLBACK_IMAGE}
          />
        </UnstyledButton>
        <Stack gap={2} align="center" w="100%">
          <Tooltip label={`Issuer: ${item.actorIssuer}`} withArrow>
            <Text
              size="xs"
              c="dimmed"
              truncate
              style={{ maxWidth: 120, textAlign: 'center', cursor: 'help' }}
            >
              {actor}
            </Text>
          </Tooltip>
          <Text size="xs" c="dimmed" style={{ fontSize: 10 }}>
            <DateDisplay date={item.recordedAt} />
          </Text>
          {url ? (
            <Anchor href={url} target="_blank" rel="noreferrer" size="xs" fw={500}>
              {t('photo.open')}
            </Anchor>
          ) : null}
        </Stack>
      </Stack>
    </Card>
  );
}
