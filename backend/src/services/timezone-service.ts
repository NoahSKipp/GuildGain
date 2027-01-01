import type { PrismaClient, User } from '@prisma/client';
import { isZone } from './day-service.js';

/** Keeps the zone the player's phone says it is in; anything but a real zone name is ignored. */
export async function recordTimezone(prisma: PrismaClient, user: User, header: unknown): Promise<User> {
  if (!isZone(header) || header === user.timezone) return user;
  return prisma.user.update({ where: { id: user.id }, data: { timezone: header } });
}
