import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Alert, Box, Center, Container, Loader, LoadingOverlay, Stack } from '@mantine/core';
import { ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { useTranslation } from 'react-i18next';
import type {
  WorkflowDashboardJob,
  WorkflowDashboardStats,
  WorkflowReviewRequest,
} from '@api/model';
import { useAuth } from '../../context/useAuth';
import type { RolePerspective } from './role-perspective';
import { isTechReviewJob } from './dashboard-job';
import LandingHero from './components/LandingHero';
import StationHeader from './components/StationHeader';
import KpiStatsGrid from './components/KpiStatsGrid';
import QuickActionGrid from './components/QuickActionGrid';
import JobQueueSection from './components/JobQueueSection';
import EscalationQuickActionModal from './components/EscalationQuickActionModal';
import AssignedWorkflowJobs from './components/AssignedWorkflowJobs';
import { workflowService } from '../../services/workflow.service';

export const LandingPage: React.FC = () => {
  const { user, login, loading: authLoading, initialized } = useAuth();
  const navigate = useNavigate();
  const { t } = useTranslation();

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
  const [kpiStats, setKpiStats] = useState<WorkflowDashboardStats | null>(null);
  const [activeJobs, setActiveJobs] = useState<WorkflowDashboardJob[]>([]);
  const [escalations, setEscalations] = useState<WorkflowDashboardJob[]>([]);
  const [completedJobs, setCompletedJobs] = useState<WorkflowDashboardJob[]>([]);
  const [loadingData, setLoadingData] = useState(false);
  const [dataError, setDataError] = useState<string | null>(null);

  // All dashboard jobs combined for personal worklist
  const allDashboardJobs = useMemo(() => {
    const map = new Map<number, WorkflowDashboardJob>();
    for (const job of [...activeJobs, ...escalations, ...completedJobs]) {
      map.set(job.jobId, job);
    }
    return Array.from(map.values());
  }, [activeJobs, escalations, completedJobs]);

  const techReviewJobs = useMemo(() => {
    const combined = [...activeJobs, ...escalations];
    const seen = new Set<number>();
    const result: WorkflowDashboardJob[] = [];
    for (const job of combined) {
      if (!seen.has(job.jobId)) {
        seen.add(job.jobId);
        if (isTechReviewJob(job)) {
          result.push(job);
        }
      }
    }
    return result;
  }, [activeJobs, escalations]);

  // Modals & Navigation state
  const [escalationModalOpen, setEscalationModalOpen] = useState(false);
  const [selectedEscalation, setSelectedEscalation] = useState<WorkflowDashboardJob | null>(null);
  const [activeQueueTab, setActiveQueueTab] = useState<string>('active');

  // Data Fetching
  const loadDashboardData = useCallback(async () => {
    if (!user) return;
    try {
      setLoadingData(true);
      setDataError(null);

      const [kpi, active, esc, completed] = await Promise.all([
        workflowService.getKpiStats(),
        workflowService.getActiveJobs(),
        workflowService.getEscalations(),
        workflowService.getRecentCompleted(),
      ]);

      setKpiStats(kpi);
      setActiveJobs(active);
      setEscalations(esc);
      setCompletedJobs(completed);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'Failed to load dashboard data.';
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
    navigate('/workflow-jobs');
  };

  const canResolve =
    !!user &&
    (user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator'));

  const handleResumeActiveJob = (job?: WorkflowDashboardJob) => {
    const targetJob = job || activeJobs[0];
    if (targetJob) {
      navigate(`/workflow-jobs/${targetJob.jobId}`);
    } else {
      navigate('/workflow-jobs');
    }
  };

  const handleOpenTechQueue = () => {
    setActiveQueueTab('techReview');
    const queueElement = document.getElementById('work-queues-section');
    if (queueElement && typeof queueElement.scrollIntoView === 'function') {
      queueElement.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleOpenEscalations = () => {
    setActiveQueueTab('escalations');
    const queueElement = document.getElementById('work-queues-section');
    if (queueElement && typeof queueElement.scrollIntoView === 'function') {
      queueElement.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleOpenConfigurations = () => {
    navigate('/configurations');
  };

  const handleOpenEscalationReview = (item: WorkflowDashboardJob) => {
    setSelectedEscalation(item);
    setEscalationModalOpen(true);
  };

  const closeEscalationReview = () => {
    setEscalationModalOpen(false);
    setSelectedEscalation(null);
  };

  const handleResolveEscalation = async (jobId: number, request: WorkflowReviewRequest) => {
    await workflowService.review(jobId, request);
    toast.success(
      t('landing.escalationModal.successNotification', {
        jobId,
        action: t(`landing.escalationModal.decisions.${request.decision}`),
      }),
    );
    void loadDashboardData();
  };

  // If unauthenticated, show loader while initializing or hero page when ready
  if (!user) {
    if (!initialized || authLoading) {
      return (
        <Center py="xl">
          <Loader aria-label={t('busy')} />
        </Center>
      );
    }
    return <LandingHero onLogin={login} loading={authLoading} />;
  }

  return (
    <Container size="xl" py="lg" pos="relative">
      <LoadingOverlay visible={authLoading} overlayProps={{ blur: 2 }} />

      <Stack gap="lg">
        {dataError && (
          <Alert
            icon={<ExclamationCircleIcon width={20} height={20} />}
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
        <AssignedWorkflowJobs
          jobs={allDashboardJobs}
          loading={loadingData && allDashboardJobs.length === 0}
          onRefresh={loadDashboardData}
          onResume={handleResumeActiveJob}
          onViewDetails={handleResumeActiveJob}
        />
        <QuickActionGrid
          perspective={perspective}
          onOpenIntake={handleOpenIntake}
          onResumeActiveJob={() => handleResumeActiveJob()}
          onOpenTechQueue={handleOpenTechQueue}
          onOpenEscalations={handleOpenEscalations}
          onOpenConfigurations={handleOpenConfigurations}
          activeJobCount={activeJobs.length}
          escalationCount={escalations.length}
          techReviewCount={techReviewJobs.length}
        />

        {/* 4. Tabbed Work Queues */}
        {!dataError && (
          <Box id="work-queues-section">
            <JobQueueSection
              activeJobs={activeJobs}
              escalations={escalations}
              completedJobs={completedJobs}
              techReviewJobs={techReviewJobs}
              currentPerspective={perspective}
              onResumeJob={handleResumeActiveJob}
              onReviewEscalation={handleOpenEscalationReview}
              onViewJobDetails={handleResumeActiveJob}
              activeTab={activeQueueTab}
              onTabChange={setActiveQueueTab}
            />
          </Box>
        )}
      </Stack>

      {/* Supervisor Escalation Resolution Modal */}
      <EscalationQuickActionModal
        opened={escalationModalOpen}
        item={selectedEscalation}
        onClose={closeEscalationReview}
        onSubmit={handleResolveEscalation}
        onOpenJob={(item) => {
          closeEscalationReview();
          handleResumeActiveJob(item);
        }}
        canResolve={canResolve}
      />
    </Container>
  );
};

export default LandingPage;
