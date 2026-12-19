export interface UserProfile {
  id: string;
  username: string;
  displayName: string;
  email: string | null;
  avatarUrl: string | null;
  totalXp: number;
  level: number;
  currentStreak: number;
  longestStreak: number;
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
  memberCount: number;
  activeCompetitionsCount: number;
}

export interface GuildMember {
  userId: string;
  role: 'OWNER' | 'ADMIN' | 'MEMBER';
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
  activeCompetitionsCount: number;
  members: GuildMember[];
}

export interface GuildLeaderboardEntry {
  rank: number;
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  role: string;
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
  startTime: string;
  endTime: string;
  status: 'UPCOMING' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
  calculatedXpPool: number;
  participantCount: number;
  joined: boolean;
  myCurrentValue: number;
  myRank: number | null;
  myXpAwarded: number;
  leaderValue: number;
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
  startTime: string;
  endTime: string;
  status: 'UPCOMING' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
  calculatedXpPool: number;
  joined: boolean;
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
    rank: number;
    xpAwarded: number;
    goalCompletedAt: string | null;
  }>;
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
}

export interface ActivityLogItem {
  id: string;
  source: string;
  metricType: string;
  value: number;
  recordedAt: string;
  metadata?: Record<string, unknown> | null;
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
    updateMe: (body: { displayName?: string; username?: string }) =>
      request<{ user: UserProfile }>('/api/v1/me', { method: 'PATCH', body: JSON.stringify(body) }),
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
    updateMemberRole: (guildId: string, userId: string, role: 'ADMIN' | 'MEMBER') =>
      request(`/api/v1/guilds/${guildId}/members/${userId}`, {
        method: 'PATCH',
        body: JSON.stringify({ role }),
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
    }) =>
      request<PreviewXpResponse>('/api/v1/competitions/preview-xp', {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    createCompetition: (body: {
      templateId?: string | null;
      guildId?: string | null;
      name: string;
      description?: string | null;
      sportCategory: string;
      metricType: string;
      winCondition: string;
      targetValue?: number | null;
      durationHours: number;
      saveAsTemplate?: boolean;
    }) =>
      request<CompetitionSummary>('/api/v1/competitions', {
        method: 'POST',
        body: JSON.stringify(body),
      }),
    joinCompetition: (id: string) => request(`/api/v1/competitions/${id}/join`, { method: 'POST' }),
    leaveCompetition: (id: string) => request(`/api/v1/competitions/${id}/leave`, { method: 'POST' }),
    cancelCompetition: (id: string) => request(`/api/v1/competitions/${id}/cancel`, { method: 'POST' }),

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
  };
}
