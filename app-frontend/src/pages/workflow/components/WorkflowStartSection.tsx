import { useTranslation } from 'react-i18next';
import { Card, Group, NativeSelect, Stack, Text, TextInput, Title } from '@mantine/core';
import { Button } from './WorkflowButton';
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
          <div>
            <Title order={2} size="h3" mb={4}>
              Start New Workflow
            </Title>
            <Text size="sm" c="dimmed">
              Search for device types, verify workflow availability, and enter the device identifier to begin.
            </Text>
          </div>

          {error && (
            <p role="alert" className="text-sm font-medium text-red-700 bg-red-50 p-3 rounded-md border border-red-200">
              {error}
            </p>
          )}

          <div>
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
              <p role="alert" className="text-sm font-medium text-red-600 mt-2">
                {searchError}
              </p>
            )}
          </div>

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
                <p role="status" className="text-sm text-slate-500">
                  Checking workflow availability…
                </p>
              )}
              {availability.status === 'unavailable' && (
                <p role="status" className="text-sm text-amber-700">
                  No workflow is available for this device type.
                </p>
              )}
              {availability.status === 'error' && (
                <p role="alert" className="text-sm font-medium text-red-600">
                  Could not check workflow availability. Check your connection and try again.
                </p>
              )}
              {(availability.status === 'error' || availability.status === 'unavailable') && (
                <div>
                  <Button type="button" variant="light" size="sm" color="brand" className="min-h-[38px]" onClick={retryAvailability}>
                    Retry availability
                  </Button>
                </div>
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
            <p role="alert" className="text-sm font-medium text-red-700 bg-red-50 p-3 rounded-md border border-red-200">
              {t('photo.startUnreadable')}
            </p>
          ) : (
            pendingStart && (
              <p className="text-sm font-medium text-amber-800 bg-amber-50 p-3 rounded-md border border-amber-200">
                {t('photo.startPending', { device: pendingStart.deviceIdentifier, type: pendingStart.deviceTypeId })}
              </p>
            )
          )}

          <div>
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
          </div>
        </Stack>
      </Card>

      <Card withBorder shadow="sm" radius="md" p="xl">
        <Stack gap="sm">
          <div>
            <Title order={3} size="h4" mb={2}>
              Resume Existing Job
            </Title>
            <Text size="sm" c="dimmed">
              Already working on a device? Enter the numeric Job ID to jump directly to its workbench.
            </Text>
          </div>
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
