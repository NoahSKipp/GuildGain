import type { MetricType, SportCategory, WinCondition } from '@prisma/client';

export const BASE_XP = 100;
export const MAX_POOL_XP = 10_000;
export const MIN_DURATION_HOURS = 1;
export const MIN_ACTIVE_PARTICIPANTS = 2;
export const MAX_PARTICIPATION_MULTIPLIER = 2.5;
export const MIN_EFFORT_SCORE = 0.25;
export const MAX_EFFORT_SCORE = 10.0;
const TIE_EPSILON = 1e-6;

export const METRIC_REFERENCE_UNITS: Record<MetricType, number> = {
  DISTANCE_KM: 5,
  STEPS: 10_000,
  VOLUME_KG: 10_000,
  ACTIVE_MINUTES: 60,
  CALORIES_KCAL: 500,
  WORKOUT_COUNT: 3,
  REPS: 100,
  DURATION_SECONDS: 300,
  CUSTOM_POINTS: 100,
};

export const METRIC_MIN_THRESHOLDS: Record<MetricType, number> = {
  DISTANCE_KM: 1,
  STEPS: 1_000,
  VOLUME_KG: 500,
  ACTIVE_MINUTES: 15,
  CALORIES_KCAL: 100,
  WORKOUT_COUNT: 1,
  REPS: 10,
  DURATION_SECONDS: 30,
  CUSTOM_POINTS: 10,
};

export const SPORT_INTENSITY_MULTIPLIERS: Record<SportCategory, number> = {
  RUNNING: 1.25,
  STRENGTH: 1.2,
  SWIMMING: 1.25,
  CYCLING: 1.15,
  GENERAL_FITNESS: 1.05,
  WALKING: 1.0,
};

export interface XpPoolInput {
  sportCategory: SportCategory;
  metricType: MetricType;
  winCondition: WinCondition;
  targetValue?: number | null;
  durationHours: number;
  activeParticipants: number;
  averageWinningOutput?: number | null;
}

export interface XpPoolResult {
  poolXp: number;
  effortScore: number;
  durationFactor: number;
  participationMultiplier: number;
  effectiveValue: number;
  ineligibleReason: string | null;
}

export interface ParticipantScore {
  userId: string;
  currentValue: number;
  goalCompletedAt?: Date | null;
  completedPeriods?: number;
  missedPeriods?: number;
  isEliminated?: boolean;
}

export interface RankedParticipantPayout {
  userId: string;
  currentValue: number;
  goalCompletedAt: Date | null;
  completedPeriods: number;
  missedPeriods: number;
  isEliminated: boolean;
  isActive: boolean;
  finalRank: number;
  xpAwarded: number;
}

