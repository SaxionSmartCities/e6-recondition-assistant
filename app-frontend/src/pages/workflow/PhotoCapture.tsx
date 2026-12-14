import { useCallback, useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import classes from './PhotoCapture.module.css';
import {
  Alert,
  Box,
  Button,
  Fieldset,
  Group,
  Loader,
  Modal,
  NativeSelect,
  Paper,
  Stack,
  Text,
  ThemeIcon,
} from '@mantine/core';
import { CameraIcon } from '@heroicons/react/24/outline';

export type Photo = { id: string; file: File; revision?: number; path?: string };

const ACCEPTED_TYPES = ['image/jpeg', 'image/png'];
const MAX_SIZE = 5 * 1024 * 1024;
/* Hidden visually but still reachable by screen readers and the label (same rules as Mantine's VisuallyHidden). */
const VISUALLY_HIDDEN: React.CSSProperties = {
  position: 'absolute',
  width: 1,
  height: 1,
  padding: 0,
  margin: -1,
  overflow: 'hidden',
  clip: 'rect(0, 0, 0, 0)',
  whiteSpace: 'nowrap',
  border: 0,
};

export interface CameraCaptureModalProps {
  opened: boolean;
  onClose: () => void;
  onPhotoCaptured: (photo: Photo) => void;
}

interface CameraCaptureModalInnerProps {
  onClose: () => void;
  onPhotoCaptured: (photo: Photo) => void;
}

function CameraCaptureModalInner({ onClose, onPhotoCaptured }: CameraCaptureModalInnerProps) {
  const { t } = useTranslation();
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const previewUrlRef = useRef<string | null>(null);
  const [streamActive, setStreamActive] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [devices, setDevices] = useState<MediaDeviceInfo[]>([]);
  const [selectedDeviceId, setSelectedDeviceId] = useState<string>('');
  const [capturedImage, setCapturedImage] = useState<{ blob: Blob; url: string } | null>(null);

  const stopCameraTracks = useCallback(() => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
  }, []);

  const startCamera = useCallback(
    async (deviceId?: string) => {
      setLoading(true);
      setError(null);
      stopCameraTracks();
      setStreamActive(false);

      try {
        if (!navigator?.mediaDevices?.getUserMedia) {
          throw new Error('Camera not supported');
        }

        const constraints: MediaStreamConstraints = {
          video: deviceId
            ? { deviceId: { exact: deviceId } }
            : { facingMode: { ideal: 'environment' } },
          audio: false,
        };

        const stream = await navigator.mediaDevices.getUserMedia(constraints);
        streamRef.current = stream;

        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          try {
            await videoRef.current.play();
          } catch {
            // Ignored if play is aborted
          }
        }
        setStreamActive(true);

        if (navigator.mediaDevices.enumerateDevices) {
          const allDevices = await navigator.mediaDevices.enumerateDevices();
          const videoInputs = allDevices.filter((d) => d.kind === 'videoinput');
          setDevices(videoInputs);
          if (!deviceId && videoInputs.length > 0) {
            const track = stream.getVideoTracks()[0];
            const settings = track?.getSettings?.();
            if (settings?.deviceId) {
              setSelectedDeviceId(settings.deviceId);
            } else {
              setSelectedDeviceId(videoInputs[0].deviceId);
            }
          }
        }
      } catch {
        setError(t('photo.cameraUnavailable'));
      } finally {
        setLoading(false);
      }
    },
    [stopCameraTracks, t]
  );

  useEffect(() => {
    void startCamera();
    return () => {
      stopCameraTracks();
      if (previewUrlRef.current) {
        URL.revokeObjectURL(previewUrlRef.current);
        previewUrlRef.current = null;
      }
    };
  }, [startCamera, stopCameraTracks]);

  const handleDeviceChange = (newDeviceId: string) => {
    setSelectedDeviceId(newDeviceId);
    void startCamera(newDeviceId);
  };

  const handleCapture = () => {
    const video = videoRef.current;
    if (!video) return;

    const width = video.videoWidth || 640;
    const height = video.videoHeight || 480;

    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    ctx.drawImage(video, 0, 0, width, height);

    const onBlobReady = (blob: Blob | null) => {
      if (!blob) return;
      if (previewUrlRef.current) {
        URL.revokeObjectURL(previewUrlRef.current);
      }
      const url = URL.createObjectURL(blob);
      previewUrlRef.current = url;
      setCapturedImage({ blob, url });
      stopCameraTracks();
      setStreamActive(false);
    };

    if (canvas.toBlob) {
      canvas.toBlob(onBlobReady, 'image/jpeg', 0.9);
    } else {
      const dataUrl = canvas.toDataURL?.('image/jpeg', 0.9) ?? '';
      const blob = new Blob([dataUrl], { type: 'image/jpeg' });
      onBlobReady(blob);
    }
  };

  const handleRetake = () => {
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current);
      previewUrlRef.current = null;
    }
    setCapturedImage(null);
    void startCamera(selectedDeviceId);
  };

  const handleUsePhoto = () => {
    if (!capturedImage) return;
    const now = new Date();
    const timestamp = now.getTime();
    const filename = `camera_${timestamp}.jpg`;
    const file = new File([capturedImage.blob], filename, {
      type: 'image/jpeg',
      lastModified: timestamp,
    });

    onPhotoCaptured({ id: crypto.randomUUID(), file });
    onClose();
  };

  return (
    <Stack gap="md">
      {error ? (
        <Alert color="danger" title={t('photo.cameraUnavailable')}>
          <Stack gap="xs">
            <Group justify="flex-end">
              <Button size="xs" variant="default" onClick={() => void startCamera(selectedDeviceId)}>
                {t('preview.retry')}
              </Button>
            </Group>
          </Stack>
        </Alert>
      ) : capturedImage ? (
        <Stack gap="md" align="center">
          <Box
            style={{
              width: '100%',
              maxHeight: '60vh',
              display: 'flex',
              justifyContent: 'center',
              backgroundColor: 'var(--mantine-color-black)',
              borderRadius: 'var(--mantine-radius-sm)',
              overflow: 'hidden',
            }}
          >
            <img
              src={capturedImage.url}
              alt={t('photo.takePhoto')}
              style={{
                maxWidth: '100%',
                maxHeight: '60vh',
                objectFit: 'contain',
              }}
            />
          </Box>
          <Group justify="space-between" style={{ width: '100%' }}>
            <Button type="button" variant="default" onClick={handleRetake}>
              {t('photo.retake')}
            </Button>
            <Button type="button" color="brand" onClick={handleUsePhoto}>
              {t('photo.usePhoto')}
            </Button>
          </Group>
        </Stack>
      ) : (
        <Stack gap="md">
          {devices.length > 1 && (
            <NativeSelect
              label={t('photo.switchCamera')}
              value={selectedDeviceId}
              onChange={(e) => handleDeviceChange(e.currentTarget.value)}
              data={devices.map((d, index) => ({
                value: d.deviceId,
                label: d.label || `${t('photo.camera')} ${index + 1}`,
              }))}
            />
          )}
          <Box
            style={{
              position: 'relative',
              width: '100%',
              minHeight: 240,
              maxHeight: '60vh',
              backgroundColor: 'var(--mantine-color-black)',
              borderRadius: 'var(--mantine-radius-sm)',
              overflow: 'hidden',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            {loading && (
              <Stack align="center" gap="xs">
                <Loader color="brand" />
                <Text size="sm" c="white">
                  {t('photo.cameraLoading')}
                </Text>
              </Stack>
            )}
            <video
              ref={videoRef}
              autoPlay
              playsInline
              muted
              aria-label={t('photo.takePhoto')}
              style={{
                width: '100%',
                maxHeight: '60vh',
                objectFit: 'contain',
                display: loading ? 'none' : 'block',
              }}
            />
          </Box>
          <Group justify="space-between">
            <Button type="button" variant="default" onClick={onClose}>
              {t('cancel')}
            </Button>
            <Button
              type="button"
              color="brand"
              leftSection={<CameraIcon style={{ width: 18, height: 18 }} />}
              onClick={handleCapture}
              disabled={loading || !streamActive}
            >
              {t('photo.capture')}
            </Button>
          </Group>
        </Stack>
      )}
    </Stack>
  );
}

export function CameraCaptureModal({ opened, onClose, onPhotoCaptured }: CameraCaptureModalProps) {
  const { t } = useTranslation();

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={<Text fw={600}>{t('photo.takePhoto')}</Text>}
      size="lg"
      centered
    >
      {opened && (
        <CameraCaptureModalInner
          onClose={onClose}
          onPhotoCaptured={onPhotoCaptured}
        />
      )}
    </Modal>
  );
}

