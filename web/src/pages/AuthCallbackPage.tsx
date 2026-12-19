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
        setError(err instanceof Error ? err.message : 'Authentication failed.');
      });
  }, [searchParams, completeCallback, navigate]);

  return (
    <div className="min-h-screen bg-canvas text-ink flex items-center justify-center p-6">
      <div className="w-full max-w-sm space-y-4">
        <h1 className="text-xl font-semibold tracking-tight">
          {error ? 'Sign-in failed' : 'Completing sign-in…'}
        </h1>
        {error ? (
          <>
            <div className="gg-error-banner" role="alert">{error}</div>
            <button
              type="button"
              className="gg-btn-primary w-full"
              onClick={() => navigate('/login', { replace: true })}
            >
              Back to sign in
            </button>
          </>
        ) : (
          <p className="text-sm text-ink-secondary tabular-mono">
            Verifying Authentik PKCE session…
          </p>
        )}
      </div>
    </div>
  );
};
