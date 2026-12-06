import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceAssociation } from '@api/model';
import { workflowService } from '../../services/workflow.service';

export function EvidenceLinks({ jobId, revision }: { jobId: string; revision: number }) {
  const { t } = useTranslation();
  const [items, setItems] = useState<WorkflowEvidenceAssociation[]>([]);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let active = true;
    setItems([]); setFailed(false);
    void workflowService.evidence(jobId).then((result) => { if (active) setItems(result); })
      .catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, [jobId, revision]);
  const prefix = import.meta.env.VITE_FILE_SYSTEM_URL;
  return <section>
    {failed && <p role="alert">{t('photo.error')}</p>}
    {items.length > 0 && <><h2>{t('photo.associated')}</h2><p>{t('photo.public')}</p>
      <ul>{items.map((item) => <li key={item.evidenceId}>{t(`photo.context.${item.context}`)}: {prefix && <a href={`${prefix.replace(/\/+$/, '')}/${item.filePath.replace(/^\/+/, '')}`} target="_blank" rel="noreferrer">{t('photo.open')}</a>}</li>)}</ul>
    </>}
  </section>;
}