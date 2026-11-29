import { Outlet } from 'react-router-dom';
import Header from './header/Header';

export default function AppLayout() {
  return (
    <div className="min-h-screen flex flex-col bg-[#fbfbff]">
      <Header />
      <main className="flex-1 flex flex-col min-h-0 h-full bg-[radial-gradient(circle_at_20%_8%,rgba(70,127,247,0.05),transparent_28%)]">
        <Outlet />
      </main>
    </div>
  );
}
