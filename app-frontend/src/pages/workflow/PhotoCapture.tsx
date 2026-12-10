import { useTranslation } from 'react-i18next';
import { Button } from './components/WorkflowButton';

export type Photo = { id: string; file: File; revision?: number; path?: string };

export function PhotoCapture({ label, photos, onChange, disabled }: {
  label: string; photos: Photo[]; onChange: (photos: Photo[]) => void; disabled: boolean;
}) {
  const { t } = useTranslation();
  return (
    <fieldset disabled={disabled} className="border border-slate-200 rounded-lg p-3 bg-white">
      <legend className="text-sm font-semibold text-slate-700 px-1">{label}</legend>
      <label className={`cursor-pointer border-2 border-dashed border-slate-300 hover:border-teal-500 rounded-lg p-3 min-h-[52px] flex items-center justify-center gap-2 bg-slate-50 active:bg-slate-100 transition-all text-slate-700 font-medium text-sm ${disabled ? 'opacity-50 cursor-not-allowed' : ''}`}>
        {t('photo.select')}
        <input
          type="file"
          accept="image/jpeg,image/png"
          capture="environment"
          multiple
          className="sr-only"
          disabled={disabled}
          onChange={(event) => {
            const files = Array.from(event.target.files ?? []);
            if (files.some((file) => !['image/jpeg', 'image/png'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024)) {
              event.target.setCustomValidity(t('photo.invalid'));
              event.target.reportValidity();
            } else {
              event.target.setCustomValidity('');
              onChange([...photos, ...files.map((file) => ({ id: crypto.randomUUID(), file }))]);
            }
            event.target.value = '';
          }}
        />
      </label>
      {photos.length > 0 && (
        <ul className="mt-3 space-y-2">
          {photos.map((photo) => (
            <li
              key={photo.id}
              className="flex items-center justify-between p-2.5 rounded-md bg-slate-50 border border-slate-200 text-sm text-slate-800"
            >
              <div className="flex items-center gap-2 min-w-0">
                <span className="text-teal-600 font-bold shrink-0">✓</span>
                <span className="truncate">{photo.file.name}</span>
              </div>
              <Button
                type="button"
                size="sm"
                variant="light"
                color="danger"
                className="ml-2 shrink-0 min-h-[36px]"
                onClick={() => onChange(photos.filter((item) => item.id !== photo.id))}
              >
                {t('photo.remove')}
              </Button>
            </li>
          ))}
        </ul>
      )}
    </fieldset>
  );
}