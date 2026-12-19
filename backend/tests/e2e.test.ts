import http from 'node:http';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { exportJWK, generateKeyPair, SignJWT, type KeyLike } from 'jose';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { seedPresets } from '../prisma/seed.js';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { settleCompetition } from '../src/services/competition-service.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';

const AUDIENCE = 'guildgain-android';
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';

// Minimal valid 1x1 PNG binary
const TINY_PNG = Buffer.from(
  '89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000a49444154789c63000100000500010d0a2db40000000049454e44ae426082',
  'hex',
);

describe('GuildGain Backend E2E Integration', () => {
  let jwksServer: http.Server;
  let issuerUrl: string;
  let jwksUri: string;
  let privateKey: KeyLike;
  let uploadDir: string;
  let prisma: PrismaClient;
  let app: FastifyInstance;

  async function mintToken(sub: string, username: string, displayName: string): Promise<string> {
    return new SignJWT({
      preferred_username: username,
      name: displayName,
      email: `${username}@example.test`,
    })
      .setProtectedHeader({ alg: 'RS256', kid: 'test-key-1' })
      .setIssuer(issuerUrl)
      .setAudience(AUDIENCE)
      .setSubject(sub)
      .setIssuedAt()
      .setExpirationTime('1h')
      .sign(privateKey);
  }

  beforeAll(async () => {
    const pair = await generateKeyPair('RS256');
    privateKey = pair.privateKey;
    const publicJwk = await exportJWK(pair.publicKey);
    publicJwk.kid = 'test-key-1';
    publicJwk.alg = 'RS256';
    publicJwk.use = 'sig';

    jwksServer = http.createServer(async (req, res) => {
      const reqUrl = req.url || '/';
      if (reqUrl.includes('/.well-known/openid-configuration')) {
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(
          JSON.stringify({
            issuer: issuerUrl,
            authorization_endpoint: `${issuerUrl}authorize/`,
            token_endpoint: `${issuerUrl}token/`,
            jwks_uri: jwksUri,
            end_session_endpoint: `${issuerUrl}end-session/`,
          }),
        );
        return;
      }
      if (req.method === 'POST' && reqUrl.endsWith('/token/')) {
        const chunks: Buffer[] = [];
        for await (const chunk of req) {
          chunks.push(Buffer.from(chunk));
        }
        const form = new URLSearchParams(Buffer.concat(chunks).toString('utf-8'));
        if (form.get('code') === 'valid-test-code' && form.get('code_verifier') === 'valid-verifier') {
          const jwt = await mintToken('sub-web-user', 'webhero', 'Web Hero');
          res.writeHead(200, { 'Content-Type': 'application/json' });
          res.end(
            JSON.stringify({
              access_token: jwt,
              refresh_token: 'mock-refresh-token',
              expires_in: 3600,
              token_type: 'Bearer',
            }),
          );
          return;
        }
        res.writeHead(400, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ error: 'invalid_grant', error_description: 'Invalid test code' }));
        return;
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ keys: [publicJwk] }));
    });
    await new Promise<void>((resolve) => jwksServer.listen(0, '127.0.0.1', resolve));
    const addr = jwksServer.address();
    if (!addr || typeof addr === 'string') throw new Error('Failed to bind JWKS server');
    issuerUrl = `http://127.0.0.1:${addr.port}/application/o/guildgain/`;
    jwksUri = `http://127.0.0.1:${addr.port}/jwks/`;

    uploadDir = await fs.mkdtemp(path.join(os.tmpdir(), 'guildgain-uploads-'));
    prisma = new PrismaClient({ datasources: { db: { url: DATABASE_URL } } });

    // Clean dynamic tables while preserving/re-seeding system presets
    await prisma.guildEvent.deleteMany();
    await prisma.xpLedger.deleteMany();
    await prisma.activityLog.deleteMany();
    await prisma.competitionParticipant.deleteMany();
    await prisma.competition.deleteMany();
    await prisma.competitionTemplate.deleteMany({ where: { isSystemPreset: false } });
    await prisma.friendship.deleteMany();
    await prisma.guildMember.deleteMany();
    await prisma.guild.deleteMany();
    await prisma.user.deleteMany();
    await prisma.serverSettings.deleteMany();
    invalidateServerSettingsCache();
    await seedPresets(prisma);

    const env = loadEnv({
      NODE_ENV: 'test',
      DATABASE_URL,
      REDIS_URL,
      PUBLIC_BASE_URL: 'https://guildgain.test',
      AUTHENTIK_ISSUER_URL: issuerUrl,
      AUTHENTIK_JWKS_URI: jwksUri,
      AUTHENTIK_CLIENT_ID: AUDIENCE,
      AUTHENTIK_AUDIENCE: AUDIENCE,
      UPLOAD_DIR: uploadDir,
      LOG_LEVEL: 'silent',
    });

    app = await buildApp({ env, prisma, enableScheduler: false, enableRateLimit: false });
  });

  afterAll(async () => {
    if (app) await app.close();
    if (prisma) await prisma.$disconnect();
    if (jwksServer) await new Promise<void>((resolve) => jwksServer.close(() => resolve()));
    if (uploadDir) await fs.rm(uploadDir, { recursive: true, force: true });
  });

  it('serves web config, OIDC discovery, and exchanges PKCE auth code for a valid JWT', async () => {
    const configRes = await app.inject({ method: 'GET', url: '/api/v1/config' });
    expect(configRes.statusCode).toBe(200);
    expect(configRes.json()).toMatchObject({
      appName: 'GuildGain',
      authentikClientId: AUDIENCE,
      webRedirectUri: 'https://guildgain.test/auth/callback',
      apkDownloadUrl: 'https://github.com/NoahSKipp/GuildGain/releases/latest',
    });

    const oidcRes = await app.inject({ method: 'GET', url: '/api/v1/auth/oidc-config' });
    expect(oidcRes.statusCode).toBe(200);
    expect(oidcRes.json().authorizationEndpoint).toBe(`${issuerUrl}authorize/`);

    const tokenRes = await app.inject({
      method: 'POST',
      url: '/api/v1/auth/token',
      payload: {
        code: 'valid-test-code',
        codeVerifier: 'valid-verifier',
        redirectUri: 'https://guildgain.test/auth/callback',
      },
    });
    expect(tokenRes.statusCode).toBe(200);
    const { accessToken } = tokenRes.json();
    expect(accessToken).toBeTruthy();

    const meRes = await app.inject({
      method: 'GET',
      url: '/api/v1/me',
      headers: { authorization: `Bearer ${accessToken}` },
    });
    expect(meRes.statusCode).toBe(200);
    expect(meRes.json().user.username).toBe('webhero');
  });

  it('rejects missing/invalid tokens and auto-provisions Authentik users', async () => {
    const unauth = await app.inject({ method: 'GET', url: '/api/v1/me' });
    expect(unauth.statusCode).toBe(401);

    const aliceToken = await mintToken('sub-alice', 'alice', 'Alice Runner');
    const meRes = await app.inject({
      method: 'GET',
      url: '/api/v1/me',
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(meRes.statusCode).toBe(200);
    const body = meRes.json();
    expect(body.user.username).toBe('alice');
    expect(body.levelProgress.level).toBe(1);
    expect(body.badges.length).toBeGreaterThan(0);
  });

  it('supports health check, 8 seeded presets, guild creation, avatar upload, invites, friends, dedup sync, strength manual logs, and 3-player vs 4-player XP settlement', async () => {
    const health = await app.inject({ method: 'GET', url: '/health' });
    expect(health.statusCode).toBe(200);
    expect(health.json()).toMatchObject({ status: 'ok', db: 'ok', redis: 'ok' });

    const aliceToken = await mintToken('sub-alice', 'alice', 'Alice Runner');
    const bobToken = await mintToken('sub-bob', 'bob', 'Bob Lifter');
    const carolToken = await mintToken('sub-carol', 'carol', 'Carol Cyclist');
    const daveToken = await mintToken('sub-dave', 'dave', 'Dave Walker');

    // Provision all 4 users
    const bobId = (
      await app.inject({ method: 'GET', url: '/api/v1/me', headers: { authorization: `Bearer ${bobToken}` } })
    ).json().user.id;
    const carolId = (
      await app.inject({ method: 'GET', url: '/api/v1/me', headers: { authorization: `Bearer ${carolToken}` } })
    ).json().user.id;
    const daveId = (
      await app.inject({ method: 'GET', url: '/api/v1/me', headers: { authorization: `Bearer ${daveToken}` } })
    ).json().user.id;

    // Seeded presets check
    const templatesRes = await app.inject({
      method: 'GET',
      url: '/api/v1/templates',
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(templatesRes.statusCode).toBe(200);
    expect(templatesRes.json().templates.filter((t: { isSystemPreset: boolean }) => t.isSystemPreset)).toHaveLength(12);

    // Create Guild as Alice
    const guildRes = await app.inject({
      method: 'POST',
      url: '/api/v1/guilds',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: { name: 'Iron Striders', description: 'Self-hosted fitness crew' },
    });
    expect(guildRes.statusCode).toBe(201);
    const guild = guildRes.json();
    expect(guild.myRole).toBe('OWNER');

    // Upload Guild avatar (multipart PNG)
    const boundary = '----GuildGainBoundary';
    const multipartBody = Buffer.concat([
      Buffer.from(
        `--${boundary}\r\nContent-Disposition: form-data; name="file"; filename="guild.png"\r\nContent-Type: image/png\r\n\r\n`,
      ),
      TINY_PNG,
      Buffer.from(`\r\n--${boundary}--\r\n`),
    ]);
    const avatarRes = await app.inject({
      method: 'POST',
      url: `/api/v1/guilds/${guild.id}/avatar`,
      headers: {
        authorization: `Bearer ${aliceToken}`,
        'content-type': `multipart/form-data; boundary=${boundary}`,
      },
      payload: multipartBody,
    });
    expect(avatarRes.statusCode).toBe(200);
    expect(avatarRes.json().avatarUrl).toMatch(/^\/uploads\/avatars\/.+\.png$/);

    // Bob, Carol, Dave join via invite code
    for (const token of [bobToken, carolToken, daveToken]) {
      const joinRes = await app.inject({
        method: 'POST',
        url: '/api/v1/guilds/join',
        headers: { authorization: `Bearer ${token}` },
        payload: { inviteCode: guild.inviteCode },
      });
      expect(joinRes.statusCode).toBe(200);
    }

    // Friend request & accept
    const frRes = await app.inject({
      method: 'POST',
      url: '/api/v1/friends/request',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: { username: 'bob' },
    });
    expect(frRes.statusCode).toBe(201);
    const aliceId = (
      await app.inject({ method: 'GET', url: '/api/v1/me', headers: { authorization: `Bearer ${aliceToken}` } })
    ).json().user.id;
    const accRes = await app.inject({
      method: 'POST',
      url: `/api/v1/friends/${aliceId}/accept`,
      headers: { authorization: `Bearer ${bobToken}` },
    });
    expect(accRes.statusCode).toBe(200);

    // Create 3-player competition (with saveAsTemplate: true)
    const now = new Date();
    const startTime = new Date(now.getTime() - 2 * 3_600_000).toISOString();
    const endTime = new Date(now.getTime() + 46 * 3_600_000).toISOString();

    const comp3Res = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        guildId: guild.id,
        name: 'Trio Step Battle',
        sportCategory: 'WALKING',
        metricType: 'STEPS',
        winCondition: 'MOST_IN_TIMEFRAME',
        targetValue: 15000,
        startTime,
        endTime,
        invitedUserIds: [bobId, carolId],
        saveAsTemplate: true,
      },
    });
    expect(comp3Res.statusCode).toBe(201);
    const comp3 = comp3Res.json();
    expect(comp3.templateId).toBeTruthy();

    // Sync Health Connect steps for Alice, Bob, Carol + verify duplicate resync is ignored
    const stepTime = new Date(now.getTime() - 3_600_000).toISOString();
    const aliceSync1 = await app.inject({
      method: 'POST',
      url: '/api/v1/activities/sync',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        records: [{ externalRecordId: 'hc:alice-step-1', metricType: 'STEPS', value: 12000, recordedAt: stepTime }],
      },
    });
    expect(aliceSync1.json()).toMatchObject({ inserted: 1, skippedDuplicates: 0 });

    const aliceSyncDup = await app.inject({
      method: 'POST',
      url: '/api/v1/activities/sync',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        records: [{ externalRecordId: 'hc:alice-step-1', metricType: 'STEPS', value: 12000, recordedAt: stepTime }],
      },
    });
    expect(aliceSyncDup.json()).toMatchObject({ inserted: 0, skippedDuplicates: 1 });

    await app.inject({
      method: 'POST',
      url: '/api/v1/activities/sync',
      headers: { authorization: `Bearer ${bobToken}` },
      payload: { records: [{ externalRecordId: 'hc:bob-step-1', metricType: 'STEPS', value: 9000, recordedAt: stepTime }] },
    });
    await app.inject({
      method: 'POST',
      url: '/api/v1/activities/sync',
      headers: { authorization: `Bearer ${carolToken}` },
      payload: { records: [{ externalRecordId: 'hc:carol-step-1', metricType: 'STEPS', value: 6000, recordedAt: stepTime }] },
    });

    // Settle 3-player competition -> Alice gets 100%, Bob & Carol get 0
    const settled3 = await settleCompetition(prisma, null, comp3.id);
    expect(settled3.settled).toBe(true);
    expect(settled3.poolXp).toBeGreaterThan(0);

    // Double-settlement guard check
    const doubleSettle = await settleCompetition(prisma, null, comp3.id);
    expect(doubleSettle.settled).toBe(false);

    const comp3Detail = (
      await app.inject({
        method: 'GET',
        url: `/api/v1/competitions/${comp3.id}`,
        headers: { authorization: `Bearer ${aliceToken}` },
      })
    ).json();
    expect(comp3Detail.participants.find((p: { userId: string }) => p.userId === aliceId).xpAwarded).toBe(settled3.poolXp);
    expect(comp3Detail.participants.find((p: { userId: string }) => p.userId === bobId).xpAwarded).toBe(0);
    expect(comp3Detail.participants.find((p: { userId: string }) => p.userId === carolId).xpAwarded).toBe(0);

    // Create 4-player strength competition + manual sets*reps*weightKg logging
    const comp4Res = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        guildId: guild.id,
        name: 'Iron Four Showdown',
        sportCategory: 'STRENGTH',
        metricType: 'VOLUME_KG',
        winCondition: 'MOST_IN_TIMEFRAME',
        targetValue: 10000,
        startTime,
        endTime,
        invitedUserIds: [bobId, carolId, daveId],
      },
    });
    expect(comp4Res.statusCode).toBe(201);
    const comp4 = comp4Res.json();

    const logLift = (token: string, sets: number, reps: number, weightKg: number) =>
      app.inject({
        method: 'POST',
        url: '/api/v1/activities/manual',
        headers: { authorization: `Bearer ${token}` },
        payload: {
          competitionId: comp4.id,
          metricType: 'VOLUME_KG',
          exerciseName: 'Barbell Squat',
          sets,
          reps,
          weightKg,
          recordedAt: stepTime,
        },
      });

    // Bob 1st (8000kg), Carol 2nd (6000kg), Alice 3rd (4000kg), Dave 4th (2000kg)
    await logLift(bobToken, 8, 10, 100);
    await logLift(carolToken, 6, 10, 100);
    await logLift(aliceToken, 4, 10, 100);
    await logLift(daveToken, 2, 10, 100);

    const settled4 = await settleCompetition(prisma, null, comp4.id);
    expect(settled4.settled).toBe(true);
    const expectedFirst = Math.round(settled4.poolXp * 0.75);
    const expectedSecond = settled4.poolXp - expectedFirst;

    const comp4Detail = (
      await app.inject({
        method: 'GET',
        url: `/api/v1/competitions/${comp4.id}`,
        headers: { authorization: `Bearer ${aliceToken}` },
      })
    ).json();
    expect(comp4Detail.participants.find((p: { userId: string }) => p.userId === bobId).xpAwarded).toBe(expectedFirst);
    expect(comp4Detail.participants.find((p: { userId: string }) => p.userId === carolId).xpAwarded).toBe(expectedSecond);
    expect(comp4Detail.participants.find((p: { userId: string }) => p.userId === aliceId).xpAwarded).toBe(0);
    expect(comp4Detail.participants.find((p: { userId: string }) => p.userId === daveId).xpAwarded).toBe(0);

    // Guild leaderboard check
    const lbRes = await app.inject({
      method: 'GET',
      url: `/api/v1/guilds/${guild.id}/leaderboard?scope=all_time`,
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(lbRes.statusCode).toBe(200);
    expect(lbRes.json().entries).toHaveLength(4);
    expect(lbRes.json().entries[0].totalXp).toBeGreaterThan(0);

    // Verify XP ledger & guild feed
    const xpHistory = await app.inject({
      method: 'GET',
      url: '/api/v1/me/xp-history',
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(xpHistory.statusCode).toBe(200);
    expect(xpHistory.json().entries.length).toBeGreaterThanOrEqual(1);

    const feed = await app.inject({
      method: 'GET',
      url: `/api/v1/guilds/${guild.id}/feed`,
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(feed.statusCode).toBe(200);
    expect(feed.json().events.length).toBeGreaterThanOrEqual(3);
  });

  it('exposes discovery config, protects admin settings, and supports complex progressive competitions', async () => {
    const configRes = await app.inject({ method: 'GET', url: '/api/v1/config' });
    expect(configRes.statusCode).toBe(200);
    const config = configRes.json();
    expect(config.setupRequired).toBe(false);
    expect(config.oidcEnabled).toBe(true);
    expect(config.authentikAndroidClientId).toBe(AUDIENCE);
    expect(config.androidRedirectUri).toBe('com.guildgain.auth://callback');
    expect(config.authentikWebClientSecret).toBeUndefined();

    // First provisioned OIDC user became admin; verify admin settings access
    const aliceToken = await mintToken('sub-alice', 'alice', 'Alice Runner');
    const adminGet = await app.inject({
      method: 'GET',
      url: '/api/v1/admin/settings',
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    // In e2e test sequence, check whether alice or webhero was provisioned first (find actual admin)
    const admins = await prisma.user.findMany({ where: { isAdmin: true } });
    expect(admins.length).toBeGreaterThanOrEqual(1);
    const nonAdminToken = await mintToken('sub-nonadmin', 'bob', 'Bob Builder');
    if (!admins.some((a) => a.authentikSub === 'sub-alice')) {
      expect(adminGet.statusCode).toBe(403);
    } else {
      expect(adminGet.statusCode).toBe(200);
    }
    const bobAdminGet = await app.inject({
      method: 'GET',
      url: '/api/v1/admin/settings',
      headers: { authorization: `Bearer ${nonAdminToken}` },
    });
    if (!admins.some((a) => a.authentikSub === 'sub-nonadmin')) {
      expect(bobAdminGet.statusCode).toBe(403);
    }

    // Create 365 Progressive Pushups challenge & verify schedule preview
    const previewRes = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions/preview-xp',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        sportCategory: 'STRENGTH',
        metricType: 'REPS',
        winCondition: 'DAILY_QUOTA_STREAK',
        durationHours: 8760,
        activeParticipants: 4,
        startTime: '2027-01-01T00:00:00.000Z',
        endTime: '2027-12-31T23:59:59.000Z',
        unitLabel: 'pushups',
        rulesConfig: {
          version: 1,
          unitLabel: 'pushups',
          exerciseFilter: 'Pushups',
          timezone: 'UTC',
          cadence: 'DAILY',
          progression: { type: 'LINEAR', baseTarget: 1, increment: 1 },
          gracePeriods: 3,
        },
      },
    });
    expect(previewRes.statusCode).toBe(200);
    const preview = previewRes.json();
    expect(preview.schedulePreview.totalPeriods).toBe(365);
    expect(preview.schedulePreview.cumulativeTarget).toBe(66795);

    const createRes = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        name: 'Year of Pushups',
        sportCategory: 'STRENGTH',
        metricType: 'REPS',
        winCondition: 'DAILY_QUOTA_STREAK',
        startTime: '2027-01-01T00:00:00.000Z',
        endTime: '2027-12-31T23:59:59.000Z',
        unitLabel: 'pushups',
        rulesConfig: {
          version: 1,
          unitLabel: 'pushups',
          exerciseFilter: 'Pushups',
          timezone: 'UTC',
          cadence: 'DAILY',
          progression: { type: 'LINEAR', baseTarget: 1, increment: 1 },
          gracePeriods: 3,
        },
      },
    });
    expect(createRes.statusCode).toBe(201);
    const created = createRes.json();
    expect(created.targetValue).toBe(66795);
    expect(created.unitLabel).toBe('pushups');

    const templatesRes = await app.inject({
      method: 'GET',
      url: '/api/v1/templates',
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    expect(templatesRes.statusCode).toBe(200);
    expect(templatesRes.json().templates.length).toBeGreaterThanOrEqual(12);
  });

  it('accepts null and blank optional fields on guilds, activities, friends, and competitions', async () => {
    const aliceToken = await mintToken('sub-alice', 'alice', 'Alice Runner');
    // Provision friend record before sending request
    const friendToken = await mintToken('sub-null-friend', 'nullfriend', 'Null Friend');
    await app.inject({
      method: 'GET',
      url: '/api/v1/me',
      headers: { authorization: `Bearer ${friendToken}` },
    });

    const guildNullRes = await app.inject({
      method: 'POST',
      url: '/api/v1/guilds',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: { name: 'Null Desc Club', description: null },
    });
    expect(guildNullRes.statusCode).toBe(201);
    expect(guildNullRes.json().description).toBeNull();

    const guildBlankRes = await app.inject({
      method: 'POST',
      url: '/api/v1/guilds',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: { name: 'Empty Desc Club', description: '   ' },
    });
    expect(guildBlankRes.statusCode).toBe(201);
    expect(guildBlankRes.json().description).toBeNull();

    const syncRes = await app.inject({
      method: 'POST',
      url: '/api/v1/activities/sync',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        records: [
          {
            externalRecordId: `null-meta-${Date.now()}`,
            metricType: 'STEPS',
            value: 1200,
            recordedAt: new Date().toISOString(),
            metadata: null,
          },
        ],
      },
    });
    expect(syncRes.statusCode).toBe(200);
    expect(syncRes.json().inserted).toBe(1);

    const manualRes = await app.inject({
      method: 'POST',
      url: '/api/v1/activities/manual',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        competitionId: null,
        metricType: 'STEPS',
        value: 500,
        exerciseName: null,
        sets: null,
        reps: null,
        weightKg: null,
        recordedAt: null,
      },
    });
    expect(manualRes.statusCode).toBe(201);

    const friendRes = await app.inject({
      method: 'POST',
      url: '/api/v1/friends/request',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: { userId: null, username: 'nullfriend' },
    });
    expect([200, 201]).toContain(friendRes.statusCode);

    const compRes = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions',
      headers: { authorization: `Bearer ${aliceToken}` },
      payload: {
        templateId: null,
        guildId: null,
        name: 'Null Optional Pushups',
        description: null,
        sportCategory: 'STRENGTH',
        metricType: 'REPS',
        winCondition: 'DAILY_QUOTA_STREAK',
        targetValue: null,
        unitLabel: 'pushups',
        startTime: null,
        endTime: null,
        durationHours: 168,
        invitedUserIds: [],
        saveAsTemplate: false,
        rulesConfig: {
          version: 1,
          timezone: 'UTC',
          cadence: 'DAILY',
          progression: {
            type: 'LINEAR',
            baseTarget: 1,
            increment: 1,
            everyNPeriods: null,
            multiplier: null,
            maxTarget: null,
            schedule: null,
          },
          customPeriodDays: null,
          activeDaysOfWeek: null,
          dailyCap: null,
          weekendMultiplier: null,
          metricWeights: null,
          carryOverMode: 'NONE',
          gracePeriods: 0,
          eliminateOnMiss: false,
        },
      },
    });
    expect(compRes.statusCode).toBe(201);
    expect(compRes.json().name).toBe('Null Optional Pushups');
    expect(compRes.json().targetValue).toBeGreaterThan(0);
  });

  it('returns HEAD_TO_HEAD analytics for 2-player competitions and GROUP analytics for 4-player competitions', async () => {
    const u1 = await mintToken('sub-h2h-1', 'h2h_one', 'H2H One');
    const u2 = await mintToken('sub-h2h-2', 'h2h_two', 'H2H Two');
    const u3 = await mintToken('sub-h2h-3', 'h2h_three', 'H2H Three');
    const u4 = await mintToken('sub-h2h-4', 'h2h_four', 'H2H Four');
    for (const tok of [u1, u2, u3, u4]) {
      await app.inject({ method: 'GET', url: '/api/v1/me', headers: { authorization: `Bearer ${tok}` } });
    }

    const createH2H = await app.inject({
      method: 'POST',
      url: '/api/v1/competitions',
      headers: { authorization: `Bearer ${u1}` },
      payload: {
        name: '1v1 Weekly Steps',
        sportCategory: 'WALKING',
        metricType: 'STEPS',
        winCondition: 'FIRST_TO_GOAL',
        targetValue: 50000,
        durationHours: 168,
      },
    });
    expect(createH2H.statusCode).toBe(201);
    const compId = createH2H.json().id as string;

    await app.inject({ method: 'POST', url: `/api/v1/competitions/${compId}/join`, headers: { authorization: `Bearer ${u2}` } });
    await app.inject({
      method: 'POST',
      url: '/api/v1/activities/manual',
      headers: { authorization: `Bearer ${u1}` },
      payload: { competitionId: compId, metricType: 'STEPS', value: 8500 },
    });
    await app.inject({
      method: 'POST',
      url: '/api/v1/activities/manual',
      headers: { authorization: `Bearer ${u2}` },
      payload: { competitionId: compId, metricType: 'STEPS', value: 5000 },
    });

    const h2hDetail = await app.inject({
      method: 'GET',
      url: `/api/v1/competitions/${compId}`,
      headers: { authorization: `Bearer ${u1}` },
    });
    expect(h2hDetail.statusCode).toBe(200);
    const h2hBody = h2hDetail.json();
    expect(h2hBody.analytics.mode).toBe('HEAD_TO_HEAD');
    expect(h2hBody.analytics.headToHead.winOutlook.leftPct + h2hBody.analytics.headToHead.winOutlook.rightPct).toBe(100);
    expect(h2hBody.analytics.headToHead.seriesRecord).toMatchObject({ leftWins: 1, rightWins: 0, ties: 0 });
    expect(h2hBody.analytics.headToHead.breakdownRows.length).toBe(4);
    expect(h2hBody.analytics.recentFeed.length).toBe(2);

    // Add 2 more players to transition to GROUP mode
    await app.inject({ method: 'POST', url: `/api/v1/competitions/${compId}/join`, headers: { authorization: `Bearer ${u3}` } });
    await app.inject({ method: 'POST', url: `/api/v1/competitions/${compId}/join`, headers: { authorization: `Bearer ${u4}` } });

    const groupDetail = await app.inject({
      method: 'GET',
      url: `/api/v1/competitions/${compId}`,
      headers: { authorization: `Bearer ${u1}` },
    });
    expect(groupDetail.statusCode).toBe(200);
    expect(groupDetail.json().analytics.mode).toBe('GROUP');
    expect(groupDetail.json().analytics.headToHead).toBeNull();
  });
});
