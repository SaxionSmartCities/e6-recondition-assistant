import { Outlet } from 'react-router-dom';
import Header from './header/Header';
import './AppLayout.scss';

export default function AppLayout() {
  return (
    <>
      <Header />
      <main className="page">
        <Outlet />
      </main>
    </>
  );
}
