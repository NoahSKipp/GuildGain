import type { PrismaClient, ProgressPhotoPolicy } from '@prisma/client';

/** Start of the current photo window (Monday 00:00 UTC for WEEKLY, 1st of month for MONTHLY). */
export function photoWindowStart(policy: ProgressPhotoPolicy, now: Date): Date | null {
  if (policy === 'WEEKLY') {
    const d = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
    const dow = (d.getUTCDay() + 6) % 7; // Monday = 0
    d.setUTCDate(d.getUTCDate() - dow);
    return d;
  }
  if (policy === 'MONTHLY') {
    return new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), 1));
  }
  return null;
}

export function photoWindowEnd(policy: ProgressPhotoPolicy, start: Date): Date | null {
  if (policy === 'WEEKLY') return new Date(start.getTime() + 7 * 86_400_000);
  if (policy === 'MONTHLY') {
    return new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + 1, 1));
  }
  return null;
}

export interface PhotoStatus {
  policy: ProgressPhotoPolicy;
  required: boolean;
  satisfied: boolean;
  /** For WEEKLY / MONTHLY: when the current window ends (next photo due after). */
  windowEndsAt: string | null;
  message: string;
}

export async function getPhotoStatus(
  prisma: PrismaClient,
  competition: { id: string; photoPolicy: ProgressPhotoPolicy },
  userId: string,
  now = new Date(),
): Promise<PhotoStatus> {
  const policy = competition.photoPolicy;
  if (policy === 'NONE') {
    return { policy, required: false, satisfied: true, windowEndsAt: null, message: 'No photos required.' };
  }
  if (policy === 'EVERY_LOG') {
    return {
      policy,
      required: true,
      satisfied: false,
      windowEndsAt: null,
      message: 'Attach a progress photo to every log.',
    };
  }
  const start = photoWindowStart(policy, now) as Date;
  const end = photoWindowEnd(policy, start) as Date;
  const count = await prisma.progressPhoto.count({
    where: { competitionId: competition.id, userId, createdAt: { gte: start, lt: end } },
  });
  const label = policy === 'WEEKLY' ? 'this week' : 'this month';
  return {
    policy,
    required: true,
    satisfied: count > 0,
    windowEndsAt: end.toISOString(),
    message: count > 0 ? `Photo for ${label} done.` : `Add a progress photo ${label} before logging.`,
  };
}

/** Why an entry cannot be taken for want of a photo, or null when it can. */
export async function missingPhoto(
  prisma: PrismaClient,
  competitionId: string,
  userId: string,
  progressPhotoId: string | undefined,
): Promise<string | null> {
  const comp = await prisma.competition.findUnique({
    where: { id: competitionId },
    select: { id: true, photoPolicy: true, status: true },
  });
  // Logs for a tiebreaker come after the challenge, when its photos are closed.
  if (!comp || comp.photoPolicy === 'NONE' || comp.status === 'COMPLETED') return null;
  if (comp.photoPolicy !== 'EVERY_LOG') {
    const status = await getPhotoStatus(prisma, comp, userId);
    return status.satisfied ? null : status.message;
  }
  const photo = progressPhotoId
    ? await prisma.progressPhoto.findFirst({
        where: { id: progressPhotoId, userId, competitionId },
        select: { id: true },
      })
    : null;
  return photo ? null : 'This challenge requires a progress photo with every log.';
}
