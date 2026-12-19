import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Check, Copy, RefreshCw } from 'lucide-react';
import type { GuildDetail, GuildEvent, GuildLeaderboardEntry } from '../lib/api';
import { formatRelativeTime } from '../lib/format';
import { Avatar } from '../components/Avatar';
import { GuildDetailSkeleton } from '../components/Skeleton';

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
  const [tab, setTab] = useState<'leaderboard' | 'members'>('leaderboard');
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
      setError(err instanceof Error ? err.message : 'Unable to load guild.');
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
      <div className="space-y-4">
        <button type="button" className="gg-btn-ghost gg-btn-sm" onClick={() => navigate('/guilds')}>
          <ArrowLeft size={14} /> Guilds
        </button>
        <div className="gg-error-banner" role="alert">{error}</div>
      </div>
    );
  }
  if (!detail) return <GuildDetailSkeleton />;

  const canManage = detail.myRole === 'OWNER' || detail.myRole === 'ADMIN';
  const webLink = `${window.location.origin}/join/${detail.inviteCode}`;

  return (
    <div className="space-y-5">
      <button type="button" className="gg-btn-ghost gg-btn-sm -ml-2" onClick={() => navigate('/guilds')}>
        <ArrowLeft size={14} />
        <span>Guilds</span>
      </button>

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Guild Header + Leaderboard / Members Ledger */}
        <section className="gg-panel overflow-hidden">
          <div className="p-6 border-b border-hairline flex items-center gap-4">
            <label
              className={canManage ? 'cursor-pointer shrink-0' : 'shrink-0'}
              title={canManage ? 'Upload guild avatar' : undefined}
            >
              <Avatar name={detail.name} avatarUrl={detail.avatarUrl} size={56} />
              {canManage && (
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  className="hidden"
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
            <div className="min-w-0">
              <div className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                {detail.myRole} · {detail.members.length} members
              </div>
              <h1 className="text-2xl font-semibold tracking-tight text-ink truncate">
                {detail.name}
              </h1>
              {detail.description && (
                <p className="text-sm text-ink-secondary">{detail.description}</p>
              )}
            </div>
          </div>

          <div className="px-6 flex items-center justify-between border-b border-hairline gap-4 overflow-x-auto">
            <div className="flex items-center gap-1" role="tablist">
              <button
                type="button"
                role="tab"
                aria-selected={tab === 'leaderboard'}
                onClick={() => setTab('leaderboard')}
                className={`px-3 py-3 text-sm font-medium border-b-2 transition-colors duration-150 ease-out -mb-px ${
                  tab === 'leaderboard'
                    ? 'border-teal text-ink'
                    : 'border-transparent text-ink-secondary hover:text-ink'
                }`}
              >
                Leaderboard
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={tab === 'members'}
                onClick={() => setTab('members')}
                className={`px-3 py-3 text-sm font-medium border-b-2 transition-colors duration-150 ease-out -mb-px ${
                  tab === 'members'
                    ? 'border-teal text-ink'
                    : 'border-transparent text-ink-secondary hover:text-ink'
                }`}
              >
                Members ({detail.members.length})
              </button>
            </div>

            {tab === 'leaderboard' && (
              <div className="flex items-center gap-1 py-2 shrink-0">
                {([
                  ['all_time', 'All-time'],
                  ['monthly', 'Monthly'],
                  ['streaks', 'Streaks'],
                ] as const).map(([key, label]) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => setScope(key)}
                    className={`px-2.5 py-1 text-xs font-medium rounded-sm transition-colors duration-150 ease-out ${
                      scope === key ? 'bg-teal-soft text-teal' : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                    }`}
                  >
                    {label}
                  </button>
                ))}
              </div>
            )}
          </div>

          {tab === 'leaderboard' ? (
            <div className="divide-y divide-hairline">
              {leaderboard.map((entry) => (
                <div key={entry.userId} className="px-6 py-3.5 flex items-center justify-between gap-4">
                  <div className="flex items-center gap-3.5 min-w-0">
                    <span
                      className={`w-6 text-sm tabular-mono font-semibold text-right shrink-0 ${
                        entry.rank === 1 ? 'text-amber' : 'text-ink-muted'
                      }`}
                    >
                      {entry.rank}
                    </span>
                    <Avatar name={entry.displayName} avatarUrl={entry.avatarUrl} size={36} />
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-ink truncate">{entry.displayName}</div>
                      <div className="text-xs text-ink-muted tabular-mono">
                        Lvl {entry.level} · {entry.role}
                      </div>
                    </div>
                  </div>
                  {scope === 'streaks' ? (
                    <span className="text-xs tabular-mono font-medium text-ink shrink-0">
                      {entry.score}d
                    </span>
                  ) : (
                    <span className="gg-xp-chip shrink-0">
                      {entry.score.toLocaleString()} XP
                    </span>
                  )}
                </div>
              ))}
            </div>
          ) : (
            <div className="divide-y divide-hairline">
              {detail.members.map((m) => (
                <div key={m.userId} className="px-6 py-3.5 flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0">
                    <Avatar name={m.displayName} avatarUrl={m.avatarUrl} size={36} />
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-ink truncate">{m.displayName}</div>
                      <div className="text-xs text-ink-muted tabular-mono">
                        @{m.username} · {m.role} · Lvl {m.level}
                      </div>
                    </div>
                  </div>
                  {detail.myRole === 'OWNER' && m.role !== 'OWNER' && (
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        className="gg-btn-subtle gg-btn-sm"
                        onClick={async () => {
                          await api.updateMemberRole(detail.id, m.userId, m.role === 'ADMIN' ? 'MEMBER' : 'ADMIN');
                          await loadAll();
                        }}
                      >
                        {m.role === 'ADMIN' ? 'Demote' : 'Make admin'}
                      </button>
                      <button
                        type="button"
                        className="gg-btn-danger gg-btn-sm"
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
        </section>

        {/* Right 35%: Invite Links & Activity Feed */}
        <aside className="space-y-6 min-w-0">
          <section className="gg-panel p-5 space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                Invites
              </span>
              {canManage && (
                <button
                  type="button"
                  className="text-xs text-ink-secondary hover:text-ink inline-flex items-center gap-1"
                  onClick={async () => {
                    await api.rotateInviteCode(detail.id);
                    await loadAll();
                  }}
                >
                  <RefreshCw size={12} /> Rotate
                </button>
              )}
            </div>
            <div className="space-y-2.5 text-xs">
              <div className="space-y-1">
                <div className="text-ink-muted">Web link</div>
                <div className="flex items-center gap-1.5">
                  <span className="tabular-mono flex-1 min-w-0 truncate bg-canvas border border-hairline rounded-md px-2.5 py-2 text-ink">
                    {webLink}
                  </span>
                  <button
                    type="button"
                    className="gg-btn-secondary gg-btn-sm px-2 py-2 shrink-0"
                    onClick={() => copy('web', webLink)}
                    aria-label="Copy web invite link"
                  >
                    {copiedKey === 'web' ? <Check size={13} className="text-teal" /> : <Copy size={13} />}
                  </button>
                </div>
              </div>
              <div className="space-y-1">
                <div className="text-ink-muted">Android deep link</div>
                <div className="flex items-center gap-1.5">
                  <span className="tabular-mono flex-1 min-w-0 truncate bg-canvas border border-hairline rounded-md px-2.5 py-2 text-ink">
                    {detail.inviteLink}
                  </span>
                  <button
                    type="button"
                    className="gg-btn-secondary gg-btn-sm px-2 py-2 shrink-0"
                    onClick={() => copy('app', detail.inviteLink)}
                    aria-label="Copy Android invite link"
                  >
                    {copiedKey === 'app' ? <Check size={13} className="text-teal" /> : <Copy size={13} />}
                  </button>
                </div>
              </div>
            </div>
          </section>

          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3 border-b border-hairline text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Activity feed
            </div>
            {feed.length === 0 ? (
              <div className="px-5 py-6 text-sm text-ink-secondary">No guild activity yet.</div>
            ) : (
              <div className="divide-y divide-hairline">
                {feed.map((ev) => (
                  <div key={ev.id} className="px-5 py-3 space-y-0.5">
                    <div className="text-xs text-ink leading-snug">{ev.summary}</div>
                    <div className="text-xs tabular-mono text-ink-muted">
                      {formatRelativeTime(ev.createdAt)}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>
        </aside>
      </div>
    </div>
  );
};
