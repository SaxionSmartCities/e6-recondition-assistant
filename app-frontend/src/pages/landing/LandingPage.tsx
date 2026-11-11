import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { Container, Stack, Alert, LoadingOverlay } from '@mantine/core';
import { ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/useAuth';
import type {
  RolePerspective,
  ShopKpiStats,
  JobQueueItem,
  EscalationQueueItem,
  UNUCategoryOption,
  IntakeJobRequest,
  EscalationResolutionRequest,
} from '../../models/landing';
import { landingService } from '../../services/landing.service';
import LandingHero from './components/LandingHero';
import StationHeader from './components/StationHeader';
import KpiStatsGrid from './components/KpiStatsGrid';
import QuickActionGrid from './components/QuickActionGrid';
import JobQueueSection from './components/JobQueueSection';
import QuickIntakeModal from './components/QuickIntakeModal';
import EscalationQuickActionModal from './components/EscalationQuickActionModal';

export const LandingPage: React.FC = () => {
  const { t } = useTranslation();
  const { user, login, loading: authLoading, keycloak } = useAuth();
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
  const [categories, setCategories] = useState<UNUCategoryOption[]>([]);
  const [loadingData, setLoadingData] = useState(false);
  const [dataError, setDataError] = useState<string | null>(null);

  // Modals & Navigation state
  const [intakeModalOpen, setIntakeModalOpen] = useState(false);
  const [escalationModalOpen, setEscalationModalOpen] = useState(false);
  const [selectedEscalation, setSelectedEscalation] = useState<EscalationQueueItem | null>(null);
  const [activeQueueTab, setActiveQueueTab] = useState<string>('active');

  const token = keycloak?.token;

  // Data Fetching
  const loadDashboardData = useCallback(async () => {
    if (!user) return;
    try {
      setLoadingData(true);
      setDataError(null);

      const [kpi, active, esc, completed, cats] = await Promise.all([
        landingService.getKpiStats(token),
        landingService.getActiveJobs(token),
        landingService.getEscalations(token),
        landingService.getRecentCompleted(token),
        landingService.getUNUCategories(),
      ]);

      setKpiStats(kpi);
      setActiveJobs(active);
      setEscalations(esc);
      setCompletedJobs(completed);
      setCategories(cats);
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : 'Failed to load dashboard data. Using offline cache.';
      setDataError(message);
    } finally {
      setLoadingData(false);
    }
  }, [user, token]);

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
    const res = await landingService.createIntakeJob(
      {
        ...request,
        operatorId: user?.name || user?.email || undefined,
      },
      token,
    );

    toast.success(
      t('landing.intake.successNotification', {
        jobId: res.jobId,
        defaultValue: `Intake Job ${res.jobId} successfully initiated!`,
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
    await landingService.resolveEscalation(
      {
        ...request,
        supervisorId: user?.name || user?.email || 'supervisor',
      },
      token,
    );

    toast.success(
      t('landing.escalationModal.successNotification', {
        jobId: request.jobId,
        defaultValue: `Escalation for ${request.jobId} resolved.`,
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
        categories={categories}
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
        supervisorId={user.name || user.email || 'supervisor'}
      />
    </Container>
  );
};

export default LandingPage;
