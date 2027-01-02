import type {
  Competition,
  Prisma,
  PrismaClient,
  Tiebreaker,
  TiebreakerOption,
  TiebreakerPhase,
  TiebreakerVote,
} from '@prisma/client';
import type { Redis } from 'ioredis';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import { isPersonal, zoneFor } from './calendar-service.js';
import { addDays, dateIn, logDate, startOfDate } from './day-service.js';
import { payOut, type ScoredCompetition } from './payout.js';
import { parseRulesConfig } from './rules-engine.js';
import { createNotification } from './stakes.js';
import {
  daysOf,
  describeRule,
  graceMs,
  playStart,
  ruleSchema,
  scorePlay,
  type PlayLog,
  type PlayState,
  type PlayedRule,
  type TiebreakerRule,
} from './tiebreaker-rules.js';

export { ruleSchema } from './tiebreaker-rules.js';

const HOUR = 3_600_000;
const MAX_ROUNDS = 3;
const PHASE_HOURS = { CONSENT: 48, SUGGEST: 48, VOTE: 24, JUDGE: 48 } as const;

type Db = PrismaClient | Prisma.TransactionClient;
type FullTiebreaker = Tiebreaker & { options: TiebreakerOption[]; votes: TiebreakerVote[] };

const inHours = (now: Date, hours: number) => new Date(now.getTime() + hours * HOUR);
const ruleOf = (json: unknown) => json as TiebreakerRule;
const timezoneOf = (competition: { rulesConfig: unknown }) =>
  parseRulesConfig(competition.rulesConfig)?.timezone ?? 'UTC';

/** More than half; with money on it everyone, since losing the play-off means paying. */
export function yesNeeded(players: number, stakeType: string): number {
  return stakeType === 'MONEY' ? players : Math.floor(players / 2) + 1;
}

async function tell(
  tx: Prisma.TransactionClient,
  competition: { id: string; name: string },
  userIds: string[],
  body: string,
): Promise<void> {
  for (const userId of userIds) {
    await createNotification(tx, {
      userId,
      type: 'TIEBREAKER',
      title: `Tiebreaker: ${competition.name}`,
      body,
      data: { competitionId: competition.id },
    });
  }
}

/** Holds the payout of a challenge that ended with [tied] sharing 1st, and asks them to play it off. */
export async function openTiebreaker(
  tx: Prisma.TransactionClient,
  competition: ScoredCompetition,
  tied: string[],
  poolXp: number,
  targetValue: number | null,
  now: Date,
): Promise<void> {
  await tx.competition.update({ where: { id: competition.id }, data: { calculatedXpPool: poolXp } });
  await tx.tiebreaker.create({
    data: {
      competitionId: competition.id,
      playerIds: tied,
      targetValue,
      deadline: inHours(now, PHASE_HOURS.CONSENT),
    },
  });
  if (competition.guildId) {
    await tx.guildEvent.create({
      data: {
        guildId: competition.guildId,
        eventType: 'COMPETITION_TIED',
        summary: `"${competition.name}" ended with ${tied.length} players tied for 1st.`,
        metadata: { competitionId: competition.id },
      },
    });
  }
  const rule =
    competition.stakeType === 'MONEY'
      ? 'Money is at stake, so everyone has to agree.'
      : 'More than half have to agree.';
  await tell(
    tx,
    competition,
    tied,
    `You tied for 1st with ${tied.length - 1} other(s). Play a tiebreaker, or split evenly? ${rule} You have 48 hours.`,
  );
}

type Played = Pick<Competition, 'id' | 'startDate' | 'rulesConfig'>;

/** Each player's zone: their own where the challenge runs on personal days, else the shared one. */
async function zonesOf(db: Db, competition: Played, players: string[]): Promise<Map<string, string>> {
  const users = await db.user.findMany({ where: { id: { in: players } }, select: { id: true, timezone: true } });
  return new Map(users.map((u) => [u.id, zoneFor(competition, u.timezone)]));
}

/** The first date, or Saturday for a weekend, that has not begun for any of these zones. */
function firstOpenDate(rule: PlayedRule, zones: string[], now: Date): string {
  const latest = zones.map((zone) => dateIn(now, zone)).sort().at(-1)!;
  let date = addDays(latest, 1);
  if (rule.type === 'MOST' && rule.weekend) {
    while (new Date(`${date}T00:00:00.000Z`).getUTCDay() !== 6) date = addDays(date, 1);
  }
  return date;
}

