export type WeekStartDay = 'MONDAY' | 'SUNDAY';
export type UnitSystem = 'METRIC' | 'IMPERIAL';
export type LeaderboardScopePref = 'monthly' | 'all_time' | 'streaks';

export interface UserPreferences {
  weekStartsOn: WeekStartDay;
  unitSystem: UnitSystem;
  dailyStepsGoal: number;
  dailyActiveMinutesGoal: number;
  defaultLeaderboardScope: LeaderboardScopePref;
}

export type UserPreferencesPatch = Partial<UserPreferences>;

export const DEFAULT_USER_PREFERENCES: UserPreferences = {
  weekStartsOn: 'MONDAY',
  unitSystem: 'METRIC',
  dailyStepsGoal: 10_000,
  dailyActiveMinutesGoal: 45,
  defaultLeaderboardScope: 'monthly',
};

export interface UserProfile {
  id: string;
  username: string;
  displayName: string;
  email: string | null;
  avatarUrl: string | null;
  isAdmin?: boolean;
  totalXp: number;
  level: number;
  currentStreak: number;
  longestStreak: number;
  preferences?: UserPreferences;
}

export interface LevelProgress {
  level: number;
  totalXp: number;
  xpIntoCurrentLevel: number;
  xpForNextLevel: number;
  progress: number;
}

export interface BadgeItem {
  id: string;
  title: string;
  description: string;
  icon: string;
  unlocked: boolean;
}

export interface MeResponse {
  user: UserProfile;
  levelProgress: LevelProgress;
  badges: BadgeItem[];
  stats: {
    activeCompetitions: number;
    competitionsWon: number;
    guildsCount: number;
  };
}

export interface XpLedgerEntry {
  id: string;
  amount: number;
  reason: string;
  competitionId: string | null;
  competitionName: string | null;
  sportCategory: string | null;
  createdAt: string;
}

export type GuildPermission =
  | 'INVITE_MEMBERS'
  | 'ROTATE_INVITE_CODE'
  | 'CREATE_COMPETITIONS'
  | 'MANAGE_COMPETITIONS'
  | 'EDIT_GUILD'
  | 'KICK_MEMBERS'
  | 'MANAGE_ROLES';

export interface GuildPermissionMeta {
  key: GuildPermission;
  label: string;
  description: string;
}

export interface GuildRoleTier {
  id: string;
  name: string;
  description: string | null;
  color: string | null;
  position: number;
  isDefault: boolean;
  permissions: GuildPermission[];
  memberCount: number;
}

export interface GuildSummary {
  id: string;
  name: string;
  description: string | null;
  avatarUrl: string | null;
  inviteCode: string;
  inviteLink: string;
  webInviteLink: string | null;
  ownerId: string;
  myRole: 'OWNER' | 'ADMIN' | 'MEMBER';
  myTierId?: string | null;
  myTierName?: string;
  myTierColor?: string | null;
  myPermissions?: GuildPermission[];
  canDelete?: boolean;
  memberCount: number;
  activeCompetitionsCount: number;
}

export interface GuildMember {
  userId: string;
  role: 'OWNER' | 'ADMIN' | 'MEMBER';
  tierId?: string | null;
  tierName?: string;
  tierColor?: string | null;
  permissions?: GuildPermission[];
  joinedAt: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  totalXp: number;
  level: number;
  currentStreak: number;
}

export interface GuildDetail {
  id: string;
  name: string;
  description: string | null;
  avatarUrl: string | null;
  inviteCode: string;
  inviteLink: string;
  webInviteLink: string | null;
  ownerId: string;
  myRole: 'OWNER' | 'ADMIN' | 'MEMBER';
  myTierId?: string | null;
  myTierName?: string;
  myTierColor?: string | null;
  myPermissions?: GuildPermission[];
  canDelete?: boolean;
  activeCompetitionsCount: number;
  availablePermissions?: GuildPermissionMeta[];
  tiers?: GuildRoleTier[];
  members: GuildMember[];
}

export interface GuildLeaderboardEntry {
  rank: number;
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  role: string;
  tierName?: string;
  tierColor?: string | null;
  level: number;
  totalXp: number;
  currentStreak: number;
  score: number;
}

