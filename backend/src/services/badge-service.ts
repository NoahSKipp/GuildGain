import type { PrismaClient } from '@prisma/client';

export interface BadgeDto {
  id: string;
  title: string;
  description: string;
  icon: string;
  unlocked: boolean;
}

export async function computeUserBadges(prisma: PrismaClient, userId: string): Promise<BadgeDto[]> {
  const [user, winsCount, ownedGuildsCount, stepSum, volumeSum] = await Promise.all([
    prisma.user.findUnique({ where: { id: userId }, select: { totalXp: true, longestStreak: true } }),
    prisma.competitionParticipant.count({
      // A shared 1st place is a win for everyone in it.
      where: {
        userId,
        finalRank: 1,
        isEliminated: false,
        competition: { status: 'COMPLETED', winnerUserId: { not: null } },
      },
    }),
    prisma.guild.count({ where: { ownerId: userId } }),
    prisma.activityLog.aggregate({
      where: { userId, metricType: 'STEPS' },
      _sum: { value: true },
    }),
    prisma.activityLog.aggregate({
      where: { userId, metricType: 'VOLUME_KG' },
      _sum: { value: true },
    }),
  ]);

  const totalSteps = stepSum._sum.value ?? 0;
  const totalVolume = volumeSum._sum.value ?? 0;
  const totalXp = user?.totalXp ?? 0;
  const longestStreak = user?.longestStreak ?? 0;

  return [
    {
      id: 'first_victory',
      title: 'First Victory',
      description: 'Win your first fitness competition.',
      icon: 'trophy',
      unlocked: winsCount >= 1,
    },
    {
      id: 'guild_founder',
      title: 'Guild Founder',
      description: 'Create and lead a GuildGain squad.',
      icon: 'shield',
      unlocked: ownedGuildsCount >= 1,
    },
    {
      id: 'streak_7',
      title: '7-Day Momentum',
      description: 'Log activity 7 consecutive days.',
      icon: 'flame',
      unlocked: longestStreak >= 7,
    },
    {
      id: 'steps_100k',
      title: '100K Stepper',
      description: 'Accumulate 100,000 lifetime steps.',
      icon: 'footprints',
      unlocked: totalSteps >= 100_000,
    },
    {
      id: 'volume_50t',
      title: '50-Ton Lifter',
      description: 'Lift 50,000 kg of total gym volume.',
      icon: 'dumbbell',
      unlocked: totalVolume >= 50_000,
    },
    {
      id: 'xp_veteran',
      title: 'XP Veteran',
      description: 'Earn 1,000 lifetime XP.',
      icon: 'star',
      unlocked: totalXp >= 1_000,
    },
  ];
}
