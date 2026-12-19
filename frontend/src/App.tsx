import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import { Card } from './components/ui';
import HomePage from './pages/HomePage';
import LoginPage from './pages/LoginPage';
import RemindersOffPage from './pages/RemindersOffPage';
import WelcomePage from './pages/WelcomePage';

/** Centres a single card on the page; for the pages that are not the main page. */
function Centered({ children }: { children?: JSX.Element }) {
  return <div className="centered">{children ?? <Outlet />}</div>;
}

export default function App() {
  const { loading, error, user, pendingProfile, refresh } = useAuth();
  const location = useLocation();

  if (loading) {
    return <Centered><Card title="BP Monitor"><p>Loading…</p></Card></Centered>;
  }
  if (error) {
    return (
      <Centered>
        <Card title="BP Monitor">
          <p className="error" role="alert">{error}</p>
          <button className="btn" type="button" onClick={() => void refresh()}>Try again</button>
        </Card>
      </Centered>
    );
  }

  // Visitors who are not logged in go on to the page they were heading for (e.g. the reading an emailed reminder
  // links to) once logged in. Someone with an account but no profile here yet is sent to set one up first.
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;
  const publicOnly = (page: JSX.Element) =>
    user ? <Navigate to={from ? from.pathname + from.search : '/'} replace />
      : pendingProfile ? <Navigate to="/welcome" replace state={{ from }} /> : page;

  return (
    <Routes>
      <Route path="/" element={user ? <HomePage />
        : pendingProfile ? <Navigate to="/welcome" replace state={{ from: location }} />
        : <Navigate to="/login" replace state={{ from: location }} />} />

      <Route element={<Centered />}>
        <Route path="/login" element={publicOnly(<LoginPage />)} />
        <Route path="/welcome" element={pendingProfile ? <WelcomePage /> : <Navigate to="/" replace />} />
        {/* Accounts, passwords and email verification now live at the shared identity provider. */}
        <Route path="/register" element={<Navigate to="/login" replace />} />
        <Route path="/forgot-password" element={<Navigate to="/login" replace />} />
        <Route path="/verify" element={<Navigate to="/login" replace />} />
        <Route path="/reset-password" element={<Navigate to="/login" replace />} />
        {/* Reachable whether or not someone is logged in (they arrive from an email link). */}
        <Route path="/reminders-off" element={<RemindersOffPage />} />
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
