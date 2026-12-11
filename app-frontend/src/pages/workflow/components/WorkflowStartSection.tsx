import { useTranslation } from 'react-i18next';
import { Alert, Button, Card, Group, NativeSelect, Paper, Stack, Text, TextInput, Title } from '@mantine/core';
import { PhotoCapture } from '../PhotoCapture';
import { parseJobId } from '../workflowStorage';
import { useWorkflowStart } from '../hooks/useWorkflowStart';

export function WorkflowStartSection() {
  const { t } = useTranslation();
  const {
    search,
    setSearch,
    deviceTypes,
    searchError,
    deviceTypeId,
    setDeviceTypeId,
    deviceIdentifier,
    setDeviceIdentifier,
    intakePhotos,
    setIntakePhotos,
    resumeId,
    setResumeId,
    availability,
    pendingStart,
    busy,
    error,
    searchDevices,
    retryAvailability,
    start,
    openResumeJob,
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
              Search for device types, verify workflow availability, and enter the device identifier to begin.
            </Text>
          </Stack>

          {error && (
            <Alert color="danger" variant="light">
              {error}
            </Alert>
          )}

          <Stack gap="xs">
            <Group align="flex-end" gap="sm">
              <TextInput
                label="Search device types"
                id="search-device-types"
                placeholder="e.g. Vacuum, Laptop"
                size="md"
                disabled={!!pendingStart}
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                style={{ flex: 1 }}
              />
              <Button
                type="button"
                size="md"
                className="min-h-[44px]"
                disabled={busy || !!pendingStart}
                onClick={() => void searchDevices()}
              >
                Search
              </Button>
            </Group>
            {searchError && (
              <Text role="alert" size="sm" fw={500} c="danger.6">
                {searchError}
              </Text>
            )}
          </Stack>

          <NativeSelect
            label="Device type"
            id="device-type-select"
            size="md"
            disabled={busy || !!pendingStart}
            value={deviceTypeId}
            onChange={(e) => {
              setDeviceTypeId(e.target.value);
            }}
          >
            <option value="">Select device type...</option>
            {deviceTypes
              .filter((type) => Number.isSafeInteger(type.id) && type.id! > 0)
              .map((type) => (
                <option key={type.id} value={type.id}>
                  {type.displayName || `Device type ${type.id}`}
                </option>
              ))}
          </NativeSelect>

          {!pendingStart && deviceTypeId && availability?.id === deviceTypeId && (
            <Stack gap="xs">
              {availability.status === 'pending' && (
                <Text role="status" size="sm" c="dimmed">
                  Checking workflow availability…
                </Text>
              )}
              {availability.status === 'unavailable' && (
                <Text role="status" size="sm" c="warning.7">
                  No workflow is available for this device type.
                </Text>
              )}
              {availability.status === 'error' && (
                <Text role="alert" size="sm" fw={500} c="danger.6">
                  Could not check workflow availability. Check your connection and try again.
                </Text>
              )}
              {(availability.status === 'error' || availability.status === 'unavailable') && (
                <Group>
                  <Button type="button" variant="light" size="sm" color="brand" mih={38} onClick={retryAvailability}>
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

          <PhotoCapture label={t('photoIntake')} photos={intakePhotos} onChange={setIntakePhotos} disabled={busy || !!pendingStart} />

          {pendingStart === 'unrecoverable' ? (
            <Alert color="danger" variant="light">
              {t('photo.startUnreadable')}
            </Alert>
          ) : (
            pendingStart && (
              <Paper withBorder p="sm" bg="warning.0" style={{ borderColor: 'var(--mantine-color-warning-2)' }}>
                <Text size="sm" fw={500} c="warning.8">
                  {t('photo.startPending', { device: pendingStart.deviceIdentifier, type: pendingStart.deviceTypeId })}
                </Text>
              </Paper>
            )
          )}

          <Group>
            <Button
              type="button"
              size="lg"
              color="brand"
              className="min-h-[52px] w-full sm:w-auto"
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
              {pendingStart && pendingStart !== 'unrecoverable' ? t('photo.retryStart') : 'Start workflow'}
            </Button>
          </Group>
        </Stack>
      </Card>

      <Card withBorder shadow="sm" radius="md" p="xl">
        <Stack gap="sm">
          <Stack gap={2}>
            <Title order={3} size="h4">
              Resume Existing Job
            </Title>
            <Text size="sm" c="dimmed">
              Already working on a device? Enter the numeric Job ID to jump directly to its workbench.
            </Text>
          </Stack>
          <Group align="flex-end" gap="sm">
            <TextInput
              label="Resume job ID"
              id="resume-job-id"
              placeholder="e.g. 42"
              size="md"
              value={resumeId}
              onChange={(e) => setResumeId(e.target.value)}
              style={{ flex: 1 }}
            />
            <Button
              type="button"
              variant="outline"
              color="brand"
              size="md"
              className="min-h-[44px]"
              disabled={parseJobId(resumeId) === undefined}
              onClick={openResumeJob}
            >
              Open workflow
            </Button>
          </Group>
        </Stack>
      </Card>
    </Stack>
  );
}

export default WorkflowStartSection;
