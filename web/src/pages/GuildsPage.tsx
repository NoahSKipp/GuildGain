import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronRight, Plus, UserPlus, X } from 'lucide-react';
import type { FriendsResponse, GuildSummary, UserProfile } from '../lib/api';
import { Avatar } from '../components/Avatar';

interface GuildsPageProps {
  guilds: GuildSummary[];
  friends: FriendsResponse;
  onRefresh: () => Promise<void>;
  api: {
    createGuild: (body: { name: string; description?: string }) => Promise<GuildSummary>;
    uploadGuildAvatar: (guildId: string, file: File) => Promise<{ avatarUrl: string }>;
    joinGuild: (inviteCode: string) => Promise<{ guildId: string }>;
    searchUsers: (q: string) => Promise<{ users: UserProfile[] }>;
    sendFriendRequest: (username: string) => Promise<unknown>;
    acceptFriend: (requesterId: string) => Promise<unknown>;
    declineFriend: (requesterId: string) => Promise<unknown>;
    removeFriend: (friendId: string) => Promise<unknown>;
  };
}

export const GuildsPage: React.FC<GuildsPageProps> = ({ guilds, friends, onRefresh, api }) => {
  const navigate = useNavigate();
  const [tab, setTab] = useState<'guilds' | 'friends'>('guilds');
  const [showCreate, setShowCreate] = useState(false);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [avatarFile, setAvatarFile] = useState<File | null>(null);
  const [inviteCode, setInviteCode] = useState('');
  const [searchQ, setSearchQ] = useState('');
  const [searchResults, setSearchResults] = useState<UserProfile[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [createError, setCreateError] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const [joining, setJoining] = useState(false);

  useEffect(() => {
    if (searchQ.trim().length < 2) {
      setSearchResults([]);
      return;
    }
    const timer = setTimeout(() => {
      api
        .searchUsers(searchQ.trim())
        .then((res) => setSearchResults(res.users))
        .catch(() => {});
    }, 220);
    return () => clearTimeout(timer);
  }, [searchQ, api]);

  async function handleCreateGuild(e: React.FormEvent) {
    e.preventDefault();
    if (creating) return;
    setError(null);
    setCreateError(null);
    if (name.trim().length < 2) {
      setCreateError('Enter a guild name (at least 2 characters).');
      return;
    }
    setCreating(true);
    try {
      const created = await api.createGuild({
        name: name.trim(),
        description: description.trim() || undefined,
      });
      if (avatarFile) {
        await api.uploadGuildAvatar(created.id, avatarFile);
      }
      setName('');
      setDescription('');
      setAvatarFile(null);
      setCreateError(null);
      setShowCreate(false);
      await onRefresh();
      navigate(`/guilds/${created.id}`);
    } catch (err) {
      setCreateError(err instanceof Error ? err.message : 'Failed to create guild.');
    } finally {
      setCreating(false);
    }
  }

  async function handleJoinGuild(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (inviteCode.trim().length < 4) {
      setError('Invite codes are at least 4 characters.');
      return;
    }
    setJoining(true);
    try {
      const res = await api.joinGuild(inviteCode.trim());
      setInviteCode('');
      await onRefresh();
      navigate(`/guilds/${res.guildId}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Invalid invite code.');
    } finally {
      setJoining(false);
    }
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
            Social
          </div>
          <h1 className="text-2xl font-semibold tracking-tight text-ink">Guilds &amp; friends</h1>
        </div>
        <button type="button" className="gg-btn-primary w-fit" onClick={() => setShowCreate(true)}>
          <Plus size={15} />
          <span>Create guild</span>
        </button>
      </header>

      {notice && <div className="gg-notice-banner" role="status">{notice}</div>}
      {error && <div className="gg-error-banner" role="alert">{error}</div>}

      <div className="flex items-center gap-1 border-b border-hairline" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'guilds'}
          onClick={() => setTab('guilds')}
          className={`px-3.5 py-2.5 text-sm font-medium border-b-2 transition-colors duration-150 ease-out -mb-px ${
            tab === 'guilds'
              ? 'border-teal text-ink'
              : 'border-transparent text-ink-secondary hover:text-ink'
          }`}
        >
          My guilds ({guilds.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'friends'}
          onClick={() => setTab('friends')}
          className={`px-3.5 py-2.5 text-sm font-medium border-b-2 transition-colors duration-150 ease-out -mb-px ${
            tab === 'friends'
              ? 'border-teal text-ink'
              : 'border-transparent text-ink-secondary hover:text-ink'
          }`}
        >
          Friends ({friends.accepted.length})
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Guilds or Friends Ledger */}
        <section className="min-w-0 space-y-5">
          {tab === 'guilds' ? (
            guilds.length === 0 ? (
              <div className="gg-panel p-6 space-y-2">
                <h2 className="text-base font-semibold text-ink">No guilds joined</h2>
                <p className="text-sm text-ink-secondary">
                  Create a guild or enter an invite code in the sidebar to share leaderboards and challenges.
                </p>
                <div className="pt-1">
                  <button
                    type="button"
                    className="gg-btn-primary gg-btn-sm"
                    onClick={() => setShowCreate(true)}
                  >
                    Create guild
                  </button>
                </div>
              </div>
            ) : (
              <div className="gg-panel overflow-hidden divide-y divide-hairline">
                {guilds.map((g) => (
                  <button
                    key={g.id}
                    type="button"
                    onClick={() => navigate(`/guilds/${g.id}`)}
                    className="w-full px-5 py-4 flex items-center justify-between gap-4 text-left hover:bg-hover transition-colors duration-150 ease-out"
                  >
                    <div className="flex items-center gap-3.5 min-w-0">
                      <Avatar name={g.name} avatarUrl={g.avatarUrl} size={42} />
                      <div className="min-w-0">
                        <div className="text-sm font-semibold text-ink truncate">{g.name}</div>
                        <div className="text-xs text-ink-secondary tabular-mono">
                          {g.memberCount} members · {g.activeCompetitionsCount} active · {g.myTierName ?? g.myRole}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-3 shrink-0">
                      {g.inviteCode && (
                        <span className="text-xs tabular-mono px-2 py-1 rounded-sm bg-subtle border border-hairline text-ink-secondary">
                          {g.inviteCode}
                        </span>
                      )}
                      <ChevronRight size={15} className="text-ink-muted" />
                    </div>
                  </button>
                ))}
              </div>
            )
          ) : (
            <div className="space-y-4">
              <input
                className="gg-input"
                placeholder="Search users by username or display name…"
                aria-label="Search users"
                value={searchQ}
                onChange={(e) => setSearchQ(e.target.value)}
              />

              {searchResults.length > 0 && (
                <div className="gg-panel overflow-hidden">
                  <div className="px-4 py-2.5 border-b border-hairline text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                    Search results
                  </div>
                  <div className="divide-y divide-hairline">
                    {searchResults.map((u) => (
                      <div key={u.id} className="px-4 py-3 flex items-center justify-between gap-3">
                        <div className="flex items-center gap-3 min-w-0">
                          <Avatar name={u.displayName} avatarUrl={u.avatarUrl} size={34} />
                          <div className="min-w-0">
                            <div className="text-sm font-medium text-ink truncate">{u.displayName}</div>
                            <div className="text-xs text-ink-muted tabular-mono">@{u.username}</div>
                          </div>
                        </div>
                        <button
                          type="button"
                          className="gg-btn-subtle gg-btn-sm shrink-0"
                          onClick={async () => {
                            await api.sendFriendRequest(u.username);
                            setNotice(`Friend request sent to @${u.username}`);
                            await onRefresh();
                          }}
                        >
                          <UserPlus size={13} /> Add
                        </button>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <div className="gg-panel overflow-hidden">
                <div className="px-4 py-2.5 border-b border-hairline text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                  Friends ({friends.accepted.length})
                </div>
                {friends.accepted.length === 0 ? (
                  <div className="px-4 py-6 text-sm text-ink-secondary">
                    No accepted friends yet. Search above to send a request.
                  </div>
                ) : (
                  <div className="divide-y divide-hairline">
                    {friends.accepted.map((f) => (
                      <div key={f.id} className="px-4 py-3 flex items-center justify-between gap-3">
                        <div className="flex items-center gap-3 min-w-0">
                          <Avatar name={f.displayName} avatarUrl={f.avatarUrl} size={36} />
                          <div className="min-w-0">
                            <div className="text-sm font-medium text-ink truncate">{f.displayName}</div>
                            <div className="text-xs text-ink-muted tabular-mono">
                              Lvl {f.level} · {f.currentStreak}d streak
                            </div>
                          </div>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <span className="gg-xp-chip">{f.totalXp} XP</span>
                          <button
                            type="button"
                            className="gg-btn-ghost gg-btn-sm"
                            onClick={async () => {
                              await api.removeFriend(f.id);
                              await onRefresh();
                            }}
                          >
                            Remove
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          )}
        </section>

        {/* Right 35%: Join Guild Inline Form & Pending Requests */}
        <aside className="space-y-6 min-w-0">
          <form className="gg-panel p-5 space-y-3" onSubmit={handleJoinGuild} noValidate>
            <div className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Join by invite code
            </div>
            <div>
              <label className="gg-label" htmlFor="join-code-input">Code</label>
              <input
                id="join-code-input"
                className="gg-input tabular-mono uppercase"
                value={inviteCode}
                onChange={(e) => setInviteCode(e.target.value.toUpperCase())}
                placeholder="AB12CD34"
                minLength={4}
              />
            </div>
            <button type="submit" className="gg-btn-secondary w-full" disabled={joining}>
              {joining ? 'Joining…' : 'Join guild'}
            </button>
          </form>

          {friends.incoming.length > 0 && (
            <section className="gg-panel overflow-hidden">
              <div className="px-4 py-2.5 border-b border-hairline text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                Pending requests ({friends.incoming.length})
              </div>
              <div className="divide-y divide-hairline">
                {friends.incoming.map((f) => (
                  <div key={f.id} className="px-4 py-3 space-y-2.5">
                    <div className="flex items-center gap-2.5">
                      <Avatar name={f.displayName} avatarUrl={f.avatarUrl} size={32} />
                      <div className="min-w-0">
                        <div className="text-sm font-medium text-ink truncate">{f.displayName}</div>
                        <div className="text-xs text-ink-muted tabular-mono">@{f.username}</div>
                      </div>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        className="gg-btn-primary gg-btn-sm flex-1"
                        onClick={async () => {
                          await api.acceptFriend(f.id);
                          await onRefresh();
                        }}
                      >
                        Accept
                      </button>
                      <button
                        type="button"
                        className="gg-btn-secondary gg-btn-sm flex-1"
                        onClick={async () => {
                          await api.declineFriend(f.id);
                          await onRefresh();
                        }}
                      >
                        Decline
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}
        </aside>
      </div>

      {showCreate && (
        <div
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
          onClick={() => {
            if (!creating) {
              setCreateError(null);
              setShowCreate(false);
            }
          }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="create-guild-title"
        >
          <div className="gg-panel w-full max-w-md p-6 space-y-5" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-center justify-between">
              <h2 id="create-guild-title" className="text-lg font-semibold text-ink">
                Create guild
              </h2>
              <button
                type="button"
                className="gg-btn-ghost gg-btn-sm p-1.5"
                disabled={creating}
                onClick={() => {
                  setCreateError(null);
                  setShowCreate(false);
                }}
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>
            {createError && (
              <div className="gg-error-banner" role="alert">{createError}</div>
            )}
            <form className="space-y-4" onSubmit={handleCreateGuild} noValidate>
              <div>
                <label className="gg-label" htmlFor="guild-name-input">Name</label>
                <input
                  id="guild-name-input"
                  className="gg-input"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Morning Run Club"
                  required
                  minLength={2}
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="guild-desc-input">Description</label>
                <textarea
                  id="guild-desc-input"
                  className="gg-input"
                  rows={2}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="guild-avatar-input">
                  Avatar image (optional, PNG/JPEG/WebP)
                </label>
                <input
                  id="guild-avatar-input"
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  onChange={(e) => setAvatarFile(e.target.files?.[0] ?? null)}
                  className="text-xs text-ink-secondary file:mr-3 file:px-3 file:py-1.5 file:rounded-sm file:border file:border-hairline file:bg-subtle file:text-ink file:text-xs file:font-medium"
                />
              </div>
              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  className="gg-btn-ghost"
                  disabled={creating}
                  onClick={() => {
                    setCreateError(null);
                    setShowCreate(false);
                  }}
                >
                  Cancel
                </button>
                <button type="submit" className="gg-btn-primary" disabled={creating}>
                  {creating ? 'Creating…' : 'Create guild'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
