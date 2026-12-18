import { MetricType, PrismaClient, SportCategory, WinCondition } from '@prisma/client';

const prisma = new PrismaClient();

export const SYSTEM_PRESETS: Array<{
  id: string;
  name: string;
  description: string;
  sportCategory: SportCategory;
  metricType: MetricType;
  winCondition: WinCondition;
  defaultTargetValue: number;
  defaultDurationHours: number;
}> = [
  {
    id: '11111111-1111-4111-8111-111111111001',
    name: 'Weekend 10K Race',
    description: 'First runner to log 10 km over the weekend takes the crown.',
    sportCategory: SportCategory.RUNNING,
    metricType: MetricType.DISTANCE_KM,
    winCondition: WinCondition.FIRST_TO_GOAL,
    defaultTargetValue: 10,
    defaultDurationHours: 48,
  },
  {
    id: '11111111-1111-4111-8111-111111111002',
    name: 'Monthly Distance Grinder',
    description: 'Stack the highest total running distance across 30 days.',
    sportCategory: SportCategory.RUNNING,
    metricType: MetricType.DISTANCE_KM,
    winCondition: WinCondition.MOST_IN_TIMEFRAME,
    defaultTargetValue: 100,
    defaultDurationHours: 720,
  },
  {
    id: '11111111-1111-4111-8111-111111111003',
    name: '100k Steps Sprint',
    description: 'Race your friends to 100,000 verified steps within 7 days.',
    sportCategory: SportCategory.WALKING,
    metricType: MetricType.STEPS,
    winCondition: WinCondition.FIRST_TO_GOAL,
    defaultTargetValue: 100000,
    defaultDurationHours: 168,
  },
  {
    id: '11111111-1111-4111-8111-111111111004',
    name: '7-Day Step King',
    description: 'Most cumulative steps over a full 7-day stretch.',
    sportCategory: SportCategory.WALKING,
    metricType: MetricType.STEPS,
    winCondition: WinCondition.MOST_IN_TIMEFRAME,
    defaultTargetValue: 70000,
    defaultDurationHours: 168,
  },
  {
    id: '11111111-1111-4111-8111-111111111005',
    name: 'Iron Volume Week',
    description: 'Highest total gym volume lifted (kg) across 7 days.',
    sportCategory: SportCategory.STRENGTH,
    metricType: MetricType.VOLUME_KG,
    winCondition: WinCondition.MOST_IN_TIMEFRAME,
    defaultTargetValue: 25000,
    defaultDurationHours: 168,
  },
  {
    id: '11111111-1111-4111-8111-111111111006',
    name: '50-Ton Club',
    description: 'First lifter to move 50,000 kg of total training volume.',
    sportCategory: SportCategory.STRENGTH,
    metricType: MetricType.VOLUME_KG,
    winCondition: WinCondition.FIRST_TO_GOAL,
    defaultTargetValue: 50000,
    defaultDurationHours: 336,
  },
  {
    id: '11111111-1111-4111-8111-111111111007',
    name: 'Active Burn',
    description: 'Burn the most active calories in 14 days of cardio.',
    sportCategory: SportCategory.CYCLING,
    metricType: MetricType.CALORIES_KCAL,
    winCondition: WinCondition.MOST_IN_TIMEFRAME,
    defaultTargetValue: 7000,
    defaultDurationHours: 336,
  },
  {
    id: '11111111-1111-4111-8111-111111111008',
    name: 'Zone 2 Endurance',
    description: 'Log the most active endurance minutes in 7 days.',
    sportCategory: SportCategory.CYCLING,
    metricType: MetricType.ACTIVE_MINUTES,
    winCondition: WinCondition.MOST_IN_TIMEFRAME,
    defaultTargetValue: 300,
    defaultDurationHours: 168,
  },
];

export async function seedPresets(client: PrismaClient = prisma): Promise<void> {
  for (const preset of SYSTEM_PRESETS) {
    await client.competitionTemplate.upsert({
      where: { id: preset.id },
      create: {
        ...preset,
        isSystemPreset: true,
        creatorId: null,
        guildId: null,
      },
      update: {
        name: preset.name,
        description: preset.description,
        sportCategory: preset.sportCategory,
        metricType: preset.metricType,
        winCondition: preset.winCondition,
        defaultTargetValue: preset.defaultTargetValue,
        defaultDurationHours: preset.defaultDurationHours,
        isSystemPreset: true,
      },
    });
  }
}

const isDirectExecution = process.argv[1]?.includes('seed');

if (isDirectExecution) {
  seedPresets()
    .then(() => {
      console.log(`[seed] Upserted ${SYSTEM_PRESETS.length} sports competition presets.`);
    })
    .catch((err) => {
      console.error('[seed] Failed to seed presets:', err);
      process.exitCode = 1;
    })
    .finally(async () => {
      await prisma.$disconnect();
    });
}
