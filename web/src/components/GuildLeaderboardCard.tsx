import React from 'react';
import { ChevronRight } from 'lucide-react';
import type { GuildLeaderboardEntry, GuildSummary } from '../lib/api';
import { computeGuildStandingSummary } from '../lib/insights';
import { Avatar } from './Avatar';
import { LedgerRowSkeleton } from './Skeleton';

export type LeaderboardScope = 'monthly' | 'all_time' | 'streaks';

interface GuildLeaderboardCardProps {
  guilds: GuildSummary[];
  selectedGuildId: string | null;
  onSelectGuild: (guildId: string) => void;
  scope: LeaderboardScope;
  onSelectScope: (scope: LeaderboardScope) => void;
  entries: GuildLeaderboardEntry[];
  loading: boolean;
  error?: string | null;
  currentUserId?: string;
  onOpenGuild: (guildId: string) => void;
  onOpenGuildsList: () => void;
}

export const GuildLeaderboardCard: React.FC<GuildLeaderboardCardProps> = ({
  guilds,
  selectedGuildId,
  onSelectGuild,
  scope,
  onSelectScope,
  entries,
  loading,
  error = null,
  currentUserId,
  onOpenGuild,
  onOpenGuildsList,
}) => {
  const activeGuild = guilds.find((g) => g.id === selectedGuildId) ?? guilds[0] ?? null;

  if (!activeGuild) {
    return (
      <section className="gg-panel p-5 space-y-2.5" aria-label="Guild leaderboard">
        <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
          Guild standings
        </h3>
        <p className="text-sm text-ink-secondary">
          Join or create a guild to see ranked monthly XP, all-time XP, and streaks here.
        </p>
        <button type="button" className="gg-btn-subtle gg-btn-sm" onClick={onOpenGuildsList}>
          Open guilds
        </button>
      </section>
    );
  }

  const standing = computeGuildStandingSummary(entries, currentUserId, scope);

  return (
    <section className="gg-panel overflow-hidden" aria-label="Active guild leaderboard">
      <div className="px-5 py-3 border-b border-hairline space-y-2.5">
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted truncate">
            {guilds.length > 1 ? 'Guild leaderboard' : activeGuild.name}
          </span>
          <button
            type="button"
            onClick={() => onOpenGuild(activeGuild.id)}
            className="text-xs text-teal hover:underline font-medium inline-flex items-center gap-0.5 shrink-0"
          >
            Full table
            <ChevronRight size={13} />
          </button>
        </div>

        {guilds.length > 1 && (
          <select
            aria-label="Select guild"
            className="w-full px-2.5 py-1.5 text-xs font-medium bg-canvas border border-hairline rounded-sm text-ink focus:border-teal transition-colors duration-150 ease-out"
            value={activeGuild.id}
            onChange={(e) => onSelectGuild(e.target.value)}
          >
            {guilds.map((g) => (
              <option key={g.id} value={g.id}>
                {g.name}
              </option>
            ))}
          </select>
        )}
      </div>

      {/* Scope Switcher */}
      <div className="px-5 py-2 border-b border-hairline flex items-center gap-1" role="tablist" aria-label="Leaderboard scope">
        {([
          ['monthly', 'Monthly'],
          ['all_time', 'All-time'],
          ['streaks', 'Streaks'],
        ] as const).map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={scope === key}
            onClick={() => onSelectScope(key)}
            className={`px-2.5 py-1 text-xs font-medium rounded-sm transition-colors duration-150 ease-out ${
              scope === key
                ? 'bg-teal-soft text-teal'
                : 'text-ink-secondary hover:bg-subtle hover:text-ink'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Standing Callout Strip */}
      {!loading && !error && entries.length > 0 && (
        <div className="px-5 py-2.5 border-b border-hairline bg-subtle text-xs tabular-mono flex items-center justify-between gap-2">
          <span className={standing.myRank === 1 ? 'text-amber font-medium shrink-0' : 'text-ink shrink-0'}>
            {standing.myRank ? `#${standing.myRank} of ${standing.totalMembers}` : `${standing.totalMembers} ranked`}
          </span>
          <span className="text-ink-secondary truncate">{standing.gapLabel}</span>
        </div>
      )}

      {/* Ranked Ledger Rows */}
      {error ? (
        <div className="px-5 py-4">
          <div className="gg-error-banner text-xs" role="alert">{error}</div>
        </div>
      ) : loading && entries.length === 0 ? (
        <LedgerRowSkeleton count={4} />
      ) : entries.length === 0 ? (
        <div className="px-5 py-6 text-xs text-ink-secondary">
          No guild standings recorded yet.
        </div>
      ) : (
        <div className="divide-y divide-hairline">
          {entries.slice(0, 5).map((entry) => {
            const isFirst = entry.rank === 1;
            const isMe = Boolean(currentUserId && entry.userId === currentUserId);
            return (
              <div
                key={entry.userId}
                className="px-5 py-2.5 flex items-center justify-between gap-3"
                style={isMe ? { boxShadow: 'inset 2px 0 0 var(--accent-teal)' } : undefined}
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <span
                    className={`w-4 text-xs tabular-mono font-semibold text-right shrink-0 ${
                      isFirst ? 'text-amber' : 'text-ink-muted'
                    }`}
                  >
                    {entry.rank}
                  </span>
                  <Avatar name={entry.displayName} avatarUrl={entry.avatarUrl} size={26} />
                  <span className="text-xs font-medium text-ink truncate">
                    {entry.displayName}
                    {isMe && <span className="ml-1 text-ink-muted font-normal">(You)</span>}
                  </span>
                </div>

                {scope === 'streaks' ? (
                  <span className={`text-xs tabular-mono font-medium shrink-0 ${isFirst ? 'text-amber' : 'text-ink-secondary'}`}>
                    {entry.score}d
                  </span>
                ) : (
                  <span className={isFirst ? 'gg-xp-chip shrink-0' : 'text-xs tabular-mono text-ink-secondary shrink-0'}>
                    {entry.score.toLocaleString('en-US')} XP
                  </span>
                )}
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
};