export interface LevelProgress {
  level: number;
  totalXp: number;
  xpIntoCurrentLevel: number;
  xpForNextLevel: number;
  progress: number;
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

export function calculateXpPool(input: XpPoolInput): XpPoolResult {
  const minThreshold = METRIC_MIN_THRESHOLDS[input.metricType];
  const referenceUnit = METRIC_REFERENCE_UNITS[input.metricType];
  const sportMultiplier = SPORT_INTENSITY_MULTIPLIERS[input.sportCategory];

  const durationDays = Math.max(0, input.durationHours) / 24;
  const durationFactor = Number((1 + 0.35 * Math.log(durationDays + 1)).toFixed(4));
  const participationMultiplier = Number(
    Math.min(
      MAX_PARTICIPATION_MULTIPLIER,
      1 + 0.15 * Math.max(0, input.activeParticipants - 1),
    ).toFixed(4),
  );

  // Determine effective task difficulty value
  let effectiveValue = 0;
  if (input.winCondition === 'MOST_IN_TIMEFRAME' || input.winCondition === 'MULTI_METRIC_POINTS') {
    effectiveValue =
      input.averageWinningOutput && input.averageWinningOutput > 0
        ? input.averageWinningOutput
        : input.targetValue && input.targetValue > 0
          ? input.targetValue
          : referenceUnit;
  } else if (
    input.winCondition === 'DAILY_QUOTA_STREAK' ||
    input.winCondition === 'LAST_STANDING'
  ) {
    effectiveValue =
      input.targetValue && input.targetValue > 0
        ? input.targetValue
        : input.averageWinningOutput && input.averageWinningOutput > 0
          ? input.averageWinningOutput
          : referenceUnit;
  } else {
    effectiveValue =
      input.targetValue && input.targetValue > 0
        ? input.targetValue
        : input.averageWinningOutput && input.averageWinningOutput > 0
          ? input.averageWinningOutput
          : 0;
  }

  if (input.durationHours < MIN_DURATION_HOURS) {
    return {
      poolXp: 0,
      effortScore: 0,
      durationFactor,
      participationMultiplier,
      effectiveValue,
      ineligibleReason: `Minimum competition duration is ${MIN_DURATION_HOURS} hour(s).`,
    };
  }

  if (input.activeParticipants < MIN_ACTIVE_PARTICIPANTS) {
    return {
      poolXp: 0,
      effortScore: 0,
      durationFactor,
      participationMultiplier,
      effectiveValue,
      ineligibleReason: `Minimum ${MIN_ACTIVE_PARTICIPANTS} active participants required for competitive XP.`,
    };
  }

  if (effectiveValue < minThreshold) {
    return {
      poolXp: 0,
      effortScore: 0,
      durationFactor,
      participationMultiplier,
      effectiveValue,
      ineligibleReason: `Target/output (${effectiveValue}) is below minimum threshold (${minThreshold}) for ${input.metricType}.`,
    };
  }

  const normalizedUnits = effectiveValue / referenceUnit;
  const effortScore = Number(
    clamp(Math.pow(normalizedUnits, 0.75) * sportMultiplier, MIN_EFFORT_SCORE, MAX_EFFORT_SCORE).toFixed(4),
  );

  const rawPool = Math.round(BASE_XP * effortScore * durationFactor * participationMultiplier);
  const poolXp = Math.min(MAX_POOL_XP, rawPool);

  return {
    poolXp,
    effortScore,
    durationFactor,
    participationMultiplier,
    effectiveValue,
    ineligibleReason: null,
  };
}

export function compareParticipantsForCondition<
  T extends {
    userId?: string;
    currentValue: number;
    goalCompletedAt?: Date | null;
    completedPeriods?: number;
    isEliminated?: boolean;
  },
>(a: T, b: T, winCondition: WinCondition): number {
  const aElim = Boolean(a.isEliminated);
  const bElim = Boolean(b.isEliminated);
  if (aElim !== bElim) return aElim ? 1 : -1;

  if (winCondition === 'LAST_STANDING') {
    const cpDiff = (b.completedPeriods ?? 0) - (a.completedPeriods ?? 0);
    if (cpDiff !== 0) return cpDiff;
  } else if (winCondition === 'DAILY_QUOTA_STREAK') {
    const cpDiff = (b.completedPeriods ?? 0) - (a.completedPeriods ?? 0);
    if (cpDiff !== 0) return cpDiff;
  } else if (winCondition === 'FIRST_TO_GOAL') {
    const aDone = a.goalCompletedAt != null;
    const bDone = b.goalCompletedAt != null;
    if (aDone && bDone) {
      const diff = a.goalCompletedAt!.getTime() - b.goalCompletedAt!.getTime();
      if (diff !== 0) return diff;
    } else if (aDone !== bDone) {
      return aDone ? -1 : 1;
    }
  }
  if (Math.abs(b.currentValue - a.currentValue) >= TIE_EPSILON) {
    return b.currentValue - a.currentValue;
  }
  return (a.userId ?? '').localeCompare(b.userId ?? '');
}

function areParticipantsTied(
  a: ParticipantScore,
  b: ParticipantScore,
  winCondition: WinCondition,
): boolean {
  if (Boolean(a.isEliminated) !== Boolean(b.isEliminated)) return false;

  if (winCondition === 'LAST_STANDING') {
    if ((a.completedPeriods ?? 0) !== (b.completedPeriods ?? 0)) return false;
  } else if (winCondition === 'DAILY_QUOTA_STREAK') {
    const cleared = a.completedPeriods ?? 0;
    if (cleared !== (b.completedPeriods ?? 0)) return false;
    // Showing up is the whole contest: reps beyond the quota do not break a tie.
    if (cleared > 0) return true;
  } else if (winCondition === 'FIRST_TO_GOAL') {
    const aFinished = a.goalCompletedAt != null;
    const bFinished = b.goalCompletedAt != null;
    if (aFinished && bFinished) {
      return a.goalCompletedAt!.getTime() === b.goalCompletedAt!.getTime();
    }
    if (aFinished !== bFinished) return false;
  }
  return Math.abs(a.currentValue - b.currentValue) < TIE_EPSILON;
}

/** Places for an already sorted table, shared on ties: 1, 1, 3. */
export function sharedRanks(sorted: ParticipantScore[], winCondition: WinCondition): number[] {
  const ranks: number[] = [];
  sorted.forEach((p, i) => {
    ranks.push(i > 0 && areParticipantsTied(sorted[i - 1]!, p, winCondition) ? ranks[i - 1]! : i + 1);
  });
  return ranks;
}

export function rankAndDistributeXp(params: {
  poolXp: number;
  winCondition: WinCondition;
  targetValue?: number | null;
  metricType: MetricType;
  participants: ParticipantScore[];
  /** Who came out of a tiebreaker on top; the others they were tied with share the next place. */
  tiebreakWinners?: string[];
}): RankedParticipantPayout[] {
  const { poolXp, winCondition, targetValue, metricType, participants } = params;
  const minThreshold = METRIC_MIN_THRESHOLDS[metricType];

  const enriched = participants.map((p) => {
    const completedPeriods = p.completedPeriods ?? 0;
    const missedPeriods = p.missedPeriods ?? 0;
    const isEliminated = Boolean(p.isEliminated);
    const meetsThreshold = p.currentValue + TIE_EPSILON >= minThreshold;
    const isActive =
      winCondition === 'GOAL_COMPLETION' && targetValue != null && targetValue > 0
        ? meetsThreshold && p.currentValue + TIE_EPSILON >= targetValue
        : winCondition === 'DAILY_QUOTA_STREAK' || winCondition === 'LAST_STANDING'
          ? completedPeriods >= 1 || meetsThreshold
          : meetsThreshold;
    return {
      userId: p.userId,
      currentValue: p.currentValue,
      goalCompletedAt: p.goalCompletedAt ?? null,
      completedPeriods,
      missedPeriods,
      isEliminated,
      isActive,
    };
  });

  // Sort leaderboard order
  const sorted = [...enriched].sort((a, b) => compareParticipantsForCondition(a, b, winCondition));
  const ranks = sharedRanks(sorted, winCondition);
  const winners = new Set(params.tiebreakWinners);
  const tied = ranks.filter((rank) => rank === 1).length;
  const won = sorted.slice(0, tied).filter((p) => winners.has(p.userId)).length;
  if (won > 0 && won < tied) {
    const top = sorted.slice(0, tied);
    sorted.splice(0, tied, ...top.filter((p) => winners.has(p.userId)), ...top.filter((p) => !winners.has(p.userId)));
    ranks.fill(won + 1, won, tied);
  }

  // Assign standard competition ranks (1, 1, 3...)
  const results: RankedParticipantPayout[] = sorted.map((p, i) => ({
    ...p,
    finalRank: ranks[i]!,
    xpAwarded: 0,
  }));

  const activeCount = results.filter((r) => r.isActive).length;
  const eligibleIndices = results
    .map((r, idx) => (r.isActive && !r.isEliminated ? idx : -1))
    .filter((idx) => idx >= 0);

  if (poolXp <= 0 || activeCount < MIN_ACTIVE_PARTICIPANTS || eligibleIndices.length === 0) {
    return results;
  }

  // Payout slot weights: sole survivor gets 100%; 2-3 active => [1.0]; 4+ active => [0.75, 0.25]
  const useTopHeavy = eligibleIndices.length > 1 && activeCount >= 4;
  const slotWeights = useTopHeavy ? [0.75, 0.25] : [1.0];
  const exactFirstSlot = useTopHeavy ? Math.round(poolXp * 0.75) : poolXp;
  const exactSecondSlot = useTopHeavy ? poolXp - exactFirstSlot : 0;
  const exactSlots = useTopHeavy ? [exactFirstSlot, exactSecondSlot] : [poolXp];

  // Distribute XP across eligible (active & non-disqualified) participants grouped by tie rank
  let pos = 0;
  while (pos < eligibleIndices.length) {
    const groupStartIdx = eligibleIndices[pos]!;
    const groupRank = results[groupStartIdx]!.finalRank;
    let groupEnd = pos;
    while (
      groupEnd + 1 < eligibleIndices.length &&
      results[eligibleIndices[groupEnd + 1]!]!.finalRank === groupRank
    ) {
      groupEnd++;
    }

    const tieCount = groupEnd - pos + 1;

    if (tieCount === 1) {
      if (pos < exactSlots.length) {
        results[groupStartIdx]!.xpAwarded = exactSlots[pos]!;
      }
    } else {
      let combinedWeight = 0;
      for (let slot = pos; slot <= groupEnd; slot++) {
        if (slot < slotWeights.length) {
          combinedWeight += slotWeights[slot]!;
        }
      }
      const perPlayerXp = combinedWeight > 0 ? Math.floor((poolXp * combinedWeight) / tieCount) : 0;
      for (let slot = pos; slot <= groupEnd; slot++) {
        results[eligibleIndices[slot]!]!.xpAwarded = perPlayerXp;
      }
    }

    pos = groupEnd + 1;
  }

  return results;
}

export function xpRequiredForNextLevel(level: number): number {
  const safeLevel = Math.max(1, Math.floor(level));
  return Math.round(100 * Math.pow(safeLevel, 1.5));
}

export function getLevelProgress(totalXp: number): LevelProgress {
  const safeXp = Math.max(0, Math.floor(totalXp));
  let level = 1;
  let remaining = safeXp;

  while (true) {
    const required = xpRequiredForNextLevel(level);
    if (remaining < required) {
      return {
        level,
        totalXp: safeXp,
        xpIntoCurrentLevel: remaining,
        xpForNextLevel: required,
        progress: Number((remaining / required).toFixed(4)),
      };
    }
    remaining -= required;
    level++;
  }
}

export function calculateStrengthVolumeKg(sets: number, reps: number, weightKg: number): number {
  if (sets < 1 || reps < 1 || weightKg < 0) {
    throw new Error('sets and reps must be >= 1, and weightKg must be >= 0');
  }
  return Number((sets * reps * weightKg).toFixed(2));
}
