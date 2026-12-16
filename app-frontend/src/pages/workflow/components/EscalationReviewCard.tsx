import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, Card, Group, NativeSelect, Stack, Textarea, Title } from '@mantine/core';
import type { WorkflowReviewRequest } from '@api/model';
import { PhotoCapture, type Photo } from '../PhotoCapture';

export interface EscalationReviewCardProps {
  decision?: WorkflowReviewRequest['decision'];
  onDecisionChange?: (decision: WorkflowReviewRequest['decision']) => void;
  justification?: string;
  onJustificationChange?: (justification: string) => void;
  finalPhotos?: Photo[];
  onFinalPhotosChange?: React.Dispatch<React.SetStateAction<Photo[]>>;
  busy: boolean;
  blocked: boolean;
  onReview: (
    decision: WorkflowReviewRequest['decision'],
    justification: string,
    finalPhotos: Photo[],
  ) => void;
}

export function EscalationReviewCard({
  decision: controlledDecision,
  onDecisionChange,
  justification: controlledJustification,
  onJustificationChange,
  finalPhotos: controlledFinalPhotos,
  onFinalPhotosChange,
  busy,
  blocked,
  onReview,
}: EscalationReviewCardProps) {
  const { t } = useTranslation();
  const [internalDecision, setInternalDecision] =
    useState<WorkflowReviewRequest['decision']>('RESUME');
  const [internalJustification, setInternalJustification] = useState('');
  const [internalFinalPhotos, setInternalFinalPhotos] = useState<Photo[]>([]);

  const decision = controlledDecision ?? internalDecision;
  const justification = controlledJustification ?? internalJustification;
  const finalPhotos = controlledFinalPhotos ?? internalFinalPhotos;

  const handleDecisionChange = (d: WorkflowReviewRequest['decision']) => {
    setInternalDecision(d);
    onDecisionChange?.(d);
  };

  const handleJustificationChange = (j: string) => {
    setInternalJustification(j);
    onJustificationChange?.(j);
  };

  const handleFinalPhotosChange: React.Dispatch<React.SetStateAction<Photo[]>> = (action) => {
    setInternalFinalPhotos(action);
    onFinalPhotosChange?.(action);
  };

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
            onChange={(e) =>
              handleDecisionChange(e.target.value as WorkflowReviewRequest['decision'])
            }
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
            onChange={(e) => handleJustificationChange(e.target.value)}
          />

          {['SCRAP_DEVICE', 'TERMINATE'].includes(decision) && (
            <PhotoCapture
              label={t('photo.final')}
              photos={finalPhotos}
              onChange={handleFinalPhotosChange}
              disabled={busy || blocked}
            />
          )}

          <Group>
            <Button
              type="button"
              color="brand"
              size="lg"
              mih={52}
              w={{ base: '100%', sm: 'auto' }}
              disabled={busy || blocked || !justification.trim()}
              onClick={() => onReview(decision, justification, finalPhotos)}
            >
              Apply review decision
            </Button>
          </Group>
        </Stack>
      </Stack>
    </Card>
  );
}

export default EscalationReviewCard;
