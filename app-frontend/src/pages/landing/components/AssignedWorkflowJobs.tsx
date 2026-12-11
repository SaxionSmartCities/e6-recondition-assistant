import { useEffect, useState } from 'react';
import { Alert, Anchor, Button, Group, Paper, Stack, Text, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import axios from 'axios';
import type { WorkflowJobSummary } from '@api/model';
import { workflowService } from '../../../services/workflow.service';

const PAGE_SIZE = 25;

export default function AssignedWorkflowJobs() {
  const { t } = useTranslation();
  const [offset, setOffset] = useState(0);
  const [attempt, setAttempt] = useState(0);
  const [jobs, setJobs] = useState<WorkflowJobSummary[] | null>(null);
  const [error, setError] = useState<'unavailable' | 'denied' | 'error' | null>(null);

  useEffect(() => {
    let active = true;
    workflowService.list(offset, PAGE_SIZE).then((result) => {
      if (active) setJobs(result);
    }).catch((err: unknown) => {
      if (!active) return;
      const status = axios.isAxiosError(err) ? err.response?.status : undefined;
      setError(status === 404 ? 'unavailable' : status === 403 ? 'denied' : 'error');
    });
    return () => { active = false; };
  }, [offset, attempt]);

  return (
    <Paper withBorder p="md">
      <Stack>
        <Title order={3}>{t('assignedWorkflows.title')}</Title>
        {error && <Alert color="red" role="alert">{t(`assignedWorkflows.${error}`)}{' '}
          <Button size="xs" onClick={() => { setJobs(null); setError(null); setAttempt((value) => value + 1); }}>{t('assignedWorkflows.retry')}</Button>
        </Alert>}
        {!error && !jobs && <Text>{t('assignedWorkflows.loading')}</Text>}
        {jobs && jobs.length === 0 && <Text>{t('assignedWorkflows.empty')}</Text>}
        {jobs && jobs.map((job) => (
          <Group key={job.jobId}>
            <Anchor component={Link} to={`/workflow-jobs/${job.jobId}`} fw={500}>{job.jobId}</Anchor>
            <Text>{job.status}</Text>
            <Text>{job.createdAt}</Text>
          </Group>
        ))}
        <Group>
          <Button variant="default" disabled={offset === 0} onClick={() => { setJobs(null); setError(null); setOffset((value) => Math.max(0, value - PAGE_SIZE)); }}>{t('assignedWorkflows.previous')}</Button>
          <Button variant="default" disabled={!jobs || jobs.length < PAGE_SIZE} onClick={() => { setJobs(null); setError(null); setOffset((value) => value + PAGE_SIZE); }}>{t('assignedWorkflows.next')}</Button>
        </Group>
      </Stack>
    </Paper>
  );
}
