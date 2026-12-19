import { MetricType, Prisma, PrismaClient, SportCategory, WinCondition } from '@prisma/client';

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
  unitLabel?: string | null;
  rulesConfig?: Prisma.InputJsonValue | null;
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
  {
    id: '11111111-1111-4111-8111-111111111009',
    name: '365 Progressive Pushups',
    description: 'Start at 1 pushup on Day 1 and add +1 every single day for a year (66,795 total). Includes 3 grace days.',
    sportCategory: SportCategory.STRENGTH,
    metricType: MetricType.REPS,
    winCondition: WinCondition.DAILY_QUOTA_STREAK,
    defaultTargetValue: 66795,
    defaultDurationHours: 8736, // 364 days span => 365 inclusive calendar days
    unitLabel: 'pushups',
    rulesConfig: {
      version: 1,
      unitLabel: 'pushups',
      exerciseFilter: 'Pushups',
      timezone: 'UTC',
      cadence: 'DAILY',
      progression: {
        type: 'LINEAR',
        baseTarget: 1,
        increment: 1,
      },
      carryOverMode: 'NONE',
      gracePeriods: 3,
      eliminateOnMiss: false,
    },
  },
  {
    id: '11111111-1111-4111-8111-111111111010',
    name: 'Burpee Survival Ladder',
    description: '10 burpees on Day 1, +5 every day. Miss more than 1 grace day and you are eliminated.',
    sportCategory: SportCategory.GENERAL_FITNESS,
    metricType: MetricType.REPS,
    winCondition: WinCondition.LAST_STANDING,
    defaultTargetValue: 2475,
    defaultDurationHours: 696, // 30 inclusive days
    unitLabel: 'burpees',
    rulesConfig: {
      version: 1,
      unitLabel: 'burpees',
      exerciseFilter: 'Burpees',
      timezone: 'UTC',
      cadence: 'DAILY',
      progression: {
        type: 'LINEAR',
        baseTarget: 10,
        increment: 5,
      },
      carryOverMode: 'NONE',
      gracePeriods: 1,
      eliminateOnMiss: true,
    },
  },
  {
    id: '11111111-1111-4111-8111-111111111011',
    name: 'Weekday 10K Step Habit',
    description: 'Hit 10,000 steps Mon–Fri over 4 weeks. Extra steps bank forward into the next workday.',
    sportCategory: SportCategory.WALKING,
    metricType: MetricType.STEPS,
    winCondition: WinCondition.DAILY_QUOTA_STREAK,
    defaultTargetValue: 200000,
    defaultDurationHours: 648, // 28 days inclusive
    unitLabel: 'steps',
    rulesConfig: {
      version: 1,
      unitLabel: 'steps',
      timezone: 'UTC',
      cadence: 'DAILY',
      activeDaysOfWeek: [1, 2, 3, 4, 5],
      progression: {
        type: 'FIXED',
        baseTarget: 10000,
      },
      carryOverMode: 'BANK_SURPLUS',
      gracePeriods: 2,
      eliminateOnMiss: false,
    },
  },
  {
    id: '11111111-1111-4111-8111-111111111012',
    name: 'All-Sport Guild Decathlon',
    description: 'Multi-metric 14-day scoring: combine running, steps, lifting, reps, and active min with a 1.5x weekend bonus and 250 pt daily cap.',
    sportCategory: SportCategory.GENERAL_FITNESS,
    metricType: MetricType.CUSTOM_POINTS,
    winCondition: WinCondition.MULTI_METRIC_POINTS,
    defaultTargetValue: 1500,
    defaultDurationHours: 336,
    unitLabel: 'pts',
    rulesConfig: {
      version: 1,
      unitLabel: 'pts',
      timezone: 'UTC',
      cadence: 'NONE',
      carryOverMode: 'NONE',
      gracePeriods: 0,
      eliminateOnMiss: false,
      dailyCap: 250,
      weekendMultiplier: 1.5,
      metricWeights: [
        { metricType: 'DISTANCE_KM', pointsPerUnit: 10, label: 'Run/Bike km' },
        { metricType: 'STEPS', pointsPerUnit: 0.002, label: 'Steps' },
        { metricType: 'VOLUME_KG', pointsPerUnit: 0.01, label: 'Volume kg' },
        { metricType: 'REPS', pointsPerUnit: 0.5, label: 'Reps' },
        { metricType: 'ACTIVE_MINUTES', pointsPerUnit: 1, label: 'Active min' },
      ],
    },
  },
];

export async function seedPresets(client: PrismaClient = prisma): Promise<void> {
  for (const preset of SYSTEM_PRESETS) {
    const unitLabel = preset.unitLabel ?? null;
    const rulesConfig = preset.rulesConfig ?? Prisma.DbNull;
    await client.competitionTemplate.upsert({
      where: { id: preset.id },
      create: {
        id: preset.id,
        name: preset.name,
        description: preset.description,
        sportCategory: preset.sportCategory,
        metricType: preset.metricType,
        winCondition: preset.winCondition,
        defaultTargetValue: preset.defaultTargetValue,
        defaultDurationHours: preset.defaultDurationHours,
        unitLabel,
        rulesConfig,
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
        unitLabel,
        rulesConfig,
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
