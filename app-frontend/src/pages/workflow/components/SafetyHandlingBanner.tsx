import { useTranslation } from 'react-i18next';
import type { WorkflowJobState } from '@api/model';
import { hasInstruction } from '../workflowStorage';

export interface SafetyHandlingBannerProps {
  jobId: number;
  state: WorkflowJobState;
  urgent: boolean;
  technicians: { jobId: number; status: 'loading' | 'loaded' | 'error'; names: string[] } | null;
}

export function SafetyHandlingBanner({ jobId, state, urgent, technicians }: SafetyHandlingBannerProps) {
  const { t } = useTranslation();

  const isStopped = state.lifecycle !== 'IN_PROGRESS' && state.lifecycle !== 'ON_HOLD';
  const instruction = hasInstruction(state.lifecycle)
    ? !['REPAIRED', 'FAILED', 'TERMINATED'].includes(state.lifecycle) && state.statusInstruction?.trim()
      ? state.statusInstruction
      : t(`workflowPresentation.statusInstruction.${state.lifecycle}`)
    : null;

  return (
    <div className="space-y-3 mb-4">
      {isStopped && <p role="status">Workflow stopped: {state.lifecycle}.</p>}

      {instruction && <p>{instruction}</p>}

      {state.handlingInstructions && (
        <div role="alert" className="p-4 rounded-md bg-red-50 border border-red-300 text-red-900 font-medium">
          <p>
            <strong>{t('workflow.handlingInstructions', 'Handling Instructions')}:</strong> {state.handlingInstructions}
          </p>
        </div>
      )}

      {state.lifecycle === 'ESCALATED' && state.safetyEscalationPriority && (
        <p className="text-amber-800 font-medium">
          {t('workflow.safetyPriority')}: {t(`workflow.priority.${state.safetyEscalationPriority}`)}
        </p>
      )}

      {state.lifecycle === 'ESCALATED' && state.escalationPriority && (
        <div className="p-3 rounded-md bg-amber-50 border border-amber-200">
          <p className="font-semibold text-amber-900">
            {t('workflow.escalationPriority')}: {t(`workflow.priority.${state.escalationPriority}`)}
          </p>
          <p className="text-amber-800 text-sm">
            {t(state.escalationPriority === 'URGENT' ? 'workflow.urgentGuidance' : 'workflow.reviewGuidance')}
          </p>
        </div>
      )}

      {urgent && (
        <div className="p-3 rounded-md bg-red-50 border border-red-200 space-y-1">
          <p className="font-semibold text-red-900">{t('workflowPresentation.technicians')}</p>
          {(!technicians || technicians.jobId !== jobId || technicians.status === 'loading') && (
            <p role="status">{t('workflowPresentation.techniciansLoading')}</p>
          )}
          {technicians?.jobId === jobId && technicians.status === 'error' && (
            <p role="alert">{t('workflowPresentation.techniciansError')}</p>
          )}
          {technicians?.jobId === jobId && technicians.status === 'loaded' && (
            technicians.names.length ? (
              <ul className="list-disc pl-5">
                {technicians.names.map((name, index) => (
                  <li key={index}>{name}</li>
                ))}
              </ul>
            ) : (
              <p>{t('workflowPresentation.techniciansEmpty')}</p>
            )
          )}
        </div>
      )}
    </div>
  );
}

export default SafetyHandlingBanner;
