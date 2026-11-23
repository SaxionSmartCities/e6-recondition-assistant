import { createBrowserRouter, RouterProvider } from 'react-router-dom';
import LandingPage from './pages/landing/LandingPage';
import AppLayout from './components/layout/AppLayout';
import AuthProvider from './context/AuthProvider';
import { ToastContainer } from 'react-toastify';
import WorkflowPage from './pages/workflow/WorkflowPage';
import { SetsPage, VersionsPage, VersionPage } from './pages/configurations/ConfigurationPages';

const router = createBrowserRouter([{ element: <AppLayout />, children: [
  { path: '/', element: <LandingPage /> },
  { path: '/workflow/:jobId', element: <WorkflowPage /> },
  { path: '/configurations', element: <SetsPage /> },
  { path: '/configurations/sets/:setId', element: <VersionsPage /> },
  { path: '/configurations/versions/:versionId', element: <VersionPage /> },
] }]);

function App() {
  return <AuthProvider><div className="min-h-screen flex flex-col"><ToastContainer /><RouterProvider router={router} /></div></AuthProvider>;
}

export default App;