/** When play begins for the first player, and when each of its days is over for the last one. */
function playWindow(rule: PlayedRule, date: string, zones: string[]) {
  const begins = (n: number) => zones.map((zone) => startOfDate(addDays(date, n), zone).getTime());
  return {
    start: new Date(Math.min(...begins(0))),
    dayEnds: Array.from({ length: daysOf(rule) }, (_, i) => new Date(Math.max(...begins(i + 1)))),
  };
}

/** Days and their ends for a play-off under way, on personal dates or on the shared clock. */
async function playClock(
  db: Db,
  competition: Played,
  tiebreaker: Pick<Tiebreaker, 'playStart' | 'playDate'>,
  rule: PlayedRule,
  players: string[],
) {
  const zones = await zonesOf(db, competition, players);
  const shared = timezoneOf(competition);
  const first = tiebreaker.playDate ?? dateIn(tiebreaker.playStart!, shared);
  const window = playWindow(rule, first, players.map((id) => zones.get(id) ?? shared));
  return {
    ...window,
    first,
    zoneOf: (userId: string) => zones.get(userId) ?? shared,
    dayOf: (log: { userId: string; localDate: string | null; recordedAt: Date }) =>
      (Date.parse(logDate(tiebreaker.playDate ? log : { recordedAt: log.recordedAt }, zones.get(log.userId) ?? shared)) -
        Date.parse(first)) / 86_400_000,
  };
}

async function loadPlay(
  db: Db,
  competition: Played,
  tiebreaker: Pick<Tiebreaker, 'playStart' | 'playDate'>,
  rule: PlayedRule,
  players: string[],
  now: Date,
): Promise<PlayState> {
  const competitionId = competition.id;
  const { start, dayEnds, dayOf } = await playClock(db, competition, tiebreaker, rule, players);
  const rows = await db.activityLog.findMany({
    where: {
      userId: { in: players },
      metricType: rule.metricType,
      // A log's date can differ from its instant by up to a day and a bit either way.
      recordedAt: {
        gte: new Date(start.getTime() - 26 * HOUR),
        lt: new Date(dayEnds.at(-1)!.getTime() + 26 * HOUR),
      },
      OR: [{ competitionId: null }, { competitionId }],
    },
    select: { userId: true, value: true, recordedAt: true, localDate: true, competitionId: true, metadata: true },
  });
  const logs: PlayLog[] = rows.map((row) => {
    const name = (row.metadata as { exerciseName?: unknown } | null)?.exerciseName;
    return {
      userId: row.userId,
      value: row.value,
      recordedAt: row.recordedAt,
      day: dayOf(row),
      own: row.competitionId === competitionId,
      exerciseName: typeof name === 'string' ? name : null,
    };
  });
  return scorePlay(rule, players, logs, dayEnds, now);
}

