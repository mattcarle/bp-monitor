import { useLocation } from 'react-router-dom';
import { loginUrl } from '../api';
import { Card } from '../components/ui';

/**
 * Only shown after logging out or when logging in failed. Everyone else is sent straight to the shared carle7.com
 * identity provider (see App), so this page never redirects on its own: that would loop if login keeps failing.
 */
export default function LoginPage() {
  const location = useLocation();
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;
  const returnTo = from ? from.pathname + from.search : undefined;
  const failed = new URLSearchParams(location.search).has('error');

  return (
    <Card title={failed ? 'Login failed' : 'You are logged out'}>
      {failed
        ? <p className="error" role="alert">Sorry, we couldn't log you in. Please try again.</p>
        : <p>You have been logged out of BP Monitor.</p>}
      <a className="btn" href={loginUrl(returnTo)}>{failed ? 'Try again' : 'Log in'}</a>
      <p><a href="https://carle7.com/">Back to carle7.com</a></p>
    </Card>
  );
}