export interface GuildEvent {
  id: string;
  eventType: string;
  summary: string;
  actor: { id: string; displayName: string; username: string; avatarUrl: string | null } | null;
  createdAt: string;
}

export interface FriendItem {
  id: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  totalXp: number;
  level: number;
  currentStreak: number;
}

export interface FriendsResponse {
  accepted: FriendItem[];
  incoming: FriendItem[];
  outgoing: FriendItem[];
}

export interface ProgressionConfig {
  type: 'FIXED' | 'LINEAR' | 'STEP_UP' | 'MULTIPLICATIVE' | 'EXPLICIT_SCHEDULE';
  baseTarget: number;
  increment?: number;
  everyNPeriods?: number;
  multiplier?: number;
  maxTarget?: number;
  schedule?: number[];
}

export interface MetricWeightConfig {
  metricType: string;
  exerciseFilter?: string;
  pointsPerUnit: number;
  label?: string;
}

export interface CompetitionRulesConfig {
  version: 1;
  unitLabel?: string;
  exerciseFilter?: string;
  timezone: string;
  cadence: 'NONE' | 'DAILY' | 'WEEKLY' | 'CUSTOM_DAYS';
  customPeriodDays?: number;
  activeDaysOfWeek?: number[];
  progression?: ProgressionConfig;
  carryOverMode: 'NONE' | 'BANK_SURPLUS' | 'ROLLOVER_DEFICIT';
  dailyCap?: number;
  gracePeriods: number;
  eliminateOnMiss: boolean;
  maxMissedDays?: number;
  missCountMode?: 'TOTAL' | 'CONSECUTIVE';
  weekendMultiplier?: number;
  metricWeights?: MetricWeightConfig[];
}

export interface SchedulePreview {
  totalPeriods: number;
  cumulativeTarget: number;
  checkpoints: Array<{ periodNumber: number; label: string; target: number }>;
  summaryText: string;
}

export interface CurrentPeriodInfo {
  periodNumber: number;
  totalPeriods: number;
  label: string;
  target: number;
  effectiveTarget: number;
  myValue: number;
  cumulativeTarget: number;
}

export interface CompetitionTemplate {
  id: string;
  isSystemPreset: boolean;
  name: string;
  description: string | null;
  sportCategory: string;
  metricType: string;
  winCondition: string;
  defaultTargetValue: number | null;
  defaultDurationHours: number;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
}

export interface CompetitionSummary {
  id: string;
  guildId: string | null;
  guildName: string | null;
  creatorId: string;
  name: string;
  description: string | null;
  sportCategory: string;
  metricType: string;
  winCondition: string;
  targetValue: number | null;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
  currentPeriod?: CurrentPeriodInfo | null;
  startTime: string;
  endTime: string;
  status: 'UPCOMING' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
  calculatedXpPool: number;
  participantCount: number;
  joined: boolean;
  myCurrentValue: number;
  myCompletedPeriods?: number;
  myMissedPeriods?: number;
  myIsEliminated?: boolean;
  myRank: number | null;
  myXpAwarded: number;
  leaderValue: number;
}

export interface CompetitionTimeProgress {
  elapsedPct: number;
  elapsedDays: number;
  totalDays: number;
  daysRemaining: number;
  dayLabel: string;
}

export interface ParticipantAnalytics {
  userId: string;
  todayValue: number;
  dailyAvg: number;
  peakDay: number;
  activeDays: number;
  goalPct: number;
  shareOfLeaderPct: number;
  gapToLeader: number;
  paceProjectedTotal: number;
  onTrackForGoal: boolean | null;
}

export interface DailySeriesPoint {
  dateKey: string;
  label: string;
  dayNumber: number;
  dailyTarget: number | null;
  values: Record<string, number>;
  cumulative: Record<string, number>;
}

export interface BreakdownRow {
  key: string;
  label: string;
  category: 'TODAY' | 'TOTAL' | 'CONSISTENCY' | 'PEAK' | 'METRIC';
  leftValue: number;
  rightValue: number;
  maxValue: number;
  capValue: number | null;
  metricType: string;
  unitLabel: string | null;
}

