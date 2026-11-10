import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { AppMenu } from './components/AppMenu';
import { Showcase } from './components/Showcase';
import { ForcedLoginRoute } from './components/ForcedLoginRoute';
import { Home } from './views/Home';
import { Public } from './views/Public';
import { Admin1 } from './views/Admin1';
import { Admin2 } from './views/Admin2';
import { ShouldLogin } from './views/ShouldLogin';
import { Fallback } from './views/Fallback';
import './App.css';
import ProtectedRoute from './features/authentication/ProtectedRoute';

export interface AppProps {
  title?: string;
}

export const App: React.FC<AppProps> = ({ title = 'Reconditioner Assistant' }) => {
  return (
    <div className="app-container">
      <header>
        <h1>{title}</h1>
      </header>

      <main className="container-fluid">
        <AppMenu />
        <div className="container-fluid mt-2">
          <h1>Welcome</h1>
          <p>This is part of the app.component. Below is the router outlet.</p>
          <hr />
          <Routes>
            <Route path="/" element={<Navigate to="/home" replace />} />
            <Route path="/home" element={<Home />} />
            <Route path="/public" element={<Public />} />
            <Route
              path="/admin1"
              element={
                <ProtectedRoute>
                  <Admin1 />
                </ProtectedRoute>
              }
            />
            <Route
              path="/admin2"
              element={
                <ForcedLoginRoute>
                  <Admin2 />
                </ForcedLoginRoute>
              }
            />
            <Route path="/should-login" element={<ShouldLogin />} />
            <Route path="*" element={<Fallback />} />
          </Routes>
          <hr />
        </div>
        <Showcase />
      </main>

      <footer>
        <p>&copy; 2026 Saxion University of Applied Science</p>
      </footer>
    </div>
  );
};

export default App;
