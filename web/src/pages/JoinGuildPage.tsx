import React, { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '../lib/auth';
import { LoginPage } from './LoginPage';

interface JoinGuildPageProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  joinGuild: (inviteCode: string) => Promise<{ guildId: string }>;
  onGlobalRefresh: () => Promise<void>;
}

export const JoinGuildPage: React.FC<JoinGuildPageProps> = ({
  theme,
  onToggleTheme,
  joinGuild,
  onGlobalRefresh,
}) => {
  const { inviteCode } = useParams<{ inviteCode: string }>();
  const { isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isAuthenticated || !inviteCode) return;
    joinGuild(inviteCode)
      .then(async (res) => {
        await onGlobalRefresh();
        navigate(`/guilds/${res.guildId}`, { replace: true });
      })
      .catch((err) => {
        setError(err instanceof Error ? err.message : 'Unable to join guild with that invite code.');
      });
  }, [isAuthenticated, inviteCode, joinGuild, onGlobalRefresh, navigate]);

  if (!isAuthenticated) {
    return <LoginPage theme={theme} onToggleTheme={onToggleTheme} returnTo={`/join/${inviteCode ?? ''}`} />;
  }

  return (
    <div className="min-h-screen bg-canvas text-ink flex items-center justify-center p-6">
      <div className="w-full max-w-sm space-y-4">
        <h1 className="text-xl font-semibold tracking-tight">
          {error ? 'Invite failed' : 'Joining guild…'}
        </h1>
        {error ? (
          <>
            <div className="gg-error-banner" role="alert">{error}</div>
            <button
              type="button"
              className="gg-btn-primary w-full"
              onClick={() => navigate('/guilds', { replace: true })}
            >
              Open guilds
            </button>
          </>
        ) : (
          <p className="text-sm text-ink-secondary">
            Redeeming invite code <span className="tabular-mono text-ink font-medium">{inviteCode}</span>…
          </p>
        )}
      </div>
    </div>
  );
};
