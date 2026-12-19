import { describe, expect, it } from 'vitest';
import {
  canActorModifyTarget,
  deriveLegacyRoleFromPermissions,
  GUILD_PERMISSIONS,
  hasGuildPermission,
  resolveEffectiveMembership,
  sanitizePermissions,
} from '../src/services/guild-permissions.js';

describe('Guild Permission Tiers', () => {
  it('grants OWNER all permissions regardless of assigned tier', () => {
    const resolved = resolveEffectiveMembership(
      {
        role: 'OWNER',
        tier: {
          id: 't-low',
          name: 'Guest',
          color: '#64748B',
          position: 1,
          permissions: [],
        },
      },
      null,
    );

    expect(resolved.tierName).toBe('Owner');
    expect(resolved.effectivePosition).toBe(Number.MAX_SAFE_INTEGER);
    expect(resolved.permissions).toEqual([...GUILD_PERMISSIONS]);
    expect(hasGuildPermission(resolved, 'INVITE_MEMBERS')).toBe(true);
    expect(hasGuildPermission(resolved, 'MANAGE_ROLES')).toBe(true);
  });

  it('uses custom tier permissions and filters unknown keys', () => {
    const resolved = resolveEffectiveMembership(
      {
        role: 'MEMBER',
        tier: {
          id: 't-scout',
          name: 'Scout',
          color: '#14B8A6',
          position: 30,
          permissions: ['INVITE_MEMBERS', 'FAKE_PERM', 'INVITE_MEMBERS', 'CREATE_COMPETITIONS'],
        },
      },
      null,
    );

    expect(resolved.tierId).toBe('t-scout');
    expect(resolved.tierName).toBe('Scout');
    expect(resolved.permissions).toEqual(['INVITE_MEMBERS', 'CREATE_COMPETITIONS']);
    expect(hasGuildPermission(resolved, 'INVITE_MEMBERS')).toBe(true);
    expect(hasGuildPermission(resolved, 'ROTATE_INVITE_CODE')).toBe(false);
    expect(hasGuildPermission(resolved, 'MANAGE_COMPETITIONS')).toBe(false);
  });

  it('falls back to legacy ADMIN permissions and default tier for unassigned MEMBER', () => {
    const admin = resolveEffectiveMembership({ role: 'ADMIN', tier: null }, null);
    expect(admin.permissions).toEqual([...GUILD_PERMISSIONS]);
    expect(admin.effectivePosition).toBe(100);

    const defaultTier = {
      id: 't-default',
      name: 'Rookie',
      color: '#94A3B8',
      position: 5,
      permissions: ['CREATE_COMPETITIONS'],
    };
    const member = resolveEffectiveMembership({ role: 'MEMBER', tier: null }, defaultTier);
    expect(member.tierId).toBe('t-default');
    expect(member.tierName).toBe('Rookie');
    expect(member.permissions).toEqual(['CREATE_COMPETITIONS']);
    expect(hasGuildPermission(member, 'INVITE_MEMBERS')).toBe(false);
  });

  it('enforces tier hierarchy in canActorModifyTarget', () => {
    const owner = resolveEffectiveMembership({ role: 'OWNER' });
    const high = resolveEffectiveMembership({
      role: 'ADMIN',
      tier: { id: 't1', name: 'Lead', color: null, position: 80, permissions: ['MANAGE_ROLES', 'KICK_MEMBERS'] },
    });
    const peer = resolveEffectiveMembership({
      role: 'ADMIN',
      tier: { id: 't2', name: 'Co-Lead', color: null, position: 80, permissions: ['MANAGE_ROLES'] },
    });
    const low = resolveEffectiveMembership({
      role: 'MEMBER',
      tier: { id: 't3', name: 'Member', color: null, position: 10, permissions: ['INVITE_MEMBERS'] },
    });

    expect(canActorModifyTarget(owner, high, 'OWNER', 'ADMIN')).toBe(true);
    expect(canActorModifyTarget(high, owner, 'ADMIN', 'OWNER')).toBe(false);
    expect(canActorModifyTarget(high, low, 'ADMIN', 'MEMBER')).toBe(true);
    expect(canActorModifyTarget(high, peer, 'ADMIN', 'ADMIN')).toBe(false);
    expect(canActorModifyTarget(low, high, 'MEMBER', 'ADMIN')).toBe(false);
    expect(canActorModifyTarget(low, high, 'MEMBER', 'ADMIN', true)).toBe(true);
  });

  it('derives legacy role and sanitizes permission arrays', () => {
    expect(sanitizePermissions(['INVITE_MEMBERS', 'NOPE', 'INVITE_MEMBERS'])).toEqual([
      'INVITE_MEMBERS',
    ]);
    expect(deriveLegacyRoleFromPermissions(['INVITE_MEMBERS'])).toBe('MEMBER');
    expect(deriveLegacyRoleFromPermissions(['EDIT_GUILD'])).toBe('ADMIN');
    expect(deriveLegacyRoleFromPermissions(['MANAGE_ROLES'])).toBe('ADMIN');
  });
});
