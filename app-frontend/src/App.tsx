import { BrowserRouter, Route, Routes } from 'react-router-dom';
import LandingPage from './pages/landing/LandingPage';
import AppLayout from './components/layout/AppLayout';
import AuthProvider from './context/AuthProvider';
import { ToastContainer } from 'react-toastify';
import WorkflowPage from './pages/workflow/WorkflowPage';

function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <div className="min-h-screen flex flex-col">
          <ToastContainer />
          <Routes>
            <Route element={<AppLayout />}>
              <Route path="/" element={<LandingPage />} />
              <Route path="/workflow/:jobId" element={<WorkflowPage />} />
            </Route>
          </Routes>
        </div>
      </AuthProvider>
    </BrowserRouter>
  );
}

export default App;