export interface HeadToHeadAnalytics {
  leftUserId: string;
  rightUserId: string;
  leftTodayValue: number;
  rightTodayValue: number;
  leftGoalPct: number;
  rightGoalPct: number;
  seriesRecord: {
    leftWins: number;
    rightWins: number;
    ties: number;
  };
  winOutlook: {
    leftPct: number;
    rightPct: number;
    label: string;
  };
  leadSummary: string;
  breakdownRows: BreakdownRow[];
}

export interface CompetitionFeedItem {
  id: string;
  userId: string;
  displayName: string;
  username: string;
  avatarUrl: string | null;
  metricType: string;
  value: number;
  exerciseName: string | null;
  source: string;
  recordedAt: string;
}

export interface CompetitionAnalytics {
  mode: 'SOLO' | 'HEAD_TO_HEAD' | 'GROUP';
  viewerUserId: string;
  timeProgress: CompetitionTimeProgress;
  participants: ParticipantAnalytics[];
  dailySeries: DailySeriesPoint[];
  headToHead: HeadToHeadAnalytics | null;
  recentFeed: CompetitionFeedItem[];
}

export interface CompetitionDetail {
  id: string;
  guildId: string | null;
  guildName: string | null;
  creatorId: string;
  name: string;
  description: string | null;
  sportCategory: string;
  metricType: string;
  winCondition: string;
  targetValue: number | null;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
  currentPeriod?: CurrentPeriodInfo | null;
  schedulePreview?: SchedulePreview | null;
  startTime: string;
  endTime: string;
  status: 'UPCOMING' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
  calculatedXpPool: number;
  joined: boolean;
  canDelete?: boolean;
  canCancel?: boolean;
  payoutBreakdown: {
    rule: string;
    firstPlaceXp: number;
    secondPlaceXp: number;
    thirdPlaceXp: number;
  };
  participants: Array<{
    userId: string;
    username: string;
    displayName: string;
    avatarUrl: string | null;
    level: number;
    currentValue: number;
    completedPeriods?: number;
    missedPeriods?: number;
    isEliminated?: boolean;
    rank: number;
    xpAwarded: number;
    goalCompletedAt: string | null;
  }>;
  analytics?: CompetitionAnalytics | null;
}

export interface PreviewXpResponse {
  poolXp: number;
  effortScore: number;
  durationFactor: number;
  participationMultiplier: number;
  ineligibleReason: string | null;
  payoutPreview: {
    rule: string;
    firstPlaceXp: number;
    secondPlaceXp: number;
    thirdPlaceXp: number;
  };
  schedulePreview?: SchedulePreview;
}

export interface CreateCompetitionPayload {
  templateId?: string | null;
  guildId?: string | null;
  name: string;
  description?: string | null;
  sportCategory: string;
  metricType: string;
  winCondition: string;
  targetValue?: number | null;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
  startTime?: string;
  endTime?: string;
  durationHours?: number;
  saveAsTemplate?: boolean;
}

export interface ActivityLogItem {
  id: string;
  source: string;
  metricType: string;
  value: number;
  recordedAt: string;
  metadata?: Record<string, unknown> | null;
}

export interface AdminSettings {
  setupCompleted: boolean;
  serverName: string;
  publicBaseUrl: string;
  authMode: 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY';
  oidcEnabled: boolean;
  authentikIssuerUrl: string | null;
  authentikJwksUri: string | null;
  authentikAndroidClientId: string | null;
  authentikWebClientId: string | null;
  hasWebClientSecret: boolean;
  apkDownloadUrl: string;
  webRedirectUri: string;
  androidRedirectUri: string;
  updatedAt: string;
}

export interface AdminUserItem {
  id: string;
  username: string;
  displayName: string;
  email: string | null;
  avatarUrl: string | null;
  isAdmin: boolean;
  authType: 'OIDC' | 'LOCAL';
  level: number;
  totalXp: number;
  createdAt: string;
}

export interface OidcDiscoveryResult {
  ok: boolean;
  issuer: string;
  authorizationEndpoint: string;
  tokenEndpoint: string;
  jwksUri: string;
  endSessionEndpoint: string | null;
}

