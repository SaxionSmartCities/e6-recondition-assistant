import { Flex } from '@mantine/core';
import { createBrowserRouter, RouterProvider } from 'react-router-dom';
import LandingPage from './pages/landing/LandingPage';
import AppLayout from './components/layout/AppLayout';
import AuthProvider from './context/AuthProvider';
import { ToastContainer } from 'react-toastify';
import WorkflowPage from './pages/workflow/WorkflowPage';
import {
  SetsPage,
  ConfigurationsPage,
  VersionsPage,
  VersionPage,
  DraftEditor,
} from './pages/configurations/ConfigurationPages';
import ConfigurationShell from './pages/configurations/ConfigurationShell';
import RulesPage from './pages/configurations/RulesPage';
import EffectiveConfigurationPage from './pages/configurations/EffectiveConfigurationPage';
import WorkflowPreviewPage from './pages/configurations/WorkflowPreviewPage';
import ProtectedRoute from './features/authentication/ProtectedRoute';

const router = createBrowserRouter([
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <LandingPage /> },
      // Every page except the landing page requires a signed-in user.
      {
        element: <ProtectedRoute />,
        children: [
          { path: '/workflow-jobs', element: <WorkflowPage /> },
          { path: '/workflow-jobs/:jobId', element: <WorkflowPage /> },
          {
            element: <ConfigurationShell />,
            children: [
              { path: '/configurations', element: <ConfigurationsPage /> },
              { path: '/configurations/devices', element: <SetsPage /> },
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
