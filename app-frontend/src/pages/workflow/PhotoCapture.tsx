import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import classes from './PhotoCapture.module.css';
import { Button, Fieldset, Group, Paper, Stack, Text, ThemeIcon } from '@mantine/core';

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

export function PhotoCapture({ label, photos, onChange, disabled }: {
  label: string; photos: Photo[]; onChange: (photos: Photo[]) => void; disabled: boolean;
}) {
  const { t } = useTranslation();
  const [invalid, setInvalid] = useState(false);
  return (
    <Fieldset legend={label} disabled={disabled} variant="default" p="sm">
      <Stack gap="sm">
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
    </Fieldset>
  );
}