export function PhotoCapture({ label, photos, onChange, disabled }: {
  label: string; photos: Photo[]; onChange: (photos: Photo[]) => void; disabled: boolean;
}) {
  const { t } = useTranslation();
  const [invalid, setInvalid] = useState(false);
  const [cameraOpened, setCameraOpened] = useState(false);

  return (
    <Fieldset legend={label} disabled={disabled} variant="default" p="sm">
      <Stack gap="sm">
        <Group gap="xs">
          <Button
            type="button"
            variant="light"
            color="brand"
            size="sm"
            leftSection={<CameraIcon style={{ width: 16, height: 16 }} />}
            disabled={disabled}
            onClick={() => setCameraOpened(true)}
          >
            {t('photo.takePhoto')}
          </Button>
        </Group>

        {/* A native file input inside a label keeps the accessible name, camera capture and constraint validation. */}
        <Paper
          component="label"
          withBorder
          p="sm"
          className={classes.surface}
          mih={52}
          display="flex"
          style={{
            alignItems: 'center',
            justifyContent: 'center',
            borderStyle: 'dashed',
            borderWidth: 2,
            cursor: disabled ? 'not-allowed' : 'pointer',
            opacity: disabled ? 0.5 : 1,
          }}
        >
          <Text size="sm" fw={500}>{t('photo.select')}</Text>
          <input
            type="file"
            accept={ACCEPTED_TYPES.join(',')}
            capture="environment"
            multiple
            style={VISUALLY_HIDDEN}
            disabled={disabled}
            onChange={(event) => {
              const files = Array.from(event.target.files ?? []);
              if (files.some((file) => !ACCEPTED_TYPES.includes(file.type) || !file.size || file.size > MAX_SIZE)) {
                event.target.setCustomValidity(t('photo.invalid'));
                event.target.reportValidity();
                setInvalid(true);
              } else {
                event.target.setCustomValidity('');
                setInvalid(false);
                onChange([...photos, ...files.map((file) => ({ id: crypto.randomUUID(), file }))]);
              }
              event.target.value = '';
            }}
          />
        </Paper>
        {invalid && <Text size="sm" c="danger">{t('photo.invalid')}</Text>}
        {photos.length > 0 && (
          <Stack component="ul" gap="xs" m={0} p={0} style={{ listStyle: 'none' }}>
            {photos.map((photo) => (
              <Paper component="li" key={photo.id} withBorder p="xs" className={classes.surface}>
                <Group justify="space-between" wrap="nowrap" gap="sm">
                  <Group gap="xs" wrap="nowrap" miw={0}>
                    <ThemeIcon size="sm" radius="xl" color="teal" variant="light" aria-hidden>✓</ThemeIcon>
                    <Text size="sm" truncate>{photo.file.name}</Text>
                  </Group>
                  <Button
                    type="button"
                    size="sm"
                    variant="light"
                    color="danger"
                    style={{ flexShrink: 0 }}
                    onClick={() => onChange(photos.filter((item) => item.id !== photo.id))}
                  >
                    {t('photo.remove')}
                  </Button>
                </Group>
              </Paper>
            ))}
          </Stack>
        )}
      </Stack>

      <CameraCaptureModal
        opened={cameraOpened}
        onClose={() => setCameraOpened(false)}
        onPhotoCaptured={(photo) => {
          onChange([...photos, photo]);
        }}
      />
    </Fieldset>
  );
}
