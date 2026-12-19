import type { GuildRole, GuildRoleTier, PrismaClient } from '@prisma/client';
import { z } from 'zod';

export const GUILD_PERMISSIONS = [
  'INVITE_MEMBERS',
  'ROTATE_INVITE_CODE',
  'CREATE_COMPETITIONS',
  'MANAGE_COMPETITIONS',
  'EDIT_GUILD',
  'KICK_MEMBERS',
  'MANAGE_ROLES',
] as const;

export type GuildPermission = (typeof GUILD_PERMISSIONS)[number];

export const guildPermissionSchema = z.enum(GUILD_PERMISSIONS);

export interface GuildPermissionMeta {
  key: GuildPermission;
  label: string;
  description: string;
}

export const GUILD_PERMISSION_METADATA: GuildPermissionMeta[] = [
  {
    key: 'INVITE_MEMBERS',
    label: 'Invite members',
    description: 'View and share guild invite codes and links.',
  },
  {
    key: 'ROTATE_INVITE_CODE',
    label: 'Rotate invite code',
    description: 'Invalidate the current invite code and generate a new one.',
  },
  {
    key: 'CREATE_COMPETITIONS',
    label: 'Create challenges',
    description: 'Launch guild challenges and save guild templates.',
  },
  {
    key: 'MANAGE_COMPETITIONS',
    label: 'Manage challenges',
    description: 'Cancel or permanently delete guild challenges.',
  },
  {
    key: 'EDIT_GUILD',
    label: 'Edit guild',
    description: 'Update guild name, description, and avatar.',
  },
  {
    key: 'KICK_MEMBERS',
    label: 'Remove members',
    description: 'Remove members whose role tier ranks lower.',
  },
  {
    key: 'MANAGE_ROLES',
    label: 'Manage roles & tiers',
    description: 'Create or edit custom permission tiers and assign member roles.',
  },
];

export const DEFAULT_GUILD_TIERS: Array<{
  name: string;
  description: string;
  color: string;
  position: number;
  isDefault: boolean;
  permissions: GuildPermission[];
}> = [
  {
    name: 'Admin',
    description: 'Full management access across guild settings, roles, members, and challenges.',
    color: '#F59E0B',
    position: 100,
    isDefault: false,
    permissions: [...GUILD_PERMISSIONS],
  },
  {
    name: 'Captain',
    description: 'Can invite members and create or manage guild challenges.',
    color: '#14B8A6',
    position: 50,
    isDefault: false,
    permissions: ['INVITE_MEMBERS', 'CREATE_COMPETITIONS', 'MANAGE_COMPETITIONS'],
  },
  {
    name: 'Member',
    description: 'Standard member with access to invites and creating challenges.',
    color: '#64748B',
    position: 10,
    isDefault: true,
    permissions: ['INVITE_MEMBERS', 'CREATE_COMPETITIONS'],
  },
];

const VALID_PERMISSION_SET = new Set<string>(GUILD_PERMISSIONS);

export function sanitizePermissions(raw: readonly string[] | null | undefined): GuildPermission[] {
  if (!raw || raw.length === 0) return [];
  const seen = new Set<GuildPermission>();
  for (const key of raw) {
    if (VALID_PERMISSION_SET.has(key)) {
      seen.add(key as GuildPermission);
    }
  }
  return [...seen];
}

export interface EffectiveMembership {
  permissions: GuildPermission[];
  tierId: string | null;
  tierName: string;
  tierColor: string | null;
  effectivePosition: number;
}

export function resolveEffectiveMembership(
  member: {
    role: GuildRole;
    tier?: Pick<GuildRoleTier, 'id' | 'name' | 'color' | 'position' | 'permissions'> | null;
  },
  defaultTier?: Pick<GuildRoleTier, 'id' | 'name' | 'color' | 'position' | 'permissions'> | null,
): EffectiveMembership {
  if (member.role === 'OWNER') {
    return {
      permissions: [...GUILD_PERMISSIONS],
      tierId: null,
      tierName: 'Owner',
      tierColor: '#F59E0B',
      effectivePosition: Number.MAX_SAFE_INTEGER,
    };
  }

  if (member.tier) {
    return {
      permissions: sanitizePermissions(member.tier.permissions),
      tierId: member.tier.id,
      tierName: member.tier.name,
      tierColor: member.tier.color ?? null,
      effectivePosition: member.tier.position,
    };
  }

  if (member.role === 'ADMIN') {
    return {
      permissions: [...GUILD_PERMISSIONS],
      tierId: null,
      tierName: 'Admin',
      tierColor: '#F59E0B',
      effectivePosition: 100,
    };
  }

  if (defaultTier) {
    return {
      permissions: sanitizePermissions(defaultTier.permissions),
      tierId: defaultTier.id,
      tierName: defaultTier.name,
      tierColor: defaultTier.color ?? null,
      effectivePosition: defaultTier.position,
    };
  }

  return {
    permissions: ['INVITE_MEMBERS', 'CREATE_COMPETITIONS'],
    tierId: null,
    tierName: 'Member',
    tierColor: '#64748B',
    effectivePosition: 10,
  };
}

export function hasGuildPermission(
  resolved: Pick<EffectiveMembership, 'permissions'>,
  permission: GuildPermission,
): boolean {
  return resolved.permissions.includes(permission);
}

export function canActorModifyTarget(
  actorResolved: EffectiveMembership,
  targetResolved: EffectiveMembership,
  actorRole: GuildRole,
  targetRole: GuildRole,
  isServerAdmin = false,
): boolean {
  if (targetRole === 'OWNER') return false;
  if (isServerAdmin || actorRole === 'OWNER') return true;
  return actorResolved.effectivePosition > targetResolved.effectivePosition;
}

export function deriveLegacyRoleFromPermissions(permissions: GuildPermission[]): GuildRole {
  return permissions.includes('MANAGE_ROLES') || permissions.includes('EDIT_GUILD')
    ? 'ADMIN'
    : 'MEMBER';
}

export async function ensureDefaultGuildTiers(
  prisma: PrismaClient,
  guildId: string,
): Promise<GuildRoleTier[]> {
  const count = await prisma.guildRoleTier.count({ where: { guildId } });
  if (count === 0) {
    await prisma.guildRoleTier.createMany({
      data: DEFAULT_GUILD_TIERS.map((tier) => ({
        guildId,
        name: tier.name,
        description: tier.description,
        color: tier.color,
        position: tier.position,
        isDefault: tier.isDefault,
        permissions: tier.permissions,
      })),
      skipDuplicates: true,
    });
  }
  return prisma.guildRoleTier.findMany({
    where: { guildId },
    orderBy: [{ position: 'desc' }, { createdAt: 'asc' }],
  });
}

export async function getMemberEffectivePermissions(
  prisma: PrismaClient,
  guildId: string,
  userId: string,
): Promise<{
  role: GuildRole;
  resolved: EffectiveMembership;
} | null> {
  const member = await prisma.guildMember.findUnique({
    where: { guildId_userId: { guildId, userId } },
    include: { tier: true },
  });
  if (!member) return null;

  let defaultTier: GuildRoleTier | null = null;
  if (!member.tier && member.role === 'MEMBER') {
    defaultTier = await prisma.guildRoleTier.findFirst({
      where: { guildId, isDefault: true },
    });
  }

  return {
    role: member.role,
    resolved: resolveEffectiveMembership(member, defaultTier),
  };
}
