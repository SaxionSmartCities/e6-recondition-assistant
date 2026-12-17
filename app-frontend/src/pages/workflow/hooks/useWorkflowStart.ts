import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import axios from 'axios';
import { useTranslation } from 'react-i18next';
import type { DeviceType } from '@api/model';
import { workflowService } from '../../../services/workflow.service';
import { deviceTypesService } from '../../../services/device-types.service';
import type { Photo } from '../PhotoCapture';
import { deletePhoto } from '../photoStore';
import {
  parseJobId,
  PhotoError,
  readPendingStart,
  restorePhoto,
  savePhoto,
  START_PENDING,
  type PendingStart,
} from '../workflowStorage';

export interface UseWorkflowStartReturn {
  availableOnly: boolean;
  setAvailableOnly: (value: boolean) => void;
  deviceTypes: DeviceType[];
  setDeviceTypes: React.Dispatch<React.SetStateAction<DeviceType[]>>;
  searchError: string;
  loadDeviceTypes: (isAvailableOnly?: boolean) => Promise<void>;
  loadingTypes: boolean;
  deviceTypeId: string;
  setDeviceTypeId: (id: string) => void;
  deviceIdentifier: string;
  setDeviceIdentifier: (identifier: string) => void;
  intakePhotos: Photo[];
  setIntakePhotos: React.Dispatch<React.SetStateAction<Photo[]>>;
  resumeId: string;
  setResumeId: (resumeId: string) => void;
  availability: { id: string; status: 'pending' | 'available' | 'unavailable' | 'error' } | null;
  pendingStart: PendingStart | 'unrecoverable' | null;
  busy: boolean;
  error: string;
  setError: (error: string) => void;

  retryAvailability: () => void;
  start: () => Promise<void>;
  restartIntake: () => Promise<void>;
  openResumeJob: () => void;
}

