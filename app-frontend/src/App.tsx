import { createBrowserRouter, RouterProvider } from 'react-router-dom';
import LandingPage from './pages/landing/LandingPage';
import AppLayout from './components/layout/AppLayout';
import AuthProvider from './context/AuthProvider';
import { ToastContainer } from 'react-toastify';
import WorkflowPage from './pages/workflow/WorkflowPage';
import RestrictedWorkflowPage from './pages/workflow/RestrictedWorkflowPage';
import { SetsPage, VersionsPage, VersionPage, DraftEditor } from './pages/configurations/ConfigurationPages';
import ConfigurationShell from './pages/configurations/ConfigurationShell';
import RulesPage from './pages/configurations/RulesPage';
import EffectiveConfigurationPage from './pages/configurations/EffectiveConfigurationPage';

const router = createBrowserRouter([{ element: <AppLayout />, children: [
  { path: '/', element: <LandingPage /> },
  { path: '/workflow/:jobId', element: <WorkflowPage /> },
  { path: '/workflow-jobs', element: <RestrictedWorkflowPage /> },
  { path: '/workflow-jobs/:jobId', element: <RestrictedWorkflowPage /> },
  { element: <ConfigurationShell />, children: [
    { path: '/configurations', element: <SetsPage /> },
    { path: '/configurations/rules', element: <RulesPage /> },
    { path: '/configurations/effective', element: <EffectiveConfigurationPage /> },
    { path: '/configurations/sets/:setId', element: <VersionsPage /> },
    { path: '/configurations/versions/:versionId', element: <VersionPage /> },
    { path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> },
  ] },
] }]);

function App() {
  return <AuthProvider><div className="min-h-screen flex flex-col"><ToastContainer /><RouterProvider router={router} /></div></AuthProvider>;
}

export default App;
