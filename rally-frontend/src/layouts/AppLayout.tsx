import { Outlet } from 'react-router';
import { AppHeader } from '../components/AppHeader';

export function AppLayout() {
  return (
    <div className="app-shell">
      <AppHeader />
      <main className="app-main">
        <Outlet />
      </main>
    </div>
  );
}