/** Moves it on one phase if the current one is decided or out of time. Returns whether it did. */
async function step(
  tx: Prisma.TransactionClient,
  competition: ScoredCompetition,
  tiebreaker: FullTiebreaker,
  now: Date,
): Promise<boolean> {
  const inIt = new Set(competition.participants.map((p) => p.userId));
  // Someone may have deleted their account since.
  const players = tiebreaker.playerIds.filter((id) => inIt.has(id));
  const expired = now >= tiebreaker.deadline;
  const votes = tiebreaker.votes.filter(
    (v) => v.phase === tiebreaker.phase && v.round === tiebreaker.round && players.includes(v.userId),
  );

  const move = async (data: Prisma.TiebreakerUpdateInput, message: string) => {
    await tx.tiebreaker.update({ where: { id: tiebreaker.id }, data });
    await tell(tx, competition, players, message);
    return true;
  };
  const finish = async (winnerIds: string[], outcome: string) => {
    await tx.tiebreaker.update({
      where: { id: tiebreaker.id },
      data: { phase: 'DONE', winnerIds, outcome, deadline: now },
    });
    await payOut(tx, competition, {
      poolXp: competition.calculatedXpPool,
      targetValue: tiebreaker.targetValue,
      tiebreakWinners: winnerIds,
      now,
    });
    await tell(tx, competition, players, outcome);
    return true;
  };
  const split = (why: string) => finish(players, `${why} 1st place is shared.`);
  const win = async (winners: string[]) => {
    if (winners.length === players.length) return split('The tiebreaker ended in a tie again.');
    const users = await tx.user.findMany({ where: { id: { in: winners } }, select: { username: true } });
    const names = users.map((u) => u.username).join(' and ');
    return finish(winners, winners.length === 1 ? `${names} won the tiebreaker.` : `${names} tied again and share 1st place.`);
  };

  if (players.length < 2) {
    return tiebreaker.phase === 'DONE' ? false : split('There is nobody left to play against.');
  }

  switch (tiebreaker.phase) {
    case 'CONSENT': {
      const yes = votes.filter((v) => v.choices[0] === 'YES').length;
      const needed = yesNeeded(players.length, competition.stakeType);
      if (yes >= needed) {
        await tx.tiebreakerOption.create({
          data: { tiebreakerId: tiebreaker.id, rule: { type: 'SPLIT' } },
        });
        return move(
          { phase: 'SUGGEST', deadline: inHours(now, PHASE_HOURS.SUGGEST) },
          'It is on! Suggest how to settle it. You have 48 hours.',
        );
      }
      const open = players.length - votes.length;
      if (expired || yes + open < needed) return split('Not enough players wanted a tiebreaker.');
      return false;
    }

    case 'SUGGEST': {
      const answered = new Set([
        ...votes.map((v) => v.userId),
        ...tiebreaker.options.map((o) => o.userId),
      ]);
      if (!expired && !players.every((id) => answered.has(id))) return false;
      // The same idea twice would only split its votes.
      const seen = new Set<string>();
      for (const option of tiebreaker.options) {
        const key = describeRule(ruleOf(option.rule)).toLowerCase();
        if (seen.has(key)) await tx.tiebreakerOption.delete({ where: { id: option.id } });
        seen.add(key);
      }
      if (seen.size < 2) return split('Nobody suggested a tiebreaker.');
      return move(
        { phase: 'VOTE', round: 1, deadline: inHours(now, PHASE_HOURS.VOTE) },
        'Time to vote: tick every tiebreaker you would accept. You have 24 hours.',
      );
    }

    case 'VOTE': {
      if (!expired && votes.length < players.length) return false;
      if (votes.length === 0) return split('Nobody voted.');
      const count = (id: string) => votes.filter((v) => v.choices.includes(id)).length;
      const running = tiebreaker.options.filter((o) => o.active);
      const most = Math.max(...running.map((o) => count(o.id)));
      const top = running.filter((o) => count(o.id) === most);
      if (top.length > 1) {
        if (tiebreaker.round >= MAX_ROUNDS) return split(`The vote tied ${MAX_ROUNDS} times.`);
        await tx.tiebreakerOption.updateMany({
          where: { tiebreakerId: tiebreaker.id, id: { notIn: top.map((o) => o.id) } },
          data: { active: false },
        });
        return move(
          { round: tiebreaker.round + 1, deadline: inHours(now, PHASE_HOURS.VOTE) },
          `The vote tied between ${top.length} options. Vote again: you have 24 hours.`,
        );
      }

      const rule = ruleOf(top[0]!.rule);
      const label = describeRule(rule);
      if (rule.type === 'SPLIT') return split('The vote went for an even split.');
      const json = rule as unknown as Prisma.InputJsonValue;
      if (rule.type === 'CUSTOM') {
        return move(
          { phase: 'JUDGE', rule: json, deadline: inHours(now, rule.days * 24 + PHASE_HOURS.JUDGE) },
          `Chosen: ${label}. Once it is done, vote on who won.`,
        );
      }
      const timezone = timezoneOf(competition);
      const zones = [...(await zonesOf(tx, competition, players)).values()];
      const playDate = isPersonal(competition)
        ? firstOpenDate(rule, zones, now)
        : dateIn(playStart(rule, now, timezone), timezone);
      const window = playWindow(rule, playDate, zones);
      const weekend = rule.type === 'MOST' && rule.weekend;
      return move(
        {
          phase: 'PLAY',
          rule: json,
          playStart: window.start,
          playDate: isPersonal(competition) ? playDate : null,
          deadline: new Date(window.dayEnds.at(-1)!.getTime() + graceMs(rule)),
        },
        isPersonal(competition)
          ? `Chosen: ${label}. It starts at midnight${weekend ? ' on Saturday' : ''}; the challenge page shows your start time.`
          : `Chosen: ${label}. ${weekend ? 'It starts on Saturday' : 'It starts at the next midnight'} on this challenge's clock.`,
      );
    }

    case 'PLAY': {
      const state = await loadPlay(
        tx, competition, tiebreaker, ruleOf(tiebreaker.rule) as PlayedRule, players, now,
      );
      return state.winners ? win(state.winners) : false;
    }

    case 'JUDGE': {
      const needed = Math.floor(players.length / 2) + 1;
      const winner = players.find((id) => votes.filter((v) => v.choices[0] === id).length >= needed);
      if (winner) return win([winner]);
      return expired ? split('There was no majority on who won.') : false;
    }

    case 'DONE':
      return false;
  }
}

