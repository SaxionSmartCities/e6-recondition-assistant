import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { Container, Stack, Alert, LoadingOverlay } from '@mantine/core';
import { ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { useAuth } from '../../context/useAuth';
import type {
  RolePerspective,
  IntakeJobRequest,
  EscalationResolutionRequest,
} from '../../models/landing';
import { jobsService, MOCK_ACTIVE_JOBS, MOCK_ESCALATIONS, MOCK_KPI_STATS, MOCK_RECENT_COMPLETED } from '../../services/jobs.service';
import { workflowService } from '../../services/workflow.service';
import { START_PENDING, readPendingStart } from '../workflow/WorkflowPage';
import axios from 'axios';
import LandingHero from './components/LandingHero';
import StationHeader from './components/StationHeader';
import KpiStatsGrid from './components/KpiStatsGrid';
import QuickActionGrid from './components/QuickActionGrid';
import JobQueueSection from './components/JobQueueSection';
import QuickIntakeModal from './components/QuickIntakeModal';
import EscalationQuickActionModal from './components/EscalationQuickActionModal';
import AssignedWorkflowJobs from './components/AssignedWorkflowJobs';
import type { EscalationQueueItem, JobQueueItem, ShopKpiStats } from '../../models/landing';


export const LandingPage: React.FC = () => {
  const { user, login, loading: authLoading } = useAuth();
  const navigate = useNavigate();

  // Determine initial role perspective based on user roles
  const initialPerspective: RolePerspective = useMemo(() => {
    if (!user) return 'OPERATOR';
    if (user.hasRole('supervisor') || user.hasRole('administrator')) {
      return 'SUPERVISOR';
    }
    if (user.hasRole('technician')) {
      return 'TECHNICIAN';
    }
    return 'OPERATOR';
  }, [user]);

  const [selectedPerspective, setSelectedPerspective] = useState<RolePerspective | null>(null);
  const perspective = selectedPerspective ?? initialPerspective;

  // Dashboard Data State
  const [kpiStats, setKpiStats] = useState<ShopKpiStats | null>(null);
  const [activeJobs, setActiveJobs] = useState<JobQueueItem[]>([]);
  const [escalations, setEscalations] = useState<EscalationQueueItem[]>([]);
  const [completedJobs, setCompletedJobs] = useState<JobQueueItem[]>([]);
  const [loadingData, setLoadingData] = useState(false);
  const [dataError, setDataError] = useState<string | null>(null);

  // Modals & Navigation state
  const [intakeModalOpen, setIntakeModalOpen] = useState(false);
  const [escalationModalOpen, setEscalationModalOpen] = useState(false);
  const [selectedEscalation, setSelectedEscalation] = useState<EscalationQueueItem | null>(null);
  const [activeQueueTab, setActiveQueueTab] = useState<string>('active');

  // Data Fetching
  const loadDashboardData = useCallback(async () => {
    if (!user) return;
    try {
      setLoadingData(true);
      setDataError(null);

      const [kpi, active, esc, completed] = await Promise.all([
        jobsService.getKpiStats(),
        jobsService.getActiveJobs(),
        jobsService.getEscalations(),
        jobsService.getRecentCompleted(),
      ]);

      setKpiStats(kpi);
      setActiveJobs(active);
      setEscalations(esc);
      setCompletedJobs(completed);
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : 'Failed to load dashboard data.';
      setDataError(message);
    } finally {
      setLoadingData(false);
    }
  }, [user]);

  useEffect(() => {
    if (user) {
      loadDashboardData();
    }
  }, [user, loadDashboardData]);

  // Action handlers
  const handleOpenIntake = () => {
    setIntakeModalOpen(true);
  };

  const handleResumeActiveJob = (job?: JobQueueItem) => {
    const targetJob = job || activeJobs[0];
    if (targetJob) {
      if ([...MOCK_ACTIVE_JOBS, ...MOCK_ESCALATIONS, ...MOCK_RECENT_COMPLETED].some(sample => sample.jobId === targetJob.jobId)) {
        toast.info('Sample jobs cannot be opened as live workflows.');
      } else {
        navigate(`/workflow-jobs/${encodeURIComponent(targetJob.jobId)}`);
      }
    } else {
      setIntakeModalOpen(true);
    }
  };

  const handleOpenTechQueue = () => {
    setActiveQueueTab('active');
    const queueElement = document.getElementById('work-queues-section');
    if (queueElement) {
      queueElement.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleOpenEscalations = () => {
    setActiveQueueTab('escalations');
    const queueElement = document.getElementById('work-queues-section');
    if (queueElement) {
      queueElement.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleOpenConfigurations = () => {
    navigate('/configurations');
  };

  const handleCreateIntakeJob = async (request: IntakeJobRequest) => {
    if (!navigator.locks || !crypto.randomUUID) throw new Error('Safe start requires browser lock and secure random support.');
    await navigator.locks.request(START_PENDING, { ifAvailable: true }, async (lock) => {
      if (!lock) throw new Error('A start is already running in another tab. Try again shortly.');
      let pending = readPendingStart();
      if (pending === 'unrecoverable') throw new Error('The previous start has no recoverable request. Check it independently before clearing browser storage.');
      if (pending && (pending.deviceTypeId !== request.deviceTypeId || pending.deviceIdentifier !== request.deviceIdentifier)) {
        throw new Error('A previous start is uncertain. Retry its saved request on the Workflow page before starting another device.');
      }
      const fresh = !pending;
      if (!pending) {
        pending = { ...request, idempotencyToken: crypto.randomUUID() };
        localStorage.setItem(START_PENDING, JSON.stringify(pending));
      }
      try {
        const result = await workflowService.start(pending);
        localStorage.removeItem(START_PENDING);
        navigate(`/workflow-jobs/${encodeURIComponent(result.jobId)}`);
      } catch (error) {
        const status = axios.isAxiosError(error) ? error.response?.status : undefined;
        if (fresh && status && [400, 403, 404, 422].includes(status)) localStorage.removeItem(START_PENDING);
        throw new Error(status === 409 ? 'Start token conflict. The saved request has been retained.' : 'Start failed or its result is uncertain. Retry the same device or use the Workflow page.', { cause: error });
      }
    });
  };

  const handleOpenEscalationReview = (item: EscalationQueueItem) => {
    handleResumeActiveJob(item);
  };

  const handleResolveEscalation = async (request: EscalationResolutionRequest) => {
    if (!user || !(user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator'))) {
      throw new Error('You do not have permission to resolve escalations.');
    }
    if (!selectedEscalation || !MOCK_ESCALATIONS.includes(selectedEscalation) || request.jobId !== selectedEscalation.jobId) throw new Error('Only sample escalations can be simulated here.');
    toast.info('Demo resolution simulated locally; no workflow was changed.');
  };

  // If unauthenticated, show Hero Page
  if (!user) {
    return <LandingHero onLogin={login} loading={authLoading} />;
  }

  return (
    <Container size="xl" py="lg" className="relative">
      <LoadingOverlay visible={authLoading} overlayProps={{ blur: 2 }} />

      <Stack gap="lg">
        {dataError && (
          <Alert
            icon={<ExclamationCircleIcon className="w-5 h-5" />}
            color="warning"
            radius="md"
            title="Notice"
          >
            {dataError}
          </Alert>
        )}

        {/* 1. Station & Role Perspective Header */}
        <StationHeader
          user={user}
          currentPerspective={perspective}
          onPerspectiveChange={setSelectedPerspective}
          facilityName={user.organization?.displayName || user.organization?.name || undefined}
        />

        {/* 2. KPI Statistics Grid */}
        {!dataError && <KpiStatsGrid stats={kpiStats} loading={loadingData && !kpiStats} />}

        {/* 3. Role-Tailored Action Hub */}
        <a href="/workflow-jobs">Workflow</a>
        <AssignedWorkflowJobs />
        <QuickActionGrid
          perspective={perspective}
          onOpenIntake={handleOpenIntake}
          onResumeActiveJob={() => handleResumeActiveJob()}
          onOpenTechQueue={handleOpenTechQueue}
          onOpenEscalations={handleOpenEscalations}
          onOpenConfigurations={handleOpenConfigurations}
          activeJobCount={activeJobs.length}
          escalationCount={escalations.length}
        />

        {/* 4. Tabbed Work Queues */}
        {!dataError && <div id="work-queues-section">
          <JobQueueSection
            activeJobs={activeJobs}
            escalations={escalations}
            completedJobs={completedJobs}
            currentPerspective={perspective}
            onResumeJob={handleResumeActiveJob}
            onReviewEscalation={handleOpenEscalationReview}
            onViewJobDetails={handleResumeActiveJob}
            activeTab={activeQueueTab}
            onTabChange={setActiveQueueTab}
          />
        </div>}
        <Alert color="blue" title="Demo features — not live">
          Historical escalation count: {MOCK_KPI_STATS.escalationsPendingCount} (sample). Cycle time and first-pass yield are samples. The technical diagnostics queue is not supported; its shortcut opens the active workflow queue.
          <div>Sample escalation review is simulated locally and never changes a workflow.</div>
          <button type="button" onClick={() => { setSelectedEscalation(MOCK_ESCALATIONS[0]); setEscalationModalOpen(true); }}>Open sample escalation</button>
        </Alert>
      </Stack>

      {/* Quick Intake Modal */}
      <QuickIntakeModal
        opened={intakeModalOpen}
        onClose={() => setIntakeModalOpen(false)}
        onSubmit={handleCreateIntakeJob}
        searchDeviceTypes={(search) => jobsService.searchDeviceTypes(search)}
      />

      {/* Supervisor Escalation Resolution Modal */}
      <EscalationQuickActionModal
        opened={escalationModalOpen}
        item={selectedEscalation}
        onClose={() => {
          setEscalationModalOpen(false);
          setSelectedEscalation(null);
        }}
        onSubmit={handleResolveEscalation}
        canResolve={user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator')}
      />
    </Container>
  );
};

export default LandingPage;