export function useWorkflowStart(): UseWorkflowStartReturn {
  const { t } = useTranslation();
  const navigate = useNavigate();

  const errorText = useCallback(
    (error: unknown): string => {
      if (error instanceof PhotoError) return t(error.key);
      if (axios.isAxiosError(error)) {
        const status = error.response?.status;
        if (status === 409) return t('photo.stale');
        if (status === 404) return t('photo.notFound');
        if (status && status >= 400 && status < 500) return t('photo.rejected', { status });
      }
      return t('photo.networkError');
    },
    [t],
  );

  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [loadingTypes, setLoadingTypes] = useState(false);
  const [deviceTypeId, setDeviceTypeId] = useState('');
  const [deviceIdentifier, setDeviceIdentifier] = useState('');
  const [intakePhotos, setIntakePhotos] = useState<Photo[]>([]);
  const [availableOnly, setAvailableOnly] = useState(true);
  const [deviceTypes, setDeviceTypes] = useState<DeviceType[]>([]);
  const [searchError, setSearchError] = useState('');
  const [resumeId, setResumeId] = useState('');
  const [pendingStart, setPendingStart] = useState<PendingStart | 'unrecoverable' | null>(
    readPendingStart,
  );
  const [availabilityResult, setAvailabilityResult] = useState<{
    id: string;
    status: 'available' | 'unavailable' | 'error';
    retry: number;
  } | null>(null);
  const [availabilityRetry, setAvailabilityRetry] = useState(0);

  const flightRef = useRef(false);

  const availability =
    !deviceTypeId || pendingStart
      ? null
      : availabilityResult?.id === deviceTypeId && availabilityResult.retry === availabilityRetry
        ? { id: deviceTypeId, status: availabilityResult.status }
        : { id: deviceTypeId, status: 'pending' as const };

  useEffect(() => {
    if (!deviceTypeId || pendingStart) return;
    let active = true;
    void workflowService
      .availability(Number(deviceTypeId))
      .then((result) => {
        if (active)
          setAvailabilityResult({
            id: deviceTypeId,
            status: result.available ? 'available' : 'unavailable',
            retry: availabilityRetry,
          });
      })
      .catch(() => {
        if (active)
          setAvailabilityResult({ id: deviceTypeId, status: 'error', retry: availabilityRetry });
      });
    return () => {
      active = false;
    };
  }, [deviceTypeId, pendingStart, availabilityRetry]);

  useEffect(() => {
    const sync = (event: StorageEvent) => {
      if (event.key === START_PENDING || event.key === null) {
        setPendingStart(readPendingStart());
      }
    };
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, []);

  const loadDeviceTypes = useCallback(
    async (isAvailableOnly = availableOnly) => {
      setSearchError('');
      setLoadingTypes(true);
      try {
        const types = await deviceTypesService.searchDeviceTypes(
          undefined,
          undefined,
          isAvailableOnly,
        );
        setDeviceTypes(types);
        setDeviceTypeId((current) => (types.some((t) => String(t.id) === current) ? current : ''));
      } catch {
        setDeviceTypes([]);
        setDeviceTypeId('');
        setSearchError('Device type search is unavailable. Try again when connected.');
      } finally {
        setLoadingTypes(false);
      }
    },
    [availableOnly],
  );

  useEffect(() => {
    void loadDeviceTypes(availableOnly);
  }, [availableOnly, loadDeviceTypes]);

  const retryAvailability = () => {
    setAvailabilityRetry((value) => value + 1);
  };

  const start = async () => {
    if (flightRef.current) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      if (!navigator.locks || !crypto.randomUUID) throw new PhotoError('photo.startUnsupported');
      await navigator.locks.request(START_PENDING, { ifAvailable: true }, async (lock) => {
        if (!lock) {
          setError(t('photo.startBusy'));
          return;
        }
        let request = readPendingStart();
        setPendingStart(request);
        if (request === 'unrecoverable') {
          setError(t('photo.startUnreadable'));
          return;
        }
        if (!request) {
          if (
            !deviceTypes.some((type) => String(type.id) === deviceTypeId) ||
            !deviceIdentifier.trim() ||
            availability?.id !== deviceTypeId ||
            availability.status !== 'available'
          )
            return;
          const photos = await Promise.all(intakePhotos.map(savePhoto));
          request = {
            deviceTypeId: Number(deviceTypeId),
            deviceIdentifier: deviceIdentifier.trim(),
            idempotencyToken: crypto.randomUUID(),
            ...(photos.length ? { intakePhotos: photos } : {}),
          };
          localStorage.setItem(START_PENDING, JSON.stringify(request));
          setPendingStart(request);
        }
        if (request.intakePhotos?.length && !request.intakeStaged) {
          try {
            for (const photo of request.intakePhotos)
              await workflowService.stageIntake(
                photo.id,
                request.idempotencyToken,
                await restorePhoto(photo),
              );
            request = { ...request, intakeStaged: true };
            localStorage.setItem(START_PENDING, JSON.stringify(request));
            setPendingStart(request);
          } catch (e) {
            const status = axios.isAxiosError(e) ? e.response?.status : undefined;
            if (status && [400, 403, 404, 422].includes(status)) {
              localStorage.removeItem(START_PENDING);
              setPendingStart(null);
              for (const photo of request.intakePhotos ?? [])
                if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
            }
            setError(errorText(e));
            return;
          }
        }
        try {
          const { intakePhotos: photos, intakeStaged: _staged, ...startRequest } = request;
          const result = await workflowService.start({
            ...startRequest,
            ...(photos?.length
              ? { intakeEvidenceIds: photos.map((photo) => photo.id) as unknown as Set<string> }
              : {}),
          });
          localStorage.removeItem(START_PENDING);
          setPendingStart(null);
          for (const photo of photos ?? [])
            if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
          navigate(`/workflow-jobs/${result.jobId}`);
        } catch (e) {
          const status = axios.isAxiosError(e) ? e.response?.status : undefined;
          if (status && [400, 403, 404, 422].includes(status)) {
            localStorage.removeItem(START_PENDING);
            setPendingStart(null);
            for (const photo of request.intakePhotos ?? [])
              if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
          }
          setError(status === 409 ? t('photo.startConflict') : errorText(e));
        }
      });
    } catch (e) {
      setError(e instanceof PhotoError ? t(e.key) : t('photo.startStorageError'));
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const restartIntake = async () => {
    if (flightRef.current) return;
    flightRef.current = true;
    setBusy(true);
    setError('');
    try {
      if (!navigator.locks) throw new PhotoError('photo.startUnsupported');
      await navigator.locks.request(START_PENDING, { ifAvailable: true }, async (lock) => {
        if (!lock) {
          setError(t('photo.startBusy'));
          return;
        }
        const request = readPendingStart();
        if (request && request !== 'unrecoverable' && request.intakePhotos) {
          for (const photo of request.intakePhotos) {
            if (photo.storageKey) void deletePhoto(photo.storageKey).catch(() => {});
          }
        }
        localStorage.removeItem(START_PENDING);
        setPendingStart(null);
        setIntakePhotos([]);
      });
    } catch (e) {
      setError(e instanceof PhotoError ? t(e.key) : t('photo.startStorageError'));
    } finally {
      flightRef.current = false;
      setBusy(false);
    }
  };

  const openResumeJob = () => {
    const parsed = parseJobId(resumeId);
    if (parsed !== undefined) {
      navigate(`/workflow-jobs/${parsed}`);
    }
  };

  return {
    availableOnly,
    setAvailableOnly,
    deviceTypes,
    setDeviceTypes,
    searchError,
    loadDeviceTypes,
    loadingTypes,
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
    setError,

    retryAvailability,
    start,
    restartIntake,
    openResumeJob,
  };
}
