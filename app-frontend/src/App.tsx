import { Flex } from '@mantine/core';
import { createBrowserRouter, RouterProvider } from 'react-router-dom';
import LandingPage from './pages/landing/LandingPage';
import AppLayout from './components/layout/AppLayout';
import AuthProvider from './context/AuthProvider';
import { ToastContainer } from 'react-toastify';
import WorkflowPage from './pages/workflow/WorkflowPage';
import {
  SetsPage,
  VersionsPage,
  VersionPage,
  DraftEditor,
} from './pages/configurations/ConfigurationPages';
import ConfigurationShell from './pages/configurations/ConfigurationShell';
import RulesPage from './pages/configurations/RulesPage';
import EffectiveConfigurationPage from './pages/configurations/EffectiveConfigurationPage';
import WorkflowPreviewPage from './pages/configurations/WorkflowPreviewPage';

const router = createBrowserRouter([
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <LandingPage /> },
      { path: '/workflow-jobs', element: <WorkflowPage /> },
      { path: '/workflow-jobs/:jobId', element: <WorkflowPage /> },
      {
        element: <ConfigurationShell />,
        children: [
          { path: '/configurations', element: <SetsPage /> },
          { path: '/configurations/rules', element: <RulesPage /> },
          { path: '/configurations/effective', element: <EffectiveConfigurationPage /> },
          { path: '/configurations/preview', element: <WorkflowPreviewPage /> },
          { path: '/configurations/sets/:setId', element: <VersionsPage /> },
          { path: '/configurations/versions/:versionId', element: <VersionPage /> },
          { path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> },
        ],
      },
    ],
  },
]);

function App() {
  return (
    <AuthProvider>
      <Flex direction="column" mih="100vh">
        <ToastContainer />
        <RouterProvider router={router} />
      </Flex>
    </AuthProvider>
  );
}

export default App;
