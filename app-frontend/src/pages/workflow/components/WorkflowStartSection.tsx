import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  Alert,
  Button,
  Card,
  Group,
  Paper,
  Select,
  Stack,
  Switch,
  Text,
  TextInput,
  Title,
} from '@mantine/core';
import { PhotoCapture } from '../PhotoCapture';
import { useWorkflowStart } from '../hooks/useWorkflowStart';
import tone from '../tone.module.css';

export function WorkflowStartSection() {
  const { t } = useTranslation();
  const {
    availableOnly,
    setAvailableOnly,
    deviceTypes,
    searchError,
    loadDeviceTypes,
    loadingTypes,
    deviceTypeId,
    setDeviceTypeId,
    deviceIdentifier,
    setDeviceIdentifier,
    intakePhotos,
    setIntakePhotos,
    availability,
    pendingStart,
    busy,
    error,
    retryAvailability,
    start,
    restartIntake,
  } = useWorkflowStart();

  return (
    <Stack gap="md">
      <Card withBorder shadow="sm" radius="md" p="xl">
        <Stack gap="md">
          <Stack gap={4}>
            <Title order={2} size="h3">
              Start New Workflow
            </Title>
            <Text size="sm" c="dimmed">
              Select a device type, verify workflow availability, and enter the device identifier to
              begin.
            </Text>
          </Stack>

          {error && (
            <Alert color="danger" variant="light">
              {error}
            </Alert>
          )}

          <Stack gap="xs">
            <Switch
              label={t(
                'workflow.availableOnly',
                'Only show device types with published configuration',
              )}
              checked={availableOnly}
              onChange={(e) => setAvailableOnly(e.currentTarget.checked)}
            />

            <Select
              label={t('configuration.deviceType', 'Device type')}
              id="device-type-select"
              placeholder="Select device type..."
              searchable
              clearable
              size="md"
              disabled={loadingTypes || !!pendingStart}
              value={deviceTypeId || null}
              onChange={(val) => setDeviceTypeId(val ?? '')}
              data={deviceTypes
                .filter((type) => Number.isSafeInteger(type.id) && type.id! > 0)
                .map((type) => ({
                  value: String(type.id),
                  label: type.displayName || `Device type ${type.id}`,
                }))}
            />
            {searchError && (
              <Group gap="xs" align="center">
                <Text role="alert" size="sm" fw={500} c="danger">
                  {searchError}
                </Text>
                <Button
                  type="button"
                  variant="subtle"
                  size="xs"
                  onClick={() => void loadDeviceTypes()}
                >
                  Retry
                </Button>
              </Group>
            )}
          </Stack>

          {!pendingStart && deviceTypeId && availability?.id === deviceTypeId && (
            <Stack gap="xs">
              {availability.status === 'pending' && (
                <Text role="status" size="sm" c="dimmed">
                  Checking workflow availability…
                </Text>
              )}
              {availability.status === 'unavailable' && (
                <Text role="status" size="sm" className={tone.text} mod={{ tone: 'warning' }}>
                  No workflow is available for this device type.
                </Text>
              )}
              {availability.status === 'error' && (
                <Text role="alert" size="sm" fw={500} c="danger">
                  Could not check workflow availability. Check your connection and try again.
                </Text>
              )}
              {(availability.status === 'error' || availability.status === 'unavailable') && (
                <Group>
                  <Button
                    type="button"
                    variant="light"
                    size="sm"
                    color="brand"
                    mih={38}
                    onClick={retryAvailability}
                  >
                    Retry availability
                  </Button>
                </Group>
              )}
            </Stack>
          )}

          <TextInput
            label="Device identifier"
            id="device-identifier"
            placeholder="e.g. Serial number or barcode"
            size="md"
            disabled={!!pendingStart}
            value={deviceIdentifier}
            onChange={(e) => setDeviceIdentifier(e.target.value)}
          />

          <PhotoCapture
            label={t('photoIntake')}
            photos={intakePhotos}
            onChange={setIntakePhotos}
            disabled={busy || !!pendingStart}
          />

          {pendingStart === 'unrecoverable' ? (
            <Alert color="danger" variant="light">
              {t('photo.startUnreadable')}
            </Alert>
          ) : (
            pendingStart && (
              <Paper withBorder p="sm" className={tone.panel} mod={{ tone: 'warning' }}>
                <Text size="sm" fw={500}>
                  {t('photo.startPending', {
                    device: pendingStart.deviceIdentifier,
                    type: pendingStart.deviceTypeId,
                  })}
                </Text>
              </Paper>
            )
          )}

          <Group>
            <Button
              type="button"
              size="lg"
              color="brand"
              mih={52}
              w={{ base: '100%', sm: 'auto' }}
              disabled={
                busy ||
                pendingStart === 'unrecoverable' ||
                (!pendingStart &&
                  (!deviceIdentifier.trim() ||
                    !deviceTypes.some((type) => String(type.id) === deviceTypeId) ||
                    availability?.id !== deviceTypeId ||
                    availability.status !== 'available'))
              }
              onClick={() => void start()}
            >
              {pendingStart && pendingStart !== 'unrecoverable'
                ? t('photo.retryStart')
                : 'Start workflow'}
            </Button>
            <Button
              component={Link}
              to="/"
              type="button"
              size="lg"
              variant="default"
              mih={52}
              w={{ base: '100%', sm: 'auto' }}
            >
              {t('cancel', 'Cancel')}
            </Button>
            {pendingStart && (
              <Button
                type="button"
                size="lg"
                variant="light"
                color="danger"
                mih={52}
                w={{ base: '100%', sm: 'auto' }}
                disabled={busy}
                onClick={() => void restartIntake()}
              >
                {t('photo.restartStart')}
              </Button>
            )}
          </Group>
        </Stack>
      </Card>
    </Stack>
  );
}

export default WorkflowStartSection;
