import { useEffect, useState } from 'react';
import { api, type Session } from './api';
import { refreshSession, setSessionExpiredHandler } from './api/client';
import Shell from './app/Shell';
import { SessionContext } from './lib/session';
import { ForgotPassword, Register, ResetPassword, SignIn } from './pages/Auth';
import Landing from './pages/Landing';
import { navigate, useRoute } from './router';

// Stripe sends the administrator back to "/?stripe=complete" or "/?stripe=refresh".
const stripeReturn = new URLSearchParams(window.location.search).get('stripe');
if (stripeReturn) window.history.replaceState(null, '', `/#/app/stripe?return=${encodeURIComponent(stripeReturn)}`);

async function currentSession() {
  try { return await api.me(); }
  catch {
    if (!(await refreshSession().catch(() => false))) return null;
    return api.me().catch(() => null);
  }
}

export default function App() {
  const route = useRoute();
  const [session, setSession] = useState<Session | null | undefined>(undefined);
  const [notice, setNotice] = useState('');

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setSession(null);
      setNotice('Your session has ended. Sign in again to continue.');
      navigate('/sign-in', true);
    });
    void currentSession().then(setSession);
  }, []);

  const [page = ''] = route.parts;
  useEffect(() => { window.scrollTo(0, 0); }, [page]);
  useEffect(() => {
    if (page === 'app' && session === null) navigate('/sign-in', true);
  }, [page, session]);

  if (page === 'password-reset') return <ResetPassword token={route.query.get('token') ?? ''} onDone={() => setSession(null)} />;
  if (page === 'register') return <Register />;
  if (page === 'forgot-password') return <ForgotPassword />;
  if (page === 'sign-in') {
    return <SignIn notice={notice} onSignedIn={next => { setNotice(''); setSession(next); navigate('/app'); }} />;
  }
  if (page === 'app') {
    if (!session) return null;
    return (
      <SessionContext.Provider value={session}>
        <Shell parts={route.parts.slice(1)} query={route.query} onSignOut={async () => {
          await api.logout().catch(() => {});
          setSession(null);
          setNotice('');
          navigate('/');
        }} />
      </SessionContext.Provider>
    );
  }
  return <Landing signedIn={Boolean(session)} />;
}
