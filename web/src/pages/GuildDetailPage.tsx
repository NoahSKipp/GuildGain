import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Check, Copy, Pencil, Plus, RefreshCw, Shield, Trash2 } from 'lucide-react';
import type {
  GuildDetail,
  GuildEvent,
  GuildLeaderboardEntry,
  GuildPermission,
  GuildPermissionMeta,
  GuildRoleTier,
} from '../lib/api';
import { formatRelativeTime } from '../lib/format';
import { Avatar } from '../components/Avatar';
import { GuildDetailSkeleton } from '../components/Skeleton';

const TIER_COLORS = ['#F59E0B', '#14B8A6', '#3B82F6', '#EC4899', '#8B5CF6', '#64748B'];

const FALLBACK_PERMISSIONS: GuildPermissionMeta[] = [
  { key: 'INVITE_MEMBERS', label: 'Invite members', description: 'View and share guild invite codes and links.' },
  { key: 'ROTATE_INVITE_CODE', label: 'Rotate invite code', description: 'Invalidate and regenerate the invite code.' },
  { key: 'CREATE_COMPETITIONS', label: 'Create challenges', description: 'Launch guild challenges and templates.' },
  { key: 'MANAGE_COMPETITIONS', label: 'Manage challenges', description: 'Cancel or delete guild challenges.' },
  { key: 'EDIT_GUILD', label: 'Edit guild', description: 'Update guild name, description, and avatar.' },
  { key: 'KICK_MEMBERS', label: 'Remove members', description: 'Remove lower-ranked members.' },
  { key: 'MANAGE_ROLES', label: 'Manage roles & tiers', description: 'Create/edit permission tiers and assign roles.' },
];

interface GuildDetailPageProps {
  api: {
    getGuildDetail: (guildId: string) => Promise<GuildDetail>;
    getGuildLeaderboard: (guildId: string, scope: 'all_time' | 'monthly' | 'streaks') => Promise<{ entries: GuildLeaderboardEntry[] }>;
    getGuildFeed: (guildId: string) => Promise<{ events: GuildEvent[] }>;
    uploadGuildAvatar: (guildId: string, file: File) => Promise<{ avatarUrl: string }>;
    rotateInviteCode: (guildId: string) => Promise<{ inviteCode: string; inviteLink: string; webInviteLink: string }>;
    deleteGuild: (guildId: string) => Promise<unknown>;
    createGuildTier: (
      guildId: string,
      body: {
        name: string;
        description?: string | null;
        color?: string | null;
        position: number;
        isDefault: boolean;
        permissions: GuildPermission[];
      },
    ) => Promise<GuildRoleTier>;
    updateGuildTier: (
      guildId: string,
      tierId: string,
      body: {
        name?: string;
        description?: string | null;
        color?: string | null;
        position?: number;
        isDefault?: boolean;
        permissions?: GuildPermission[];
      },
    ) => Promise<GuildRoleTier>;
    deleteGuildTier: (guildId: string, tierId: string) => Promise<unknown>;
    updateMemberRole: (
      guildId: string,
      userId: string,
      payload: 'ADMIN' | 'MEMBER' | { role?: 'ADMIN' | 'MEMBER'; tierId?: string },
    ) => Promise<unknown>;
    removeMember: (guildId: string, userId: string) => Promise<unknown>;
  };
  onGlobalRefresh?: () => Promise<void>;
}

