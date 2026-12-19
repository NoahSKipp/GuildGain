import { describe, expect, it } from 'vitest';
import { photoWindowEnd, photoWindowStart } from '../src/services/photo-policy.js';
import { computeMoneySettlement } from '../src/services/stakes.js';

describe('photo policy windows', () => {
  it('starts WEEKLY windows on Monday UTC', () => {
    const wed = new Date('2026-12-16T15:00:00Z');
    const start = photoWindowStart('WEEKLY', wed) as Date;
    expect(start.toISOString()).toBe('2026-12-14T00:00:00.000Z');
    expect((photoWindowEnd('WEEKLY', start) as Date).toISOString()).toBe('2026-12-21T00:00:00.000Z');
  });

  it('starts MONTHLY windows on the 1st and rolls over the year', () => {
    const start = photoWindowStart('MONTHLY', new Date('2026-12-19T10:00:00Z')) as Date;
    expect(start.toISOString()).toBe('2026-12-01T00:00:00.000Z');
    expect((photoWindowEnd('MONTHLY', start) as Date).toISOString()).toBe('2027-01-01T00:00:00.000Z');
  });

  it('has no window for NONE / EVERY_LOG', () => {
    expect(photoWindowStart('NONE', new Date())).toBeNull();
    expect(photoWindowStart('EVERY_LOG', new Date())).toBeNull();
  });
});

describe('money settlement', () => {
  const accepted = new Date();
  it('makes every accepting non-winner owe the winner', () => {
    const lines = computeMoneySettlement({
      stakeType: 'MONEY',
      stakeAmount: 10,
      stakeCurrency: 'EUR',
      winnerUserId: 'w',
      participants: [
        { userId: 'w', stakeAcceptedAt: accepted },
        { userId: 'a', stakeAcceptedAt: accepted },
        { userId: 'b', stakeAcceptedAt: null },
      ],
    });
    expect(lines).toEqual([{ fromUserId: 'a', toUserId: 'w', amount: 10, currency: 'EUR' }]);
  });

  it('returns nothing for non-money stakes or no winner', () => {
    const base = { stakeAmount: 10, stakeCurrency: 'EUR', participants: [] };
    expect(computeMoneySettlement({ ...base, stakeType: 'CUSTOM', winnerUserId: 'w' })).toEqual([]);
    expect(computeMoneySettlement({ ...base, stakeType: 'MONEY', winnerUserId: null })).toEqual([]);
  });
});
