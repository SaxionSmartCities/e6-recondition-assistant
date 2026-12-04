import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { Container, Stack, Alert, LoadingOverlay } from '@mantine/core';
import { ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/useAuth';
import type {
  RolePerspective,
  IntakeJobRequest,
  EscalationResolutionRequest,
} from '../../models/landing';
import { jobsService } from '../../services/jobs.service';
import { appServerApi } from '../../services/api';
import LandingHero from './components/LandingHero';
import StationHeader from './components/StationHeader';
import KpiStatsGrid from './components/KpiStatsGrid';
import QuickActionGrid from './components/QuickActionGrid';
import JobQueueSection from './components/JobQueueSection';
import QuickIntakeModal from './components/QuickIntakeModal';
import EscalationQuickActionModal from './components/EscalationQuickActionModal';
import AssignedWorkflowJobs from './components/AssignedWorkflowJobs';
import { EscalationQueueItem, JobQueueItem, ShopKpiStats } from '@api/model';

const loadOrganizations = () => appServerApi.organizations.listOrganizations().then((response) => response.data);

export const LandingPage: React.FC = () => {
  const { t } = useTranslation();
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
        err instanceof Error ? err.message : 'Failed to load dashboard data. Using offline cache.';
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
      navigate(`/workflow/${targetJob.jobId}`);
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
    const res = await jobsService.createIntakeJob(request);

    toast.success(
      t('landing.intake.successNotification', {
        jobId: res.jobId,
        action: res.completionMessage || res.displayName || res.stepKey || res.status,
        defaultValue: 'Intake Job {{jobId}}: {{action}}',
      }),
    );

    await loadDashboardData();
    navigate(`/workflow/${res.jobId}`);
  };

  const handleOpenEscalationReview = (item: EscalationQueueItem) => {
    setSelectedEscalation(item);
    setEscalationModalOpen(true);
  };

  const handleResolveEscalation = async (request: EscalationResolutionRequest) => {
    if (!user || !(user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator'))) {
      throw new Error('You do not have permission to resolve escalations.');
    }
    const { jobId, ...resolution } = request;
    const action = (await appServerApi.resolveEscalation(jobId, resolution)).data;

    toast.success(
      t('landing.escalationModal.successNotification', {
        jobId: action.jobId,
        action: action.completionMessage || action.displayName || action.stepKey || action.status,
        defaultValue: 'Escalation for {{jobId}}: {{action}}',
      }),
    );

    await loadDashboardData();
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

        {/* 2. Live KPI Statistics Grid */}
        <KpiStatsGrid stats={kpiStats} loading={loadingData && !kpiStats} />

        {/* 3. Role-Tailored Action Hub */}
        <a href="/workflow-jobs">Restricted workflow (server verification pending)</a>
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
        <div id="work-queues-section">
          <JobQueueSection
            activeJobs={activeJobs}
            escalations={escalations}
            completedJobs={completedJobs}
            currentPerspective={perspective}
            onResumeJob={handleResumeActiveJob}
            onReviewEscalation={handleOpenEscalationReview}
            onViewJobDetails={(job) => navigate(`/workflow/${job.jobId}`)}
            activeTab={activeQueueTab}
            onTabChange={setActiveQueueTab}
          />
        </div>
      </Stack>

      {/* Quick Intake Modal */}
      <QuickIntakeModal
        opened={intakeModalOpen}
        onClose={() => setIntakeModalOpen(false)}
        onSubmit={handleCreateIntakeJob}
        searchDeviceTypes={(search) => jobsService.searchDeviceTypes(search)}
        administrator={user.hasRole('administrator')}
        loadOrganizations={loadOrganizations}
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