export const GuildDetailPage: React.FC<GuildDetailPageProps> = ({ api, onGlobalRefresh }) => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [detail, setDetail] = useState<GuildDetail | null>(null);
  const [leaderboard, setLeaderboard] = useState<GuildLeaderboardEntry[]>([]);
  const [feed, setFeed] = useState<GuildEvent[]>([]);
  const [tab, setTab] = useState<'leaderboard' | 'members' | 'roles'>('leaderboard');
  const [scope, setScope] = useState<'all_time' | 'monthly' | 'streaks'>('all_time');
  const [copiedKey, setCopiedKey] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [confirmDeleteGuild, setConfirmDeleteGuild] = useState(false);
  const [deletingGuild, setDeletingGuild] = useState(false);

  // Tier editor state
  const [editingTier, setEditingTier] = useState<GuildRoleTier | 'new' | null>(null);
  const [tierName, setTierName] = useState('');
  const [tierDesc, setTierDesc] = useState('');
  const [tierColor, setTierColor] = useState('#14B8A6');
  const [tierPosition, setTierPosition] = useState('25');
  const [tierDefault, setTierDefault] = useState(false);
  const [tierPerms, setTierPerms] = useState<GuildPermission[]>(['INVITE_MEMBERS']);
  const [tierSaving, setTierSaving] = useState(false);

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

  function openNewTier() {
    setActionError(null);
    setEditingTier('new');
    setTierName('');
    setTierDesc('');
    setTierColor('#14B8A6');
    setTierPosition('25');
    setTierDefault(false);
    setTierPerms(['INVITE_MEMBERS', 'CREATE_COMPETITIONS']);
  }

  function openEditTier(tier: GuildRoleTier) {
    setActionError(null);
    setEditingTier(tier);
    setTierName(tier.name);
    setTierDesc(tier.description ?? '');
    setTierColor(tier.color ?? '#14B8A6');
    setTierPosition(String(tier.position));
    setTierDefault(tier.isDefault);
    setTierPerms([...tier.permissions]);
  }

  function togglePerm(perm: GuildPermission) {
    setTierPerms((prev) =>
      prev.includes(perm) ? prev.filter((p) => p !== perm) : [...prev, perm],
    );
  }

  async function saveTier(e: React.FormEvent) {
    e.preventDefault();
    if (!detail || !editingTier) return;
    setActionError(null);
    if (tierName.trim().length < 2) {
      setActionError('Tier name must be at least 2 characters.');
      return;
    }
    setTierSaving(true);
    try {
      const payload = {
        name: tierName.trim(),
        description: tierDesc.trim() || null,
        color: tierColor,
        position: Math.max(0, Math.min(999, Math.floor(Number(tierPosition) || 0))),
        isDefault: tierDefault,
        permissions: tierPerms,
      };
      if (editingTier === 'new') {
        await api.createGuildTier(detail.id, payload);
      } else {
        await api.updateGuildTier(detail.id, editingTier.id, payload);
      }
      setEditingTier(null);
      await loadAll();
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Failed to save permission tier.');
    } finally {
      setTierSaving(false);
    }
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

  const myPerms = detail.myPermissions ?? [];
  const isOwner = detail.myRole === 'OWNER';
  const canEdit = isOwner || myPerms.includes('EDIT_GUILD');
  const canInvite = isOwner || myPerms.includes('INVITE_MEMBERS');
  const canRotate = isOwner || myPerms.includes('ROTATE_INVITE_CODE');
  const canManageRoles = isOwner || myPerms.includes('MANAGE_ROLES');
  const canKick = isOwner || myPerms.includes('KICK_MEMBERS');
  const canDelete = Boolean(detail.canDelete || isOwner);
  const tiers = detail.tiers ?? [];
  const permCatalog = detail.availablePermissions ?? FALLBACK_PERMISSIONS;
  const webLink = detail.inviteCode ? `${window.location.origin}/join/${detail.inviteCode}` : '';

  return (
    <div className="space-y-5">
      <button type="button" className="gg-btn-ghost gg-btn-sm -ml-2" onClick={() => navigate('/guilds')}>
        <ArrowLeft size={14} />
        <span>Guilds</span>
      </button>

      {actionError && <div className="gg-error-banner" role="alert">{actionError}</div>}

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Guild Header + Leaderboard / Members / Roles & Tiers */}
        <section className="gg-panel overflow-hidden">
          <div className="p-6 border-b border-hairline flex items-center gap-4">
            <label
              className={canEdit ? 'cursor-pointer shrink-0' : 'shrink-0'}
              title={canEdit ? 'Upload guild avatar' : undefined}
            >
              <Avatar name={detail.name} avatarUrl={detail.avatarUrl} size={56} />
              {canEdit && (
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
                {detail.myTierName ?? detail.myRole} · {detail.members.length} members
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
              {([
                ['leaderboard', 'Leaderboard'],
                ['members', `Members (${detail.members.length})`],
                ['roles', `Roles & tiers (${tiers.length})`],
              ] as const).map(([key, label]) => (
                <button
                  key={key}
                  type="button"
                  role="tab"
                  aria-selected={tab === key}
                  onClick={() => setTab(key)}
                  className={`px-3 py-3 text-sm font-medium border-b-2 transition-colors duration-150 ease-out -mb-px whitespace-nowrap ${
                    tab === key
                      ? 'border-teal text-ink'
                      : 'border-transparent text-ink-secondary hover:text-ink'
                  }`}
                >
                  {label}
                </button>
              ))}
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

          {tab === 'leaderboard' && (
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
                      <div className="text-xs text-ink-muted tabular-mono flex items-center gap-1.5">
                        <span>Lvl {entry.level}</span>
                        <span>·</span>
                        {entry.tierColor && (
                          <span
                            className="inline-block w-2 h-2 rounded-full shrink-0"
                            style={{ backgroundColor: entry.tierColor }}
                          />
                        )}
                        <span>{entry.tierName ?? entry.role}</span>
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
          )}

          {tab === 'members' && (
            <div className="divide-y divide-hairline">
              {detail.members.map((m) => (
                <div key={m.userId} className="px-6 py-3.5 flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0">
                    <Avatar name={m.displayName} avatarUrl={m.avatarUrl} size={36} />
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-ink truncate">{m.displayName}</div>
                      <div className="text-xs text-ink-muted tabular-mono flex items-center gap-1.5">
                        <span>@{m.username}</span>
                        <span>·</span>
                        {m.tierColor && (
                          <span
                            className="inline-block w-2 h-2 rounded-full shrink-0"
                            style={{ backgroundColor: m.tierColor }}
                          />
                        )}
                        <span>{m.tierName ?? m.role}</span>
                        <span>· Lvl {m.level}</span>
                      </div>
                    </div>
                  </div>
                  {m.role !== 'OWNER' && (canManageRoles || canKick) && (
                    <div className="flex items-center gap-2 shrink-0">
                      {canManageRoles && tiers.length > 0 && (
                        <select
                          aria-label={`Role tier for ${m.displayName}`}
                          className="gg-input py-1 px-2 text-xs w-auto"
                          value={m.tierId ?? ''}
                          onChange={async (e) => {
                            const nextTierId = e.target.value;
                            if (!nextTierId) return;
                            try {
                              setActionError(null);
                              await api.updateMemberRole(detail.id, m.userId, { tierId: nextTierId });
                              await loadAll();
                            } catch (err) {
                              setActionError(err instanceof Error ? err.message : 'Unable to update role tier.');
                            }
                          }}
                        >
                          {tiers.map((t) => (
                            <option key={t.id} value={t.id}>
                              {t.name}
                            </option>
                          ))}
                        </select>
                      )}
                      {canKick && (
                        <button
                          type="button"
                          className="gg-btn-danger gg-btn-sm"
                          onClick={async () => {
                            try {
                              setActionError(null);
                              await api.removeMember(detail.id, m.userId);
                              await loadAll();
                            } catch (err) {
                              setActionError(err instanceof Error ? err.message : 'Unable to remove member.');
                            }
                          }}
                        >
                          Remove
                        </button>
                      )}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}

          {tab === 'roles' && (
            <div className="p-5 space-y-4">
              <div className="flex items-center justify-between gap-3">
                <div className="text-xs text-ink-secondary">
                  Custom permission tiers control invites, challenges, and moderation. Higher priority ranks above lower tiers.
                </div>
                {canManageRoles && (
                  <button type="button" className="gg-btn-primary gg-btn-sm shrink-0" onClick={openNewTier}>
                    <Plus size={14} />
                    <span>New tier</span>
                  </button>
                )}
              </div>

              {editingTier && (
                <form
                  onSubmit={saveTier}
                  className="p-4 rounded-md bg-subtle border border-hairline space-y-3.5"
                >
                  <div className="flex items-center justify-between">
                    <div className="text-sm font-semibold text-ink inline-flex items-center gap-1.5">
                      <Shield size={14} className="text-teal" />
                      {editingTier === 'new' ? 'Create permission tier' : `Edit "${editingTier.name}"`}
                    </div>
                    <button
                      type="button"
                      className="text-xs text-ink-muted hover:text-ink"
                      onClick={() => setEditingTier(null)}
                    >
                      Cancel
                    </button>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-[1fr_110px] gap-3">
                    <div>
                      <label className="gg-label" htmlFor="tier-name">Tier name</label>
                      <input
                        id="tier-name"
                        className="gg-input"
                        placeholder="e.g. Recruiter, Coach, Veteran"
                        value={tierName}
                        onChange={(e) => setTierName(e.target.value)}
                      />
                    </div>
                    <div>
                      <label className="gg-label" htmlFor="tier-pos">Priority</label>
                      <input
                        id="tier-pos"
                        type="number"
                        min={0}
                        max={999}
                        className="gg-input tabular-mono"
                        value={tierPosition}
                        onChange={(e) => setTierPosition(e.target.value)}
                      />
                    </div>
                  </div>

                  <div>
                    <label className="gg-label" htmlFor="tier-desc">Description (optional)</label>
                    <input
                      id="tier-desc"
                      className="gg-input"
                      placeholder="Short note about what this tier is for"
                      value={tierDesc}
                      onChange={(e) => setTierDesc(e.target.value)}
                    />
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-2">
                      <span className="text-xs text-ink-secondary">Color:</span>
                      {TIER_COLORS.map((hex) => (
                        <button
                          key={hex}
                          type="button"
                          onClick={() => setTierColor(hex)}
                          aria-label={`Select color ${hex}`}
                          className={`w-6 h-6 rounded-full border-2 transition-transform ${
                            tierColor.toLowerCase() === hex.toLowerCase()
                              ? 'border-ink scale-110'
                              : 'border-transparent'
                          }`}
                          style={{ backgroundColor: hex }}
                        />
                      ))}
                    </div>
                    <label className="inline-flex items-center gap-2 text-xs text-ink cursor-pointer">
                      <input
                        type="checkbox"
                        className="accent-teal"
                        checked={tierDefault}
                        onChange={(e) => setTierDefault(e.target.checked)}
                      />
                      <span>Default for new members</span>
                    </label>
                  </div>

                  <div className="space-y-2 pt-1">
                    <div className="text-xs font-medium text-ink-secondary">Permissions</div>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                      {permCatalog.map((perm) => {
                        const checked = tierPerms.includes(perm.key);
                        return (
                          <label
                            key={perm.key}
                            className={`p-2.5 rounded-sm border cursor-pointer flex items-start gap-2.5 text-xs ${
                              checked
                                ? 'bg-teal-soft/50 border-teal-border'
                                : 'bg-surface border-hairline'
                            }`}
                          >
                            <input
                              type="checkbox"
                              className="accent-teal mt-0.5"
                              checked={checked}
                              onChange={() => togglePerm(perm.key)}
                            />
                            <div>
                              <div className="font-medium text-ink">{perm.label}</div>
                              <div className="text-[11px] text-ink-muted">{perm.description}</div>
                            </div>
                          </label>
                        );
                      })}
                    </div>
                  </div>

                  <div className="flex justify-end gap-2 pt-1">
                    <button
                      type="button"
                      className="gg-btn-secondary gg-btn-sm"
                      onClick={() => setEditingTier(null)}
                    >
                      Cancel
                    </button>
                    <button type="submit" className="gg-btn-primary gg-btn-sm" disabled={tierSaving}>
                      {tierSaving ? 'Saving…' : editingTier === 'new' ? 'Create tier' : 'Save changes'}
                    </button>
                  </div>
                </form>
              )}

              <div className="divide-y divide-hairline border border-hairline rounded-md overflow-hidden">
                {tiers.map((tier) => (
                  <div key={tier.id} className="p-4 space-y-2.5 bg-surface">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <span
                            className="inline-block w-2.5 h-2.5 rounded-full shrink-0"
                            style={{ backgroundColor: tier.color ?? '#64748B' }}
                          />
                          <span className="text-sm font-semibold text-ink">{tier.name}</span>
                          <span className="text-[11px] tabular-mono text-ink-muted">
                            Priority {tier.position}
                          </span>
                          {tier.isDefault && (
                            <span className="px-1.5 py-0.5 rounded-sm text-[10px] font-medium bg-teal-soft text-teal">
                              Default
                            </span>
                          )}
                          <span className="text-[11px] tabular-mono text-ink-muted">
                            {tier.memberCount} {tier.memberCount === 1 ? 'member' : 'members'}
                          </span>
                        </div>
                        {tier.description && (
                          <p className="text-xs text-ink-secondary mt-0.5">{tier.description}</p>
                        )}
                      </div>
                      {canManageRoles && (
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            className="gg-btn-ghost gg-btn-sm px-2"
                            aria-label={`Edit ${tier.name}`}
                            onClick={() => openEditTier(tier)}
                          >
                            <Pencil size={13} />
                          </button>
                          {!tier.isDefault && (
                            <button
                              type="button"
                              className="gg-btn-ghost gg-btn-sm px-2 text-error"
                              aria-label={`Delete ${tier.name}`}
                              onClick={async () => {
                                try {
                                  setActionError(null);
                                  await api.deleteGuildTier(detail.id, tier.id);
                                  await loadAll();
                                } catch (err) {
                                  setActionError(err instanceof Error ? err.message : 'Unable to delete tier.');
                                }
                              }}
                            >
                              <Trash2 size={13} />
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                    <div className="flex flex-wrap gap-1.5">
                      {tier.permissions.length === 0 ? (
                        <span className="text-[11px] text-ink-muted">No extra permissions</span>
                      ) : (
                        tier.permissions.map((key) => {
                          const meta = permCatalog.find((p) => p.key === key);
                          return (
                            <span
                              key={key}
                              className="px-2 py-0.5 rounded-sm text-[11px] bg-subtle border border-hairline text-ink-secondary"
                            >
                              {meta?.label ?? key}
                            </span>
                          );
                        })
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </section>

        {/* Right 35%: Invite Links, Activity Feed & Danger Zone */}
        <aside className="space-y-6 min-w-0">
          <section className="gg-panel p-5 space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                Invites
              </span>
              {canRotate && (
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
            {canInvite && detail.inviteCode ? (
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
            ) : (
              <p className="text-xs text-ink-secondary">
                Your role tier ({detail.myTierName ?? detail.myRole}) does not have permission to view or share invites.
              </p>
            )}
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

          {canDelete && (
            <section className="gg-panel p-5 space-y-3">
              <div className="text-xs font-medium uppercase tracking-[0.06em] text-error">
                Danger zone
              </div>
              {!confirmDeleteGuild ? (
                <button
                  type="button"
                  className="gg-btn-danger w-full"
                  onClick={() => setConfirmDeleteGuild(true)}
                >
                  <Trash2 size={14} />
                  <span>Delete guild</span>
                </button>
              ) : (
                <div className="space-y-2.5 text-xs">
                  <p className="text-ink-secondary">
                    Permanently delete <strong>{detail.name}</strong>, all members, role tiers, and guild-scoped challenges?
                  </p>
                  <div className="flex gap-2">
                    <button
                      type="button"
                      className="gg-btn-danger gg-btn-sm flex-1"
                      disabled={deletingGuild}
                      onClick={async () => {
                        setDeletingGuild(true);
                        try {
                          await api.deleteGuild(detail.id);
                          if (onGlobalRefresh) await onGlobalRefresh();
                          navigate('/guilds');
                        } catch (err) {
                          setActionError(err instanceof Error ? err.message : 'Unable to delete guild.');
                          setConfirmDeleteGuild(false);
                        } finally {
                          setDeletingGuild(false);
                        }
                      }}
                    >
                      {deletingGuild ? 'Deleting…' : 'Confirm delete'}
                    </button>
                    <button
                      type="button"
                      className="gg-btn-secondary gg-btn-sm flex-1"
                      disabled={deletingGuild}
                      onClick={() => setConfirmDeleteGuild(false)}
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              )}
            </section>
          )}
        </aside>
      </div>
    </div>
  );
};
