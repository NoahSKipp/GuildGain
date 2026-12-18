import { PrismaClient } from '@prisma/client';

let cachedPrisma: PrismaClient | undefined;

export function getPrisma(databaseUrl?: string): PrismaClient {
  if (!cachedPrisma) {
    cachedPrisma = new PrismaClient(
      databaseUrl ? { datasources: { db: { url: databaseUrl } } } : undefined,
    );
  }
  return cachedPrisma;
}

export async function disconnectPrisma(): Promise<void> {
  if (cachedPrisma) {
    await cachedPrisma.$disconnect();
    cachedPrisma = undefined;
  }
}