export type TiebreakerAction =
  | { phase: 'CONSENT' | 'VOTE' | 'JUDGE'; round: number; choices: string[] }
  | { phase: 'SUGGEST'; rule: TiebreakerRule | null };

type Refusal = { code: 400 | 403 | 404 | 409; error: string };

function check(tiebreaker: FullTiebreaker, action: TiebreakerAction): Refusal | null {
  const stale = { code: 409, error: 'The tiebreaker has moved on. Refresh and try again.' } as const;
  if (action.phase !== tiebreaker.phase) return stale;
  if (action.phase === 'SUGGEST') return null;
  if (action.round !== tiebreaker.round) return stale;
  const allowed =
    action.phase === 'CONSENT'
      ? ['YES', 'NO']
      : action.phase === 'JUDGE'
        ? tiebreaker.playerIds
        : tiebreaker.options.filter((o) => o.active).map((o) => o.id);
  const one = action.phase !== 'VOTE';
  if (action.choices.some((c) => !allowed.includes(c)) || (one && action.choices.length !== 1)) {
    return { code: 400, error: 'That is not one of the options.' };
  }
  return null;
}

/** Runs [action] under a lock, then moves the tiebreaker on as far as it goes. */
async function withTiebreaker(
  prisma: PrismaClient,
  redis: Redis | null,
  competitionId: string,
  now: Date,
  action?: (tx: Prisma.TransactionClient, tiebreaker: FullTiebreaker) => Promise<Refusal | null>,
): Promise<Refusal | { phase: TiebreakerPhase; round: number }> {
  const { result, paidGuild } = await prisma.$transaction(async (tx) => {
    await tx.$queryRaw`SELECT id FROM tiebreakers WHERE competition_id = ${competitionId}::uuid FOR UPDATE`;
    const load = () =>
      tx.tiebreaker.findUnique({
        where: { competitionId },
        include: {
          options: { orderBy: { createdAt: 'asc' } },
          votes: true,
          competition: { include: { participants: true } },
        },
      });
    let current = await load();
    if (!current) {
      return { result: { code: 404, error: 'There is no tiebreaker here.' } as Refusal, paidGuild: null };
    }
    const wasDone = current.phase === 'DONE';
    // First catch up with the clock, so an answer after the deadline does not count.
    while (await step(tx, current.competition, current, now)) current = (await load())!;
    const refusal = action ? await action(tx, current) : null;
    if (action && !refusal) {
      current = (await load())!;
      while (await step(tx, current.competition, current, now)) current = (await load())!;
    }
    return {
      result: refusal ?? { phase: current.phase, round: current.round },
      paidGuild: !wasDone && current.phase === 'DONE' ? current.competition.guildId : null,
    };
  }, { timeout: 30_000 });
  if (paidGuild) await invalidateGuildLeaderboardCache(redis, paidGuild);
  return result;
}

export async function actOnTiebreaker(
  prisma: PrismaClient,
  redis: Redis | null,
  competitionId: string,
  userId: string,
  action: TiebreakerAction,
  now = new Date(),
) {
  return withTiebreaker(prisma, redis, competitionId, now, async (tx, tiebreaker) => {
    if (!tiebreaker.playerIds.includes(userId)) {
      return { code: 403, error: 'Only the tied players decide this.' };
    }
    const refusal = check(tiebreaker, action);
    if (refusal) return refusal;

    const { id: tiebreakerId, round } = tiebreaker;
    const vote = async (choices: string[]) => {
      const key = { tiebreakerId, phase: action.phase, round, userId };
      await tx.tiebreakerVote.upsert({
        where: { tiebreakerId_phase_round_userId: key },
        create: { ...key, choices },
        update: { choices },
      });
    };
    if (action.phase !== 'SUGGEST') {
      await vote([...new Set(action.choices)]);
    } else if (action.rule) {
      const rule = action.rule as unknown as Prisma.InputJsonValue;
      await tx.tiebreakerOption.upsert({
        where: { tiebreakerId_userId: { tiebreakerId, userId } },
        create: { tiebreakerId, userId, rule },
        update: { rule },
      });
    } else {
      await vote(['SKIP']);
    }
    return null;
  });
}