export function createApiClient(
  getToken: () => string | null,
  refreshTokens: () => Promise<string | null>,
  onUnauthorized: () => void,
) {
  async function request<T>(path: string, init: RequestInit = {}, retried = false): Promise<T> {
    const token = getToken();
    const headers = new Headers(init.headers);
    if (token) headers.set('Authorization', `Bearer ${token}`);
    if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json');
    }

    const res = await fetch(path, { ...init, headers });
    if (res.status === 401 && !retried) {
      const nextToken = await refreshTokens();
      if (nextToken) {
        return request<T>(path, init, true);
      }
      onUnauthorized();
      throw new Error('Session expired. Please sign in again.');
    }

    if (!res.ok) {
      const err = (await res.json().catch(() => ({}))) as { message?: string; error?: string };
      throw new Error(err.message || err.error || `Request failed (${res.status})`);
    }

    return (await res.json()) as T;
  }

  return {
    getMe: () => request<MeResponse>('/api/v1/me'),
    updateMe: (body: { displayName?: string; username?: string; preferences?: UserPreferencesPatch }) =>
      request<{ user: UserProfile }>('/api/v1/me', { method: 'PATCH', body: JSON.stringify(body) }),
    updatePreferences: (body: UserPreferencesPatch) =>
      request<{ preferences: UserPreferences }>('/api/v1/me/preferences', {
        method: 'PATCH',
        body: JSON.stringify(body),
      }),
    uploadMyAvatar: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return request<{ avatarUrl: string }>('/api/v1/me/avatar', { method: 'POST', body: form });
    },
    getXpHistory: (limit = 30) => request<{ entries: XpLedgerEntry[] }>(`/api/v1/me/xp-history?limit=${limit}`),
    searchUsers: (q: string) => request<{ users: UserProfile[] }>(`/api/v1/users/search?q=${encodeURIComponent(q)}`),

    getFriends: () => request<FriendsResponse>('/api/v1/friends'),
    sendFriendRequest: (username: string) =>
      request('/api/v1/friends/request', { method: 'POST', body: JSON.stringify({ username }) }),
    acceptFriend: (requesterId: string) => request(`/api/v1/friends/${requesterId}/accept`, { method: 'POST' }),
    declineFriend: (requesterId: string) => request(`/api/v1/friends/${requesterId}/decline`, { method: 'POST' }),
    removeFriend: (friendId: string) => request(`/api/v1/friends/${friendId}`, { method: 'DELETE' }),

    getGuilds: () => request<{ guilds: GuildSummary[] }>('/api/v1/guilds'),
    createGuild: (body: { name: string; description?: string }) =>
      request<GuildSummary>('/api/v1/guilds', { method: 'POST', body: JSON.stringify(body) }),
    joinGuild: (inviteCode: string) =>
      request<{ guildId: string; name: string; role: string }>('/api/v1/guilds/join', {
        method: 'POST',
        body: JSON.stringify({ inviteCode }),
      }),
    getGuildDetail: (guildId: string) => request<GuildDetail>(`/api/v1/guilds/${guildId}`),
    uploadGuildAvatar: (guildId: string, file: File) => {
      const form = new FormData();
      form.append('file', file);
      return request<{ avatarUrl: string }>(`/api/v1/guilds/${guildId}/avatar`, { method: 'POST', body: form });
    },
    rotateInviteCode: (guildId: string) =>
      request<{ inviteCode: string; inviteLink: string; webInviteLink: string }>(
        `/api/v1/guilds/${guildId}/invite-code/rotate`,
        { method: 'POST' },
      ),
    deleteGuild: (guildId: string) =>
      request<{ deleted: boolean; id: string }>(`/api/v1/guilds/${guildId}`, {
        method: 'DELETE',
      }),
    getGuildTiers: (guildId: string) =>
      request<{ tiers: GuildRoleTier[]; availablePermissions: GuildPermissionMeta[] }>(
        `/api/v1/guilds/${guildId}/tiers`,
      ),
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
    ) =>
      request<GuildRoleTier>(`/api/v1/guilds/${guildId}/tiers`, {
        method: 'POST',
        body: JSON.stringify(body),
      }),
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
    ) =>
      request<GuildRoleTier>(`/api/v1/guilds/${guildId}/tiers/${tierId}`, {
        method: 'PATCH',
        body: JSON.stringify(body),
      }),
    deleteGuildTier: (guildId: string, tierId: string) =>
      request<{ deleted: boolean; id: string }>(`/api/v1/guilds/${guildId}/tiers/${tierId}`, {
        method: 'DELETE',
      }),
    updateMemberRole: (
      guildId: string,
      userId: string,
      payload: 'ADMIN' | 'MEMBER' | { role?: 'ADMIN' | 'MEMBER'; tierId?: string },
    ) =>
      request(`/api/v1/guilds/${guildId}/members/${userId}`, {
        method: 'PATCH',
        body: JSON.stringify(typeof payload === 'string' ? { role: payload } : payload),
      }),
    removeMember: (guildId: string, userId: string) =>
      request(`/api/v1/guilds/${guildId}/members/${userId}`, { method: 'DELETE' }),
    getGuildLeaderboard: (guildId: string, scope: 'all_time' | 'monthly' | 'streaks') =>
      request<{ entries: GuildLeaderboardEntry[] }>(`/api/v1/guilds/${guildId}/leaderboard?scope=${scope}`),
    getGuildFeed: (guildId: string) => request<{ events: GuildEvent[] }>(`/api/v1/guilds/${guildId}/feed`),

    getTemplates: () => request<{ templates: CompetitionTemplate[] }>('/api/v1/templates'),
    deleteTemplate: (id: string) => request(`/api/v1/templates/${id}`, { method: 'DELETE' }),
    getCompetitions: () => request<{ competitions: CompetitionSummary[] }>('/api/v1/competitions'),
    getCompetitionDetail: (id: string) => request<CompetitionDetail>(`/api/v1/competitions/${id}`),
    previewXp: (body: {
      sportCategory: string;
      metricType: string;
      winCondition: string;
      targetValue?: number | null;
      durationHours: number;
      activeParticipants: number;
      startTime?: string | null;
      endTime?: string | null;
      unitLabel?: string | null;
      rulesConfig?: CompetitionRulesConfig | null;
    }) =>
      request<PreviewXpResponse>('/api/v1/competitions/preview-xp', {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    createCompetition: (body: CreateCompetitionPayload) =>
      request<CompetitionSummary>('/api/v1/competitions', {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    joinCompetition: (id: string) => request(`/api/v1/competitions/${id}/join`, { method: 'POST' }),
    leaveCompetition: (id: string) => request(`/api/v1/competitions/${id}/leave`, { method: 'POST' }),
    cancelCompetition: (id: string) => request(`/api/v1/competitions/${id}/cancel`, { method: 'POST' }),
    deleteCompetition: (id: string) =>
      request<{ deleted: boolean; id: string }>(`/api/v1/competitions/${id}`, {
        method: 'DELETE',
      }),

    getMyActivities: (limit = 50) => request<{ activities: ActivityLogItem[] }>(`/api/v1/activities/me?limit=${limit}`),
    logManualActivity: (body: {
      competitionId?: string | null;
      metricType: string;
      value?: number;
      exerciseName?: string;
      sets?: number;
      reps?: number;
      weightKg?: number;
      recordedAt?: string;
    }) =>
      request('/api/v1/activities/manual', {
        method: 'POST',
        body: JSON.stringify(body),
      }),

    getAdminSettings: () => request<AdminSettings>('/api/v1/admin/settings'),
    updateAdminSettings: (body: {
      serverName?: string;
      publicBaseUrl?: string | null;
      authMode?: 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY';
      oidcEnabled?: boolean;
      authentikIssuerUrl?: string | null;
      authentikJwksUri?: string | null;
      authentikAndroidClientId?: string | null;
      authentikWebClientId?: string | null;
      authentikWebClientSecret?: string | null;
      apkDownloadUrl?: string;
    }) =>
      request<AdminSettings>('/api/v1/admin/settings', {
        method: 'PATCH',
        body: JSON.stringify(body),
      }),
    testOidcDiscovery: (issuerUrl: string) =>
      request<OidcDiscoveryResult>('/api/v1/admin/settings/test-oidc', {
        method: 'POST',
        body: JSON.stringify({ issuerUrl }),
      }),
    getAdminUsers: () => request<{ users: AdminUserItem[] }>('/api/v1/admin/users'),
    setUserAdmin: (userId: string, isAdmin: boolean) =>
      request(`/api/v1/admin/users/${userId}`, {
        method: 'PATCH',
        body: JSON.stringify({ isAdmin }),
      }),
  };
}
