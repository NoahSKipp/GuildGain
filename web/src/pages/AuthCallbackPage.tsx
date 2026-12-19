import React, { useEffect, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../lib/auth';

export const AuthCallbackPage: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { completeCallback } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const ranRef = useRef(false);

  useEffect(() => {
    if (ranRef.current) return;
    ranRef.current = true;

    const authError = searchParams.get('error_description') || searchParams.get('error');
    if (authError) {
      setError(authError);
      return;
    }

    const code = searchParams.get('code');
    const state = searchParams.get('state');
    if (!code) {
      setError('Missing authorization code in callback URL.');
      return;
    }

    completeCallback(code, state)
      .then((returnTo) => {
        navigate(returnTo, { replace: true });
      })
      .catch((err) => {
        setError(err instanceof Error ? err.message : 'Authentication failed');
      });
  }, [searchParams, completeCallback, navigate]);

  return (
    <div className="login-shell">
      <div className="login-card stack" style={{ textAlign: 'center', gap: 16 }}>
        <h2 style={{ margin: 0 }}>{error ? 'Sign-In Failed' : 'Signing you in…'}</h2>
        {error ? (
          <>
            <div className="error-banner">{error}</div>
            <button className="btn btn-primary" onClick={() => navigate('/login', { replace: true })}>
              Back to Sign In
            </button>
          </>
        ) : (
          <p className="muted" style={{ margin: 0 }}>
            Completing Authentik PKCE verification with your homelab server…
          </p>
        )}
      </div>
    </div>
  );
};
