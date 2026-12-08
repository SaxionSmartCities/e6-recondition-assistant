import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import WorkflowPage, { parseJobId } from './WorkflowPage';
import { workflowService } from '../../services/workflow.service';

vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: null }) }));
afterEach(() => { cleanup(); vi.restoreAllMocks(); });

it.each(['0', '-1', '+1', '01', '1.0', '1e2', ' 1', '1 ', 'abc', '9007199254740992'])('rejects invalid ID %s', (value) => {
  expect(parseJobId(value)).toBeUndefined();
  const get = vi.spyOn(workflowService, 'get');
  render(<MemoryRouter initialEntries={[`/workflow-jobs/${value}`]}><Routes><Route path="/workflow-jobs/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>);
  expect(screen.getByText('Invalid job ID.')).toBeInTheDocument();
  expect(get).not.toHaveBeenCalled();
});

it('accepts positive safe integer boundaries', () => {
  expect(parseJobId('1')).toBe(1);
  expect(parseJobId('9007199254740991')).toBe(Number.MAX_SAFE_INTEGER);
  expect(parseJobId(undefined)).toBeUndefined();
});
