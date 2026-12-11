import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { Alert, Box, Button, Container, LoadingOverlay, Stack, Text } from '@mantine/core';
import { ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { useAuth } from '../../context/useAuth';
import type { RolePerspective, EscalationResolutionRequest } from '../../models/landing';
import {
  jobsService,
  MOCK_ACTIVE_JOBS,
  MOCK_ESCALATIONS,
  MOCK_KPI_STATS,
  MOCK_RECENT_COMPLETED,
} from '../../services/jobs.service';
import LandingHero from './components/LandingHero';
import StationHeader from './components/StationHeader';
import KpiStatsGrid from './components/KpiStatsGrid';
import QuickActionGrid from './components/QuickActionGrid';
import JobQueueSection from './components/JobQueueSection';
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

  const handleResumeActiveJob = (job?: JobQueueItem) => {
    const targetJob = job || activeJobs[0];
    if (targetJob) {
      if (
        [...MOCK_ACTIVE_JOBS, ...MOCK_ESCALATIONS, ...MOCK_RECENT_COMPLETED].includes(targetJob)
      ) {
        toast.info('Sample jobs cannot be opened as live workflows.');
      } else {
        navigate(`/workflow-jobs/${targetJob.jobId}`);
      }
    } else {
      navigate('/workflow-jobs');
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

  const handleOpenEscalationReview = (item: EscalationQueueItem) => {
    handleResumeActiveJob(item);
  };

  const handleResolveEscalation = async (request: EscalationResolutionRequest) => {
    if (
      !user ||
      !(user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator'))
    ) {
      throw new Error('You do not have permission to resolve escalations.');
    }
    if (
      !selectedEscalation ||
      !MOCK_ESCALATIONS.includes(selectedEscalation) ||
      request.jobId !== selectedEscalation.jobId
    )
      throw new Error('Only sample escalations can be simulated here.');
    toast.info('Demo resolution simulated locally; no workflow was changed.');
  };

  // If unauthenticated, show Hero Page
  if (!user) {
    return <LandingHero onLogin={login} loading={authLoading} />;
  }

  return (
    <Container fluid py="lg" className="relative">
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
        {!dataError && (
          <Box id="work-queues-section">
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
          </Box>
        )}
        <Alert color="blue" title="Demo features — not live">
          Historical escalation count: {MOCK_KPI_STATS.escalationsPendingCount} (sample). Cycle time
          and first-pass yield are samples. The technical diagnostics queue is not supported; its
          shortcut opens the active workflow queue.
          <Text size="sm">Sample escalation review is simulated locally and never changes a workflow.</Text>
          <Box mt="xs">
            <Button
              type="button"
              variant="light"
              size="xs"
              color="brand"
              onClick={() => {
                setSelectedEscalation(MOCK_ESCALATIONS[0]);
                setEscalationModalOpen(true);
              }}
            >
              Open sample escalation
            </Button>
          </Box>
        </Alert>
      </Stack>

      {/* Supervisor Escalation Resolution Modal */}
      <EscalationQuickActionModal
        opened={escalationModalOpen}
        item={selectedEscalation}
        onClose={() => {
          setEscalationModalOpen(false);
          setSelectedEscalation(null);
        }}
        onSubmit={handleResolveEscalation}
        canResolve={
          user.hasRole('technician') || user.hasRole('supervisor') || user.hasRole('administrator')
        }
      />
    </Container>
  );
};

export default LandingPage;
