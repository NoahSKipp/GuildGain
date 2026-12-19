import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Check, Copy, RefreshCw } from 'lucide-react';
import type { GuildDetail, GuildEvent, GuildLeaderboardEntry } from '../lib/api';
import { formatRelativeTime } from '../lib/format';
import { Avatar } from '../components/Avatar';

interface GuildDetailPageProps {
  api: {
    getGuildDetail: (guildId: string) => Promise<GuildDetail>;
    getGuildLeaderboard: (guildId: string, scope: 'all_time' | 'monthly' | 'streaks') => Promise<{ entries: GuildLeaderboardEntry[] }>;
    getGuildFeed: (guildId: string) => Promise<{ events: GuildEvent[] }>;
    uploadGuildAvatar: (guildId: string, file: File) => Promise<{ avatarUrl: string }>;
    rotateInviteCode: (guildId: string) => Promise<{ inviteCode: string; inviteLink: string; webInviteLink: string }>;
    updateMemberRole: (guildId: string, userId: string, role: 'ADMIN' | 'MEMBER') => Promise<unknown>;
    removeMember: (guildId: string, userId: string) => Promise<unknown>;
  };
}

export const GuildDetailPage: React.FC<GuildDetailPageProps> = ({ api }) => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [detail, setDetail] = useState<GuildDetail | null>(null);
  const [leaderboard, setLeaderboard] = useState<GuildLeaderboardEntry[]>([]);
  const [feed, setFeed] = useState<GuildEvent[]>([]);
  const [tab, setTab] = useState<'leaderboard' | 'feed' | 'members'>('leaderboard');
  const [scope, setScope] = useState<'all_time' | 'monthly' | 'streaks'>('all_time');
  const [copiedKey, setCopiedKey] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    if (!id) return;
    try {
      setError(null);
      const [g, lb, f] = await Promise.all([
        api.getGuildDetail(id),
        api.getGuildLeaderboard(id, scope),
        api.getGuildFeed(id),
      ]);
      setDetail(g);
      setLeaderboard(lb.entries);
      setFeed(f.events);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load guild');
    }
  }, [id, scope, api]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  function copy(key: string, text: string) {
    navigator.clipboard?.writeText(text).catch(() => {});
    setCopiedKey(key);
    setTimeout(() => setCopiedKey(null), 1600);
  }

  if (error) {
    return (
      <div className="stack">
        <button className="btn btn-ghost btn-sm" style={{ width: 'fit-content' }} onClick={() => navigate('/guilds')}>
          <ArrowLeft size={14} /> Guilds
        </button>
        <div className="error-banner">{error}</div>
      </div>
    );
  }
  if (!detail) return <div className="muted">Loading guild…</div>;

  const canManage = detail.myRole === 'OWNER' || detail.myRole === 'ADMIN';
  const webLink = `${window.location.origin}/join/${detail.inviteCode}`;

  return (
    <div className="stack" style={{ gap: 22 }}>
      <button className="btn btn-ghost btn-sm" style={{ width: 'fit-content' }} onClick={() => navigate('/guilds')}>
        <ArrowLeft size={14} /> Guilds
      </button>

      <div className="card stack" style={{ gap: 18 }}>
        <div className="row-between">
          <div className="row" style={{ gap: 18 }}>
            <label style={{ cursor: canManage ? 'pointer' : 'default' }} title={canManage ? 'Upload guild avatar' : undefined}>
              <Avatar name={detail.name} avatarUrl={detail.avatarUrl} size={68} />
              {canManage && (
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  style={{ display: 'none' }}
                  onChange={async (e) => {
                    const file = e.target.files?.[0];
                    if (file) {
                      await api.uploadGuildAvatar(detail.id, file);
                      await loadAll();
                    }
                  }}
                />
              )}
            </label>
            <div>
              <span className="eyebrow">{detail.myRole}</span>
              <h1 className="page-title" style={{ fontSize: 28 }}>{detail.name}</h1>
              {detail.description && <p className="page-subtitle">{detail.description}</p>}
            </div>
          </div>

          {canManage && (
            <button
              className="btn btn-ghost btn-sm"
              onClick={async () => {
                await api.rotateInviteCode(detail.id);
                await loadAll();
              }}
            >
              <RefreshCw size={14} /> Rotate code
            </button>
          )}
        </div>

        <div className="grid-2" style={{ gap: 12 }}>
          <div className="row" style={{ gap: 8 }}>
            <span className="code-pill" style={{ flex: 1 }}>{webLink}</span>
            <button className="btn btn-ghost btn-sm" onClick={() => copy('web', webLink)} title="Copy web invite link">
              {copiedKey === 'web' ? <Check size={14} /> : <Copy size={14} />}
            </button>
          </div>
          <div className="row" style={{ gap: 8 }}>
            <span className="code-pill" style={{ flex: 1 }}>{detail.inviteLink}</span>
            <button className="btn btn-ghost btn-sm" onClick={() => copy('app', detail.inviteLink)} title="Copy Android invite link">
              {copiedKey === 'app' ? <Check size={14} /> : <Copy size={14} />}
            </button>
          </div>
        </div>
      </div>

      <div className="tabs">
        <button className={`tab-btn ${tab === 'leaderboard' ? 'active' : ''}`} onClick={() => setTab('leaderboard')}>
          Leaderboard
        </button>
        <button className={`tab-btn ${tab === 'feed' ? 'active' : ''}`} onClick={() => setTab('feed')}>
          Activity feed
        </button>
        <button className={`tab-btn ${tab === 'members' ? 'active' : ''}`} onClick={() => setTab('members')}>
          Members ({detail.members.length})
        </button>
      </div>

      {tab === 'leaderboard' && (
        <div className="stack" style={{ gap: 14 }}>
          <div className="row wrap" style={{ gap: 8 }}>
            {([
              ['all_time', 'All-time XP'],
              ['monthly', 'Monthly XP'],
              ['streaks', 'Streaks'],
            ] as const).map(([key, label]) => (
              <button
                key={key}
                className={`btn btn-sm ${scope === key ? 'btn-primary' : 'btn-ghost'}`}
                onClick={() => setScope(key)}
              >
                {label}
              </button>
            ))}
          </div>
          <div className="list-group">
            {leaderboard.map((entry) => (
              <div key={entry.userId} className="list-row">
                <div className="row" style={{ gap: 14 }}>
                  <span className={`rank-num ${entry.rank <= 3 ? `rank-${entry.rank}` : ''}`}>
                    {entry.rank}
                  </span>
                  <Avatar name={entry.displayName} avatarUrl={entry.avatarUrl} size={40} />
                  <div>
                    <div style={{ fontWeight: 600 }}>{entry.displayName}</div>
                    <div className="small muted">Level {entry.level} · {entry.role}</div>
                  </div>
                </div>
                {scope === 'streaks' ? (
                  <span className="pill pill-coral">{entry.score}d</span>
                ) : (
                  <span className="pill pill-xp">{entry.score.toLocaleString()} XP</span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'feed' && (
        feed.length === 0 ? (
          <div className="card small muted">No guild activity yet.</div>
        ) : (
          <div className="list-group">
            {feed.map((ev) => (
              <div key={ev.id} className="list-row" style={{ alignItems: 'flex-start' }}>
                <div className="stack" style={{ gap: 3 }}>
                  <div style={{ fontWeight: 600 }}>{ev.summary}</div>
                  <div className="small muted">{ev.eventType.replace(/_/g, ' ')}</div>
                </div>
                <span className="small muted" style={{ whiteSpace: 'nowrap' }}>{formatRelativeTime(ev.createdAt)}</span>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'members' && (
        <div className="list-group">
          {detail.members.map((m) => (
            <div key={m.userId} className="list-row">
              <div className="row" style={{ gap: 12 }}>
                <Avatar name={m.displayName} avatarUrl={m.avatarUrl} size={40} />
                <div>
                  <div style={{ fontWeight: 600 }}>{m.displayName}</div>
                  <div className="small muted">@{m.username} · {m.role} · Level {m.level}</div>
                </div>
              </div>
              {detail.myRole === 'OWNER' && m.role !== 'OWNER' && (
                <div className="row">
                  <button
                    className="btn btn-tonal btn-sm"
                    onClick={async () => {
                      await api.updateMemberRole(detail.id, m.userId, m.role === 'ADMIN' ? 'MEMBER' : 'ADMIN');
                      await loadAll();
                    }}
                  >
                    {m.role === 'ADMIN' ? 'Demote' : 'Make admin'}
                  </button>
                  <button
                    className="btn btn-danger btn-sm"
                    onClick={async () => {
                      await api.removeMember(detail.id, m.userId);
                      await loadAll();
                    }}
                  >
                    Remove
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
