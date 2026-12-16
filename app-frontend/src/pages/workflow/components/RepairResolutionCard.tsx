import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, Card, Group, NativeSelect, Stack, Textarea, Title } from '@mantine/core';
import type { WorkflowRepairRequest } from '@api/model';
import { PhotoCapture, type Photo } from '../PhotoCapture';

export interface RepairResolutionCardProps {
  repairDecision?: WorkflowRepairRequest['decision'];
  onRepairDecisionChange?: (decision: WorkflowRepairRequest['decision']) => void;
  justification?: string;
  onJustificationChange?: (justification: string) => void;
  finalPhotos?: Photo[];
  onFinalPhotosChange?: React.Dispatch<React.SetStateAction<Photo[]>>;
  busy: boolean;
  blocked: boolean;
  onRepair: (
    repairDecision: WorkflowRepairRequest['decision'],
    justification: string,
    finalPhotos: Photo[],
  ) => void;
}

export function RepairResolutionCard({
  repairDecision: controlledRepairDecision,
  onRepairDecisionChange,
  justification: controlledJustification,
  onJustificationChange,
  finalPhotos: controlledFinalPhotos,
  onFinalPhotosChange,
  busy,
  blocked,
  onRepair,
}: RepairResolutionCardProps) {
  const { t } = useTranslation();
  const [internalRepairDecision, setInternalRepairDecision] =
    useState<WorkflowRepairRequest['decision']>('REPAIR_DONE');
  const [internalJustification, setInternalJustification] = useState('');
  const [internalFinalPhotos, setInternalFinalPhotos] = useState<Photo[]>([]);

  const repairDecision = controlledRepairDecision ?? internalRepairDecision;
  const justification = controlledJustification ?? internalJustification;
  const finalPhotos = controlledFinalPhotos ?? internalFinalPhotos;

  const handleDecisionChange = (d: WorkflowRepairRequest['decision']) => {
    setInternalRepairDecision(d);
    onRepairDecisionChange?.(d);
    setInternalFinalPhotos([]);
    onFinalPhotosChange?.([]);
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
          Repair Resolution
        </Title>
        <Stack gap="md">
          <NativeSelect
            label={t('repair.decision')}
            id="repair-decision"
            size="md"
            value={repairDecision}
            onChange={(e) =>
              handleDecisionChange(e.target.value as WorkflowRepairRequest['decision'])
            }
          >
            <option value="REPAIR_DONE">{t('repair.complete')}</option>
            <option value="HOLD">{t('repair.cancel')}</option>
            <option value="SCRAP_DEVICE">{t('repair.scrap')}</option>
          </NativeSelect>

          <Textarea
            label={t('repair.justification')}
            id="repair-justification"
            size="md"
            minRows={3}
            placeholder="Enter repair details and actions taken"
            value={justification}
            onChange={(e) => handleJustificationChange(e.target.value)}
          />

          {repairDecision === 'SCRAP_DEVICE' && (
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
              onClick={() => onRepair(repairDecision, justification, finalPhotos)}
            >
              {t('repair.apply')}
            </Button>
          </Group>
        </Stack>
      </Stack>
    </Card>
  );
}

export default RepairResolutionCard;
