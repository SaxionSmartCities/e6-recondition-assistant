import { useTranslation } from 'react-i18next';
import { Card, NativeSelect, Stack, Textarea, Title } from '@mantine/core';
import { Button } from './WorkflowButton';
import type { WorkflowReviewRequest } from '@api/model';
import { PhotoCapture, type Photo } from '../PhotoCapture';

export interface EscalationReviewCardProps {
  decision: WorkflowReviewRequest['decision'];
  onDecisionChange: (decision: WorkflowReviewRequest['decision']) => void;
  justification: string;
  onJustificationChange: (justification: string) => void;
  finalPhotos: Photo[];
  onFinalPhotosChange: React.Dispatch<React.SetStateAction<Photo[]>>;
  busy: boolean;
  blocked: boolean;
  onReview: () => void;
}

export function EscalationReviewCard({
  decision,
  onDecisionChange,
  justification,
  onJustificationChange,
  finalPhotos,
  onFinalPhotosChange,
  busy,
  blocked,
  onReview,
}: EscalationReviewCardProps) {
  const { t } = useTranslation();

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mb="md">
      <Stack gap="sm">
        <Title order={3} size="h4">
          Escalation Review
        </Title>
        <Stack gap="md">
          <NativeSelect
            label="Review decision"
            id="review-decision"
            size="md"
            value={decision}
            onChange={(e) => onDecisionChange(e.target.value as WorkflowReviewRequest['decision'])}
          >
            <option value="RESUME">Resume</option>
            <option value="REPAIR">Repair</option>
            <option value="SCRAP_DEVICE">Scrap device</option>
            <option value="TERMINATE">Terminate</option>
          </NativeSelect>

          <Textarea
            label="Justification"
            id="review-justification"
            size="md"
            minRows={3}
            placeholder="Enter reason or findings for this review decision"
            value={justification}
            onChange={(e) => onJustificationChange(e.target.value)}
          />

          {['SCRAP_DEVICE', 'TERMINATE'].includes(decision) && (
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
              color="brand"
              size="lg"
              className="min-h-[52px] w-full sm:w-auto"
              disabled={busy || blocked || !justification.trim()}
              onClick={onReview}
            >
              Apply review decision
            </Button>
          </div>
        </Stack>
      </Stack>
    </Card>
  );
}

export default EscalationReviewCard;
