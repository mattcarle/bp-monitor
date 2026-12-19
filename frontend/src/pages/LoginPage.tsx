import { useLocation } from 'react-router-dom';
import { forgotPasswordUrl, loginUrl } from '../api';
import { Card } from '../components/ui';

/** Logging in and creating an account both happen at the shared carle7.com identity provider. */
export default function LoginPage() {
  const location = useLocation();
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;
  const returnTo = from ? from.pathname + from.search : undefined;
  const failed = new URLSearchParams(location.search).has('error');

  return (
    <Card title="BP Monitor" subtitle="Record and review your blood pressure.">
      {failed && <p className="error" role="alert">Sorry, we couldn't log you in. Please try again.</p>}
      <a className="btn" href={loginUrl(returnTo)}>Log in</a>
      <a className="btn secondary" href={loginUrl(returnTo, true)}>Create an account</a>
      <p className="hint"><a href={forgotPasswordUrl()}>Forgot password?</a></p>
      <p className="hint">Your carle7.com account works for all of our apps.</p>
    </Card>
  );
}
