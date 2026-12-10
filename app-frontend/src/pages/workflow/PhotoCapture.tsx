import { useTranslation } from 'react-i18next';
import { Button } from './components/WorkflowButton';

export type Photo = { id: string; file: File; revision?: number; path?: string };

export function PhotoCapture({ label, photos, onChange, disabled }: {
  label: string; photos: Photo[]; onChange: (photos: Photo[]) => void; disabled: boolean;
}) {
  const { t } = useTranslation();
  return <fieldset disabled={disabled}>
    <legend>{label}</legend>
    <label>{t('photo.select')} <input type="file" accept="image/jpeg,image/png" capture="environment" multiple onChange={(event) => {
      const files = Array.from(event.target.files ?? []);
      if (files.some((file) => !['image/jpeg', 'image/png'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024)) {
        event.target.setCustomValidity(t('photo.invalid'));
        event.target.reportValidity();
      } else {
        event.target.setCustomValidity('');
        onChange([...photos, ...files.map((file) => ({ id: crypto.randomUUID(), file }))]);
      }
      event.target.value = '';
    }} /></label>
    <ul>{photos.map((photo) => <li key={photo.id}>{photo.file.name} <Button type="button" size="xs" variant="light" color="danger" className="ml-2" onClick={() => onChange(photos.filter((item) => item.id !== photo.id))}>{t('photo.remove')}</Button></li>)}</ul>
  </fieldset>;
}