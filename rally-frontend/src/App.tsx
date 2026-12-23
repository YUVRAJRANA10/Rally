import { Suspense, lazy } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter } from 'react-router';
import { AuthProvider } from './auth/AuthContext';
import { RealtimeNotifications } from './components/RealtimeNotifications';
import { MeetingSessionProvider, useMeetingSession } from './meeting/MeetingSessionContext';
import { AppRoutes } from './router';
import { RouteUXHelper } from './components/RouteUXHelper';
import { ThemeProvider } from './theme/ThemeContext';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

const LazyPersistentCallHost = lazy(() =>
  import('./components/PersistentCallHost').then((m) => ({ default: m.PersistentCallHost }))
);

function PersistentCallHostGate() {
  const { activeCall } = useMeetingSession();
  if (!activeCall) {
    return null;
  }
  return (
    <Suspense fallback={null}>
      <LazyPersistentCallHost />
    </Suspense>
  );
}

export function App() {
  return (
    <ThemeProvider>
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <BrowserRouter>
            <RouteUXHelper />
            <MeetingSessionProvider>
              <AppRoutes />
              <RealtimeNotifications />
              <PersistentCallHostGate />
            </MeetingSessionProvider>
          </BrowserRouter>
        </AuthProvider>
      </QueryClientProvider>
    </ThemeProvider>
  );
}
