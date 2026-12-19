import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, setUnauthorizedHandler, type PendingProfile, type UserInfo } from '../api';

interface AuthState {
  loading: boolean;
  error: string | null;
  user: UserInfo | null;
  /** Logged in at the identity provider, but no profile here yet. */
  pendingProfile: PendingProfile | null;
  accountUrl: string | null;
  refresh: () => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthState | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [user, setUser] = useState<UserInfo | null>(null);
  const [pendingProfile, setPendingProfile] = useState<PendingProfile | null>(null);
  const [accountUrl, setAccountUrl] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    try {
      const status = await api.status();
      setUser(status.user);
      setPendingProfile(status.pendingProfile);
      setAccountUrl(status.accountUrl);
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to load');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  // When the session expires, drop the user; the routes then redirect to the login page.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUser(null);
      setPendingProfile(null);
    });
    return () => setUnauthorizedHandler(undefined);
  }, []);

  // Ends the app's session, then the identity provider's too (otherwise "Log in" would sign straight back in).
  const logout = useCallback(async () => {
    const { logoutUrl } = await api.logout();
    window.location.assign(logoutUrl);
  }, []);

  const value = useMemo(
    () => ({ loading, error, user, pendingProfile, accountUrl, refresh, logout }),
    [loading, error, user, pendingProfile, accountUrl, refresh, logout],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
