import { useTranslation } from 'react-i18next';
import { Card, NativeSelect, Stack, Textarea, Title } from '@mantine/core';
import { Button } from './WorkflowButton';
import type { WorkflowRepairRequest } from '@api/model';
import { PhotoCapture, type Photo } from '../PhotoCapture';

export interface RepairResolutionCardProps {
  repairDecision: WorkflowRepairRequest['decision'];
  onRepairDecisionChange: (decision: WorkflowRepairRequest['decision']) => void;
  justification: string;
  onJustificationChange: (justification: string) => void;
  finalPhotos: Photo[];
  onFinalPhotosChange: React.Dispatch<React.SetStateAction<Photo[]>>;
  busy: boolean;
  blocked: boolean;
  onRepair: () => void;
}

export function RepairResolutionCard({
  repairDecision,
  onRepairDecisionChange,
  justification,
  onJustificationChange,
  finalPhotos,
  onFinalPhotosChange,
  busy,
  blocked,
  onRepair,
}: RepairResolutionCardProps) {
  const { t } = useTranslation();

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
            onChange={(e) => {
              onRepairDecisionChange(e.target.value as WorkflowRepairRequest['decision']);
              onFinalPhotosChange([]);
            }}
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
            onChange={(e) => onJustificationChange(e.target.value)}
          />

          {repairDecision === 'SCRAP_DEVICE' && (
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
              onClick={onRepair}
            >
              {t('repair.apply')}
            </Button>
          </div>
        </Stack>
      </Stack>
    </Card>
  );
}

export default RepairResolutionCard;
