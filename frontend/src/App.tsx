import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import { Card } from './components/ui';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import HomePage from './pages/HomePage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import RemindersOffPage from './pages/RemindersOffPage';
import ResetPasswordPage from './pages/ResetPasswordPage';
import VerifyPage from './pages/VerifyPage';

/** Centres a single card on the page; for the pages that are not the main page. */
function Centered({ children }: { children?: JSX.Element }) {
  return <div className="centered">{children ?? <Outlet />}</div>;
}

export default function App() {
  const { loading, error, user, refresh } = useAuth();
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

  // Pages for visitors who are not logged in go on to the page they were heading for (e.g. the reading an emailed
  // reminder links to) once logged in.
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;
  const publicOnly = (page: JSX.Element) => (user ? <Navigate to={from ? from.pathname + from.search : '/'} replace /> : page);

  return (
    <Routes>
      <Route path="/" element={user ? <HomePage /> : <Navigate to="/login" replace state={{ from: location }} />} />

      <Route element={<Centered />}>
        <Route path="/login" element={publicOnly(<LoginPage />)} />
        <Route path="/register" element={publicOnly(<RegisterPage />)} />
        <Route path="/forgot-password" element={publicOnly(<ForgotPasswordPage />)} />
        {/* Reachable whether or not someone is logged in (they arrive from an email link). */}
        <Route path="/verify" element={<VerifyPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/reminders-off" element={<RemindersOffPage />} />
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
