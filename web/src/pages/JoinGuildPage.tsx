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
    <div className="login-shell">
      <div className="login-card stack" style={{ textAlign: 'center' }}>
        <h2 style={{ margin: 0 }}>{error ? 'Invite Failed' : 'Joining Guild…'}</h2>
        {error ? (
          <>
            <div className="error-banner">{error}</div>
            <button className="btn btn-primary" onClick={() => navigate('/guilds', { replace: true })}>
              Go to Guilds
            </button>
          </>
        ) : (
          <p className="muted" style={{ margin: 0 }}>
            Redeeming invite code <strong>{inviteCode}</strong>…
          </p>
        )}
      </div>
    </div>
  );
};