/** Called every minute: closes phases that ran out and play-offs that are decided. */
export async function advanceDueTiebreakers(
  prisma: PrismaClient,
  redis: Redis | null,
  now = new Date(),
): Promise<void> {
  const due = await prisma.tiebreaker.findMany({
    where: {
      OR: [
        { phase: { not: 'DONE' }, deadline: { lte: now } },
        { phase: 'PLAY', playStart: { lte: now } },
      ],
    },
    select: { competitionId: true },
  });
  const results = await Promise.allSettled(
    due.map(({ competitionId }) => withTiebreaker(prisma, redis, competitionId, now)),
  );
  const failed = results.find((r): r is PromiseRejectedResult => r.status === 'rejected');
  if (failed) throw failed.reason;
}

/** What the challenge page shows. Who voted is open; what they voted stays hidden until the round closes. */
export async function tiebreakerView(
  prisma: PrismaClient,
  competition: Competition & { participants: Array<{ userId: string }> },
  tiebreaker: FullTiebreaker,
  viewerId: string,
  now = new Date(),
) {
  const players = tiebreaker.playerIds.filter((id) => competition.participants.some((p) => p.userId === id));
  const { phase, round } = tiebreaker;
  const current = tiebreaker.votes.filter((v) => v.phase === phase && v.round === round);
  const suggested = tiebreaker.options.flatMap((o) => (o.userId ? [o.userId] : []));
  const rule = tiebreaker.rule ? ruleOf(tiebreaker.rule) : null;
  const counted = phase === 'VOTE' ? round - 1 : round;
  const closed = tiebreaker.votes.filter((v) => v.phase === 'VOTE' && v.round === counted);

  const played = rule && tiebreaker.playStart && rule.type !== 'CUSTOM' && rule.type !== 'SPLIT' ? rule : null;
  const play = played
    ? await loadPlay(prisma, competition, tiebreaker, played, players, phase === 'DONE' ? tiebreaker.deadline : now)
    : null;
  // The page shows the viewer their own first and last midnight.
  const clock = played ? await playClock(prisma, competition, tiebreaker, played, players) : null;
  const mine = clock && (players.includes(viewerId) ? clock.zoneOf(viewerId) : null);

  return {
    phase,
    round,
    maxRounds: MAX_ROUNDS,
    deadline: tiebreaker.deadline.toISOString(),
    playerIds: players,
    isPlayer: players.includes(viewerId),
    needed:
      phase === 'CONSENT' ? yesNeeded(players.length, competition.stakeType) : Math.floor(players.length / 2) + 1,
    answeredIds: [...new Set([...current.map((v) => v.userId), ...(phase === 'SUGGEST' ? suggested : [])])],
    myChoices: current.find((v) => v.userId === viewerId)?.choices ?? [],
    options: [...tiebreaker.options]
      .sort((a, b) => a.createdAt.getTime() - b.createdAt.getTime())
      .map((o) => ({
        id: o.id,
        userId: o.userId,
        label: describeRule(ruleOf(o.rule)),
        active: o.active,
        votes: closed.length > 0 ? closed.filter((v) => v.choices.includes(o.id)).length : null,
      })),
    chosen: rule ? describeRule(rule) : null,
    metricType: played?.metricType ?? null,
    exercise: played?.exercise ?? null,
    playStart: (mine ? startOfDate(clock!.first, mine) : tiebreaker.playStart)?.toISOString() ?? null,
    playEnd: played
      ? (mine ? startOfDate(addDays(clock!.first, daysOf(played)), mine) : clock!.dayEnds.at(-1)!).toISOString()
      : null,
    todayTarget: play?.todayTarget ?? null,
    standings: play?.standings ?? [],
    outcome: tiebreaker.outcome,
    winnerIds: tiebreaker.winnerIds,
  };
}
