import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Plus, UserPlus, Users, X } from 'lucide-react';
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
  const [showJoin, setShowJoin] = useState(false);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [avatarFile, setAvatarFile] = useState<File | null>(null);
  const [inviteCode, setInviteCode] = useState('');
  const [searchQ, setSearchQ] = useState('');
  const [searchResults, setSearchResults] = useState<UserProfile[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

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
    setError(null);
    try {
      const created = await api.createGuild({ name: name.trim(), description: description.trim() || undefined });
      if (avatarFile) {
        await api.uploadGuildAvatar(created.id, avatarFile);
      }
      setName('');
      setDescription('');
      setAvatarFile(null);
      setShowCreate(false);
      await onRefresh();
      navigate(`/guilds/${created.id}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create guild');
    }
  }

  async function handleJoinGuild(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      const res = await api.joinGuild(inviteCode.trim());
      setInviteCode('');
      setShowJoin(false);
      await onRefresh();
      navigate(`/guilds/${res.guildId}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Invalid invite code');
    }
  }

  return (
    <div className="stack" style={{ gap: 20 }}>
      <div className="page-header">
        <div>
          <span className="eyebrow">Community</span>
          <h1 className="page-title">Guilds &amp; friends</h1>
        </div>
        <div className="row">
          <button className="btn btn-tonal" onClick={() => setShowJoin(true)}>
            <Users size={16} /> Join code
          </button>
          <button className="btn btn-primary" onClick={() => setShowCreate(true)}>
            <Plus size={16} /> Create guild
          </button>
        </div>
      </div>

      {notice && <div className="success-banner">{notice}</div>}
      {error && <div className="error-banner">{error}</div>}

      <div className="tabs">
        <button className={`tab-btn ${tab === 'guilds' ? 'active' : ''}`} onClick={() => setTab('guilds')}>
          My guilds ({guilds.length})
        </button>
        <button className={`tab-btn ${tab === 'friends' ? 'active' : ''}`} onClick={() => setTab('friends')}>
          Friends ({friends.accepted.length})
        </button>
      </div>

      {tab === 'guilds' ? (
        guilds.length === 0 ? (
          <div className="card row-between" style={{ padding: '26px 28px' }}>
            <div className="stack" style={{ gap: 4 }}>
              <h3 style={{ margin: 0, fontSize: 17 }}>No guilds yet</h3>
              <p className="small muted" style={{ margin: 0 }}>
                Create a squad or join with an invite code to unlock guild leaderboards.
              </p>
            </div>
            <button className="btn btn-primary" onClick={() => setShowCreate(true)}>Create guild</button>
          </div>
        ) : (
          <div className="grid-2">
            {guilds.map((g) => (
              <div
                key={g.id}
                className="card card-clickable row"
                style={{ gap: 16 }}
                onClick={() => navigate(`/guilds/${g.id}`)}
              >
                <Avatar name={g.name} avatarUrl={g.avatarUrl} size={52} />
                <div className="stack" style={{ flex: 1, gap: 4 }}>
                  <div style={{ fontWeight: 700, fontSize: 16 }}>{g.name}</div>
                  <div className="small muted">
                    {g.memberCount} members · {g.activeCompetitionsCount} active · {g.myRole}
                  </div>
                </div>
                <span className="code-pill">{g.inviteCode}</span>
              </div>
            ))}
          </div>
        )
      ) : (
        <div className="stack" style={{ gap: 18 }}>
          <input
            className="input"
            placeholder="Search users by username or display name…"
            value={searchQ}
            onChange={(e) => setSearchQ(e.target.value)}
          />
          {searchResults.length > 0 && (
            <div className="stack" style={{ gap: 10 }}>
              <div className="eyebrow">Search results</div>
              <div className="list-group">
                {searchResults.map((u) => (
                  <div key={u.id} className="list-row">
                    <div className="row" style={{ gap: 12 }}>
                      <Avatar name={u.displayName} avatarUrl={u.avatarUrl} size={38} />
                      <div>
                        <div style={{ fontWeight: 600 }}>{u.displayName}</div>
                        <div className="small muted">@{u.username}</div>
                      </div>
                    </div>
                    <button
                      className="btn btn-tonal btn-sm"
                      onClick={async () => {
                        await api.sendFriendRequest(u.username);
                        setNotice(`Friend request sent to @${u.username}`);
                        await onRefresh();
                      }}
                    >
                      <UserPlus size={14} /> Add
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {friends.incoming.length > 0 && (
            <div className="stack" style={{ gap: 10 }}>
              <div className="eyebrow">Pending requests</div>
              <div className="list-group">
                {friends.incoming.map((f) => (
                  <div key={f.id} className="list-row">
                    <div className="row" style={{ gap: 12 }}>
                      <Avatar name={f.displayName} avatarUrl={f.avatarUrl} size={38} />
                      <div>
                        <div style={{ fontWeight: 600 }}>{f.displayName}</div>
                        <div className="small muted">@{f.username}</div>
                      </div>
                    </div>
                    <div className="row">
                      <button className="btn btn-primary btn-sm" onClick={async () => { await api.acceptFriend(f.id); await onRefresh(); }}>Accept</button>
                      <button className="btn btn-ghost btn-sm" onClick={async () => { await api.declineFriend(f.id); await onRefresh(); }}>Decline</button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          <div className="stack" style={{ gap: 10 }}>
            <div className="eyebrow">Friends ({friends.accepted.length})</div>
            {friends.accepted.length === 0 ? (
              <div className="card small muted">No accepted friends yet. Search above to add friends.</div>
            ) : (
              <div className="list-group">
                {friends.accepted.map((f) => (
                  <div key={f.id} className="list-row">
                    <div className="row" style={{ gap: 12 }}>
                      <Avatar name={f.displayName} avatarUrl={f.avatarUrl} size={40} />
                      <div>
                        <div style={{ fontWeight: 600 }}>{f.displayName}</div>
                        <div className="small muted">Level {f.level} · {f.currentStreak}d streak</div>
                      </div>
                    </div>
                    <div className="row">
                      <span className="pill pill-xp">{f.totalXp} XP</span>
                      <button
                        className="btn btn-ghost btn-sm"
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

      {showCreate && (
        <div className="modal-backdrop" onClick={() => setShowCreate(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="row-between" style={{ marginBottom: 14 }}>
              <h2 style={{ margin: 0, fontSize: 20 }}>Create Guild</h2>
              <button className="btn btn-ghost btn-sm" onClick={() => setShowCreate(false)}><X size={16} /></button>
            </div>
            <form className="stack" onSubmit={handleCreateGuild}>
              <div className="field">
                <label>Guild Name</label>
                <input className="input" value={name} onChange={(e) => setName(e.target.value)} required minLength={2} />
              </div>
              <div className="field">
                <label>Description</label>
                <textarea className="textarea" rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
              </div>
              <div className="field">
                <label>Avatar Image (optional, PNG/JPEG/WebP)</label>
                <input type="file" accept="image/png,image/jpeg,image/webp" onChange={(e) => setAvatarFile(e.target.files?.[0] ?? null)} />
              </div>
              <div className="row" style={{ justifyContent: 'flex-end' }}>
                <button type="button" className="btn btn-ghost" onClick={() => setShowCreate(false)}>Cancel</button>
                <button type="submit" className="btn btn-primary">Create</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {showJoin && (
        <div className="modal-backdrop" onClick={() => setShowJoin(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="row-between" style={{ marginBottom: 14 }}>
              <h2 style={{ margin: 0, fontSize: 20 }}>Join Guild</h2>
              <button className="btn btn-ghost btn-sm" onClick={() => setShowJoin(false)}><X size={16} /></button>
            </div>
            <form className="stack" onSubmit={handleJoinGuild}>
              <div className="field">
                <label>Invite Code</label>
                <input className="input" value={inviteCode} onChange={(e) => setInviteCode(e.target.value.toUpperCase())} placeholder="AB12CD34" required minLength={4} />
              </div>
              <div className="row" style={{ justifyContent: 'flex-end' }}>
                <button type="button" className="btn btn-ghost" onClick={() => setShowJoin(false)}>Cancel</button>
                <button type="submit" className="btn btn-primary">Join</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
