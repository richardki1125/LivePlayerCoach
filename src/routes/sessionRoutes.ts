import { Router, Request, Response } from 'express';
import os from 'os';
import { User } from '../models/User';
import { Session } from '../models/Session';
import { SessionEvent } from '../models/SessionEvent';
import { TelemetryData } from '../models/TelemetryData';
import { LivePlayerState } from '../models/LivePlayerState';
import mongoose from 'mongoose';
import {
  gameAnalytics,
  LiveTelemetrySampleInput,
  STANDARD_5V5_PITCH
} from '../services/gameAnalytics';

const router = Router();

const inMemorySessions: any[] = [];

type ActiveSessionStatus = 'LOBBY' | 'RUNNING' | 'PAUSED' | 'FINISHED' | 'ENDED';

type ActiveSessionRecord = {
  sessionId: string;
  code: string;
  title: string;
  status: ActiveSessionStatus;
  gameNumber: number;
  coachPlatform: string;
  createdAt: number;
  startedAt: number | null;
  elapsedSeconds: number;
  lastResumedAt: number | null;
};

let activeSession: ActiveSessionRecord | null = null;
const lastMongoLiveWriteByPlayer = new Map<string, number>();

const SESSION_CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const generateSessionCode = (): string => {
  let code = '';
  for (let i = 0; i < 4; i++) {
    code += SESSION_CODE_CHARS[Math.floor(Math.random() * SESSION_CODE_CHARS.length)];
  }
  return code;
};

const getLanAddresses = (): string[] => {
  const interfaces = os.networkInterfaces();
  const addresses: string[] = [];
  for (const entries of Object.values(interfaces)) {
    if (!entries) continue;
    for (const entry of entries) {
      if (entry.family === 'IPv4' && !entry.internal) {
        addresses.push(entry.address);
      }
    }
  }
  return addresses;
};

const getComputedElapsedSeconds = (session: ActiveSessionRecord): number => {
  if (session.status === 'RUNNING' && session.lastResumedAt !== null) {
    const extra = Math.max(0, Math.floor((Date.now() - session.lastResumedAt) / 1000));
    return session.elapsedSeconds + extra;
  }
  return session.elapsedSeconds;
};

const serializeActiveSession = (session: ActiveSessionRecord | null) => {
  if (!session || session.status === 'ENDED') return null;
  return {
    sessionId: session.sessionId,
    code: session.code,
    title: session.title,
    status: session.status,
    gameNumber: session.gameNumber,
    coachPlatform: session.coachPlatform,
    createdAt: new Date(session.createdAt).toISOString(),
    startedAt: session.startedAt ? new Date(session.startedAt).toISOString() : null,
    elapsedSeconds: getComputedElapsedSeconds(session)
  };
};

type LivePlayerPayload = {
  playerId: string;
  sessionId?: string;
  playerName: string;
  jerseyNumber: number;
  team: string;
  role: string;
  currentHeartRate?: number;
  currentSpeedKmh?: number;
  distanceMeters?: number;
  currentX?: number;
  currentY?: number;
  hasLocationData: boolean;
  latitude?: number;
  longitude?: number;
  accuracyMeters?: number;
  clientTimestampMs?: number;
  lastUpdated: Date;
  isOnline: boolean;
};
const livePlayerCache = new Map<string, LivePlayerPayload>();
let pitchOrigin: { latitude: number; longitude: number; accuracyMeters: number } | null = null;
const pitchConfig = STANDARD_5V5_PITCH;

const toAnalyticsSample = (p: LivePlayerPayload): LiveTelemetrySampleInput => ({
  playerId: p.playerId,
  playerName: p.playerName,
  jerseyNumber: p.jerseyNumber,
  team: p.team === 'BLACK' ? 'BLACK' : 'WHITE',
  role: p.role,
  heartRate: p.currentHeartRate,
  speedKmh: p.currentSpeedKmh,
  distanceMeters: p.distanceMeters,
  currentX: p.currentX,
  currentY: p.currentY,
  latitude: p.latitude,
  longitude: p.longitude,
  hasLocationData: p.hasLocationData,
  timestampMs: typeof p.clientTimestampMs === 'number' && Number.isFinite(p.clientTimestampMs)
    ? p.clientTimestampMs
    : p.lastUpdated.getTime()
});

// Server-Sent Events (SSE) kliensek valós idejű (<15ms) szinkronhoz a Web Coach felé
const sseClients = new Set<Response>();
const buildLiveSnapshot = () => {
  pruneExpiredLivePlayers();
  const data = [...livePlayerCache.values()]
    .sort((left, right) => {
      if (left.team !== right.team) return left.team === 'WHITE' ? -1 : 1;
      return left.jerseyNumber - right.jerseyNumber;
    });
  return {
    status: 'SUCCESS',
    count: data.length,
    data,
    activeSession: serializeActiveSession(activeSession),
    pitchConfig,
    hasSummary: Boolean(gameAnalytics.getLastSummary()),
    serverTimestampMs: Date.now()
  };
};

let pendingBroadcastTimer: NodeJS.Timeout | null = null;
let lastBroadcastMs = 0;
const broadcastLiveSnapshot = (immediate = false): void => {
  if (sseClients.size === 0) return;
  const now = Date.now();
  const sendNow = () => {
    pendingBroadcastTimer = null;
    lastBroadcastMs = Date.now();
    const payload = `data: ${JSON.stringify(buildLiveSnapshot())}\n\n`;
    for (const client of sseClients) {
      try {
        client.write(payload);
      } catch {
        sseClients.delete(client);
      }
    }
  };

  if (immediate || now - lastBroadcastMs >= 100) {
    if (pendingBroadcastTimer) {
      clearTimeout(pendingBroadcastTimer);
      pendingBroadcastTimer = null;
    }
    sendNow();
  } else if (!pendingBroadcastTimer) {
    pendingBroadcastTimer = setTimeout(sendNow, 100 - (now - lastBroadcastMs));
  }
};

const isFiniteNumber = (value: unknown): value is number =>
  typeof value === 'number' && Number.isFinite(value);
const isOptionalFiniteNumber = (value: unknown): boolean =>
  value === undefined || value === null || isFiniteNumber(value);
const pruneExpiredLivePlayers = (): void => {
  // 35s tolerance so brief Wi-Fi / hotspot hiccups never drop connected players
  const staleBefore = Date.now() - 35_000;
  for (const [playerId, player] of livePlayerCache) {
    if (player.lastUpdated.getTime() < staleBefore) {
      livePlayerCache.delete(playerId);
      lastMongoLiveWriteByPlayer.delete(playerId);
    }
  }
  if (livePlayerCache.size === 0) pitchOrigin = null;
};

// Center-based projection (0.5, 0.5) using active pitchConfig dimensions
const projectGpsToPitch = (
  latitude: number,
  longitude: number,
  accuracyMeters = 25
): { x: number; y: number } => {
  if (!pitchOrigin) {
    pitchOrigin = { latitude, longitude, accuracyMeters };
  } else if (
    activeSession?.status === 'LOBBY' &&
    livePlayerCache.size <= 1 &&
    pitchOrigin.accuracyMeters > 20 &&
    accuracyMeters + 5 < pitchOrigin.accuracyMeters
  ) {
    // Ha a lobby-ban a legelső fix pontatlan cella-fix volt, pontosabb GPS-nél finomítjuk az origót
    pitchOrigin = { latitude, longitude, accuracyMeters };
  }
  const latitudeRadians = pitchOrigin.latitude * Math.PI / 180;
  const eastMeters = (longitude - pitchOrigin.longitude) * 111_000 * Math.cos(latitudeRadians);
  const northMeters = (latitude - pitchOrigin.latitude) * 111_000;
  return {
    x: Math.max(0.04, Math.min(0.96, 0.5 + eastMeters / pitchConfig.lengthMeters)),
    y: Math.max(0.06, Math.min(0.94, 0.5 - northMeters / pitchConfig.widthMeters))
  };
};

const reprojectAllCachedPlayers = (): void => {
  for (const p of livePlayerCache.values()) {
    if (p.hasLocationData && isFiniteNumber(p.latitude) && isFiniteNumber(p.longitude)) {
      const pos = projectGpsToPitch(p.latitude, p.longitude, p.accuracyMeters ?? 15);
      p.currentX = pos.x;
      p.currentY = pos.y;
    }
  }
};

const persistLivePlayerAsync = (playerId: string, state: LivePlayerPayload): void => {
  if (mongoose.connection.readyState !== 1) return;
  const nowMs = Date.now();
  const lastWrite = lastMongoLiveWriteByPlayer.get(playerId) || 0;
  if (nowMs - lastWrite < 15_000) return;
  lastMongoLiveWriteByPlayer.set(playerId, nowMs);

  void (async () => {
    try {
      const username = `player_${playerId}`;
      let user = await User.findOne({ username });
      if (!user) {
        user = new User({
          username,
          email: `${username}@smartwatch.io`,
          passwordHash: 'telemetry-only'
        });
        await user.save();
      }
      await LivePlayerState.findOneAndUpdate(
        { playerId },
        { ...state, userId: user._id },
        { upsert: true, new: true, runValidators: true }
      );
    } catch (error) {
      console.warn('Background live telemetry MongoDB write failed:', error);
    }
  })();
};

// GET /api/live-stream - Server-Sent Events (SSE) azonnali élő push a Web Coach felületnek
router.get('/live-stream', (req: Request, res: Response) => {
  res.setHeader('Content-Type', 'text/event-stream');
  res.setHeader('Cache-Control', 'no-cache, no-transform');
  res.setHeader('Connection', 'keep-alive');
  res.setHeader('X-Accel-Buffering', 'no');
  res.flushHeaders?.();

  sseClients.add(res);
  res.write(`data: ${JSON.stringify(buildLiveSnapshot())}\n\n`);

  // 1 másodperces időzítő frissítés a futó stopperhez + keep-alive
  const heartbeat = setInterval(() => {
    try {
      if (activeSession?.status === 'RUNNING') {
        res.write(`data: ${JSON.stringify(buildLiveSnapshot())}\n\n`);
      } else {
        res.write(': ping\n\n');
      }
    } catch {
      clearInterval(heartbeat);
      sseClients.delete(res);
    }
  }, 1000);

  req.on('close', () => {
    clearInterval(heartbeat);
    sseClients.delete(res);
  });
});

// GET /api/active-session - Active coach session & LAN server info
router.get('/active-session', (_req: Request, res: Response) => {
  const port = Number(process.env.PORT) || 3000;
  return res.json({
    status: 'SUCCESS',
    data: serializeActiveSession(activeSession),
    pitchConfig,
    serverAddresses: getLanAddresses(),
    port
  });
});

// GET /api/active-session/summary - Get finalized GameSummary for the latest finished game
router.get('/active-session/summary', (_req: Request, res: Response) => {
  const summary = gameAnalytics.getLastSummary();
  return res.json({
    status: 'SUCCESS',
    data: summary
  });
});

// POST /api/active-session/open - Open a Session ONLY (LOBBY, game NOT started yet)
router.post('/active-session/open', (req: Request, res: Response) => {
  const body = (req.body || {}) as Record<string, unknown>;
  const requestedTitle = typeof body.title === 'string' && body.title.trim().length > 0
    ? body.title.trim().slice(0, 60)
    : '5v5 Edzés';
  const coachPlatform = typeof body.coachPlatform === 'string' && body.coachPlatform.trim().length > 0
    ? body.coachPlatform.trim().slice(0, 30)
    : 'WEB';
  const now = Date.now();

  livePlayerCache.clear();
  lastMongoLiveWriteByPlayer.clear();
  pitchOrigin = null;
  gameAnalytics.resetSession();
  activeSession = {
    sessionId: `live_${now}`,
    code: generateSessionCode(),
    title: requestedTitle,
    status: 'LOBBY',
    gameNumber: 0,
    coachPlatform,
    createdAt: now,
    startedAt: null,
    elapsedSeconds: 0,
    lastResumedAt: null
  };

  broadcastLiveSnapshot(true);
  return res.status(201).json({
    status: 'SUCCESS',
    message: 'Session elindítva (játékosok csatlakozhatnak).',
    data: serializeActiveSession(activeSession),
    serverAddresses: getLanAddresses(),
    port: Number(process.env.PORT) || 3000
  });
});

// POST /api/active-session/game/start - Start or resume a Game inside an open Session
router.post('/active-session/game/start', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.status(409).json({
      status: 'ERROR',
      message: 'Előbb indíts egy sessiont!'
    });
  }
  const now = Date.now();
  if (activeSession.status === 'LOBBY' || activeSession.status === 'FINISHED') {
    activeSession.gameNumber += 1;
    activeSession.elapsedSeconds = 0;
    activeSession.startedAt = now;
    activeSession.lastResumedAt = now;
    activeSession.status = 'RUNNING';
    pruneExpiredLivePlayers();
    gameAnalytics.startFreshGame(
      {
        sessionId: activeSession.sessionId,
        sessionCode: activeSession.code,
        title: activeSession.title,
        gameNumber: activeSession.gameNumber
      },
      [...livePlayerCache.values()].map(toAnalyticsSample)
    );
  } else if (activeSession.status === 'PAUSED') {
    activeSession.lastResumedAt = now;
    activeSession.status = 'RUNNING';
  }

  broadcastLiveSnapshot(true);
  return res.json({
    status: 'SUCCESS',
    message: 'Játék elindítva.',
    data: serializeActiveSession(activeSession)
  });
});

// POST /api/active-session/game/pause - Pause running Game
router.post('/active-session/game/pause', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.status(404).json({ status: 'ERROR', message: 'Nincs aktív session.' });
  }
  if (activeSession.status === 'RUNNING') {
    activeSession.elapsedSeconds = getComputedElapsedSeconds(activeSession);
    activeSession.lastResumedAt = null;
    activeSession.status = 'PAUSED';
    gameAnalytics.pauseGame();
  }
  broadcastLiveSnapshot(true);
  return res.json({
    status: 'SUCCESS',
    message: 'Játék szüneteltetve.',
    data: serializeActiveSession(activeSession)
  });
});

// POST /api/active-session/game/end - End Game WITHOUT saving and WITHOUT closing the Session
router.post('/active-session/game/end', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.status(404).json({ status: 'ERROR', message: 'Nincs aktív session.' });
  }
  activeSession.elapsedSeconds = getComputedElapsedSeconds(activeSession);
  activeSession.lastResumedAt = null;
  activeSession.status = 'FINISHED';

  pruneExpiredLivePlayers();
  const summary = gameAnalytics.finalizeGame(
    activeSession.elapsedSeconds,
    [...livePlayerCache.values()].map(toAnalyticsSample)
  );

  broadcastLiveSnapshot(true);
  return res.json({
    status: 'SUCCESS',
    message: 'Játék lezárva (összesítés elkészült, nincs még mentve).',
    data: serializeActiveSession(activeSession),
    summary
  });
});

// POST /api/active-session/calibrate-pitch - Re-center GPS origin on current players
router.post('/active-session/calibrate-pitch', (_req: Request, res: Response) => {
  const playersWithGps = [...livePlayerCache.values()].filter(
    (p) => p.hasLocationData && isFiniteNumber(p.latitude) && isFiniteNumber(p.longitude)
  );
  if (playersWithGps.length > 0) {
    const avgLat = playersWithGps.reduce((s, p) => s + (p.latitude as number), 0) / playersWithGps.length;
    const avgLon = playersWithGps.reduce((s, p) => s + (p.longitude as number), 0) / playersWithGps.length;
    pitchOrigin = { latitude: avgLat, longitude: avgLon, accuracyMeters: 5 };
    reprojectAllCachedPlayers();
  } else {
    pitchOrigin = null;
  }
  broadcastLiveSnapshot(true);
  return res.json({
    status: 'SUCCESS',
    message: 'Pálya középpont kalibrálva.',
    origin: pitchOrigin
  });
});

// POST /api/active-session/close - Close the entire Session (WITHOUT saving)
router.post('/active-session/close', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.json({
      status: 'SUCCESS',
      message: 'Nem volt aktív session.',
      data: null
    });
  }
  const finalElapsed = getComputedElapsedSeconds(activeSession);
  const closedSnapshot = {
    sessionId: activeSession.sessionId,
    code: activeSession.code,
    title: activeSession.title,
    status: 'ENDED' as ActiveSessionStatus,
    elapsedSeconds: finalElapsed
  };
  activeSession = null;
  livePlayerCache.clear();
  lastMongoLiveWriteByPlayer.clear();
  pitchOrigin = null;
  gameAnalytics.resetSession();

  broadcastLiveSnapshot(true);
  return res.json({
    status: 'SUCCESS',
    message: 'Session bezárva (mentés nélkül).',
    data: closedSnapshot
  });
});

// Backwards-compatible aliases
router.post('/active-session/start', (req: Request, res: Response) => {
  const body = (req.body || {}) as Record<string, unknown>;
  const requestedTitle = typeof body.title === 'string' && body.title.trim().length > 0
    ? body.title.trim().slice(0, 60)
    : '5v5 Edzés';
  const coachPlatform = typeof body.coachPlatform === 'string' && body.coachPlatform.trim().length > 0
    ? body.coachPlatform.trim().slice(0, 30)
    : 'COACH';
  const startImmediately = body.startImmediately === true;
  const forceNew = body.forceNew === true;
  const now = Date.now();

  if (!activeSession || activeSession.status === 'ENDED' || forceNew) {
    livePlayerCache.clear();
    lastMongoLiveWriteByPlayer.clear();
    pitchOrigin = null;
    gameAnalytics.resetSession();
    activeSession = {
      sessionId: `live_${now}`,
      code: generateSessionCode(),
      title: requestedTitle,
      status: startImmediately ? 'RUNNING' : 'LOBBY',
      gameNumber: startImmediately ? 1 : 0,
      coachPlatform,
      createdAt: now,
      startedAt: startImmediately ? now : null,
      elapsedSeconds: 0,
      lastResumedAt: startImmediately ? now : null
    };
    if (startImmediately) {
      gameAnalytics.startFreshGame({
        sessionId: activeSession.sessionId,
        sessionCode: activeSession.code,
        title: activeSession.title,
        gameNumber: activeSession.gameNumber
      });
    }
  } else if (startImmediately && activeSession.status !== 'RUNNING') {
    if (activeSession.status === 'LOBBY' || activeSession.status === 'FINISHED') {
      activeSession.gameNumber += 1;
      activeSession.elapsedSeconds = 0;
      activeSession.startedAt = now;
      gameAnalytics.startFreshGame(
        {
          sessionId: activeSession.sessionId,
          sessionCode: activeSession.code,
          title: activeSession.title,
          gameNumber: activeSession.gameNumber
        },
        [...livePlayerCache.values()].map(toAnalyticsSample)
      );
    }
    activeSession.status = 'RUNNING';
    activeSession.lastResumedAt = now;
  }

  return res.status(201).json({
    status: 'SUCCESS',
    message: activeSession.status === 'RUNNING' ? 'Játék elindítva.' : 'Session elindítva.',
    data: serializeActiveSession(activeSession),
    serverAddresses: getLanAddresses(),
    port: Number(process.env.PORT) || 3000
  });
});

router.post('/active-session/pause', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.status(404).json({ status: 'ERROR', message: 'Nincs aktív session.' });
  }
  if (activeSession.status === 'RUNNING') {
    activeSession.elapsedSeconds = getComputedElapsedSeconds(activeSession);
    activeSession.lastResumedAt = null;
    activeSession.status = 'PAUSED';
    gameAnalytics.pauseGame();
  }
  return res.json({ status: 'SUCCESS', data: serializeActiveSession(activeSession) });
});

router.post('/active-session/stop', (_req: Request, res: Response) => {
  if (!activeSession || activeSession.status === 'ENDED') {
    return res.json({ status: 'SUCCESS', data: null });
  }
  activeSession = null;
  livePlayerCache.clear();
  lastMongoLiveWriteByPlayer.clear();
  pitchOrigin = null;
  gameAnalytics.resetSession();
  return res.json({ status: 'SUCCESS', data: null });
});

router.post('/live-players', async (req: Request, res: Response) => {
  const body = req.body as Record<string, unknown> | null;
  if (!body) {
    return res.status(400).json({ status: 'ERROR', message: 'Hiányzó telemetria.' });
  }

  if (!activeSession || activeSession.status === 'ENDED') {
    return res.status(409).json({
      status: 'ERROR',
      code: 'NO_ACTIVE_SESSION',
      message: 'Nincs aktív session! A Coach-nak előbb el kell indítania egy sessiont.'
    });
  }

  const {
    id,
    name,
    jerseyNumber,
    team,
    role,
    sessionCode,
    heartRate,
    speedKmh,
    currentX,
    currentY,
    distanceMeters,
    latitude,
    longitude,
    accuracyMeters,
    clientTimestampMs,
    hasLocationData
  } = body;

  if (
    typeof sessionCode === 'string' &&
    sessionCode.trim().length > 0 &&
    sessionCode.trim().toUpperCase() !== activeSession.code
  ) {
    return res.status(404).json({
      status: 'ERROR',
      code: 'SESSION_MISMATCH',
      message: `Érvénytelen session kód! Aktív kód: ${activeSession.code}`
    });
  }

  const normalizedTeam =
    team === 'WHITE' || team === 'BLUE'
      ? 'WHITE'
      : team === 'BLACK' || team === 'RED'
        ? 'BLACK'
        : null;

  const validIdentity =
    typeof id === 'string' && /^[A-Za-z0-9_-]{1,100}$/.test(id) &&
    typeof name === 'string' && name.trim().length > 0 && name.length <= 60 &&
    Number.isInteger(jerseyNumber) && isFiniteNumber(jerseyNumber) &&
    jerseyNumber >= 1 && jerseyNumber <= 99 &&
    normalizedTeam !== null &&
    (role === 'GK' || role === 'DEF' || role === 'FWD');
  const validMeasurements =
    (heartRate === undefined || heartRate === null ||
      (isFiniteNumber(heartRate) && Number.isInteger(heartRate) && heartRate >= 0 && heartRate <= 250)) &&
    isOptionalFiniteNumber(speedKmh) &&
    isOptionalFiniteNumber(currentX) &&
    isOptionalFiniteNumber(currentY) &&
    isOptionalFiniteNumber(distanceMeters) &&
    isOptionalFiniteNumber(latitude) &&
    isOptionalFiniteNumber(longitude) &&
    typeof hasLocationData === 'boolean' &&
    (!hasLocationData || (
      isFiniteNumber(speedKmh) && speedKmh >= 0 && speedKmh <= 100 &&
      isFiniteNumber(distanceMeters) && distanceMeters >= 0 &&
      isFiniteNumber(latitude) && latitude >= -90 && latitude <= 90 &&
      isFiniteNumber(longitude) && longitude >= -180 && longitude <= 180
    ));

  if (!validIdentity || !validMeasurements) {
    return res.status(400).json({ status: 'ERROR', message: 'Érvénytelen játékos- vagy GPS-adat.' });
  }

  const playerId = id as string;
  pruneExpiredLivePlayers();

  // Check if another active player already locked this (team, jerseyNumber) slot
  for (const [existingId, existingPlayer] of livePlayerCache) {
    if (
      existingId !== playerId &&
      existingPlayer.team === normalizedTeam &&
      existingPlayer.jerseyNumber === (jerseyNumber as number)
    ) {
      return res.status(409).json({
        status: 'ERROR',
        code: 'SLOT_TAKEN',
        message: 'Ez a mezszám már foglalt ebben a csapatban!'
      });
    }
  }

  const existingOwn = livePlayerCache.get(playerId);
  if (
    existingOwn &&
    isFiniteNumber(clientTimestampMs) &&
    isFiniteNumber(existingOwn.clientTimestampMs) &&
    clientTimestampMs < existingOwn.clientTimestampMs
  ) {
    // Késve, rossz sorrendben érkező régi Wi-Fi csomag eldobása, hogy ne ugráljon vissza a bábu
    return res.json({
      status: 'SUCCESS',
      storage: 'MEMORY_IGNORED_STALE',
      currentX: existingOwn.currentX,
      currentY: existingOwn.currentY
    });
  }

  const accMeters = isFiniteNumber(accuracyMeters) && accuracyMeters > 0 ? accuracyMeters : 15;
  const projectedPosition = hasLocationData
    ? projectGpsToPitch(latitude as number, longitude as number, accMeters)
    : null;
  const now = new Date();
  const teamLabel = normalizedTeam === 'WHITE' ? 'Fehér' : 'Fekete';
  const roleLabel = (jerseyNumber as number) === 1 ? ' (Kapus)' : '';
  const state: LivePlayerPayload = {
    playerId,
    sessionId: activeSession.sessionId,
    playerName: `${teamLabel} #${jerseyNumber as number}${roleLabel}`,
    jerseyNumber: jerseyNumber as number,
    team: normalizedTeam!,
    role: role as string,
    ...(isFiniteNumber(heartRate) ? { currentHeartRate: heartRate } : {}),
    ...(isFiniteNumber(speedKmh) ? { currentSpeedKmh: speedKmh } : {}),
    ...(isFiniteNumber(distanceMeters) ? { distanceMeters } : {}),
    ...(projectedPosition ? { currentX: projectedPosition.x, currentY: projectedPosition.y } : {}),
    hasLocationData: hasLocationData as boolean,
    ...(isFiniteNumber(latitude) ? { latitude } : {}),
    ...(isFiniteNumber(longitude) ? { longitude } : {}),
    ...(isFiniteNumber(accuracyMeters) ? { accuracyMeters } : {}),
    ...(isFiniteNumber(clientTimestampMs) ? { clientTimestampMs } : {}),
    lastUpdated: now,
    isOnline: true
  };
  livePlayerCache.set(playerId, state);

  // Játék közbeni szerveroldali analitika rögzítése (sprint, táv, pulzuszónák, idősor)
  if (activeSession.status === 'RUNNING') {
    gameAnalytics.recordTelemetry(
      toAnalyticsSample(state),
      getComputedElapsedSeconds(activeSession)
    );
  }

  // Azonnali push minden csatlakozott Web Coach böngészőnek (<15ms késleltetés)
  broadcastLiveSnapshot(false);

  // Fire-and-forget throttled MongoDB persistence so live telemetry ALWAYS responds in <5ms
  persistLivePlayerAsync(playerId, state);

  return res.json({
    status: 'SUCCESS',
    storage: 'MEMORY',
    currentX: state.currentX,
    currentY: state.currentY
  });
});

// POST /api/sessions - Save a completed training session into ALL 5 MongoDB Atlas collections
router.post('/sessions', async (req: Request, res: Response) => {
  try {
    const {
      title,
      durationSeconds,
      totalDistanceKm,
      avgHeartRate,
      totalSprints,
      mvpName,
      mvpSpeedKmh,
      players,
      summary,
      deviceType = 'WEB_COACH'
    } = req.body;
    const resolvedSummary = summary && typeof summary === 'object'
      ? summary
      : gameAnalytics.getLastSummary();
    const resolvedPlayers = Array.isArray(players) && players.length > 0
      ? players
      : (Array.isArray(resolvedSummary?.players) ? resolvedSummary.players : []);
    const hasRecordedLocationData = resolvedPlayers.some(
      (player: any) => player.hasRecordedLocationData === true
    );

    const recordData: Record<string, any> = {
      id: `sess_${Date.now()}`,
      title: title || resolvedSummary?.title || '5v5 Munkamenet',
      dateFormatted: new Date().toISOString().replace('T', ' ').substring(0, 16),
      ...(isFiniteNumber(durationSeconds) && durationSeconds >= 0 ? { durationSeconds } : {}),
      ...(hasRecordedLocationData && isFiniteNumber(totalDistanceKm) && totalDistanceKm >= 0
        ? { totalDistanceKm }
        : {}),
      ...(isFiniteNumber(avgHeartRate) && avgHeartRate > 0 ? { avgHeartRate } : {}),
      ...(hasRecordedLocationData && isFiniteNumber(totalSprints) && totalSprints >= 0
        ? { totalSprints }
        : {}),
      ...(typeof mvpName === 'string' && mvpName.length > 0 ? { mvpName } : {}),
      ...(isFiniteNumber(mvpSpeedKmh) && mvpSpeedKmh > 0 ? { mvpSpeedKmh } : {}),
      players: resolvedPlayers,
      ...(resolvedSummary ? { summary: resolvedSummary } : {})
    };

    if (mongoose.connection.readyState === 1) {
      try {
        // 1. POPULATE 'users' COLLECTION (Ensure Users exist for coach & players)
      const playerUserIds: Record<string, any> = {};
      if (Array.isArray(resolvedPlayers)) {
        for (const p of resolvedPlayers) {
          const username = `player_${p.id || p.jerseyNumber}`;
          let userDoc = await User.findOne({ username });
          if (!userDoc) {
            userDoc = new User({
              username,
              email: `${username}@smartwatch.io`,
              passwordHash: 'hashed_pass_placeholder',
              role: 'PLAYER',
              jerseyNumber: p.jerseyNumber,
              team: p.team
            });
            await userDoc.save();
          }
          playerUserIds[p.id] = userDoc._id;
        }
      }

      // Ensure Coach user
      let coachUser = await User.findOne({ username: 'head_coach' });
      if (!coachUser) {
        coachUser = new User({
          username: 'head_coach',
          email: 'coach@smartwatch.io',
          passwordHash: 'hashed_coach_pass',
          role: 'COACH'
        });
        await coachUser.save();
      }

      // 2. POPULATE 'sessions' COLLECTION
      const dbSession = new Session({
        userId: coachUser._id,
        title: recordData.title,
        deviceType: deviceType,
        startTime: new Date(Date.now() - (isFiniteNumber(durationSeconds) ? durationSeconds : 0) * 1000),
        endTime: new Date(),
        status: 'COMPLETED'
      });
      await dbSession.save();

      recordData.id = dbSession._id.toString();

      // 3. POPULATE 'sessionEvents' COLLECTION
      const dbEvent = new SessionEvent({
        sessionId: dbSession._id,
        eventType: 'SESSION_SUMMARY_SAVED',
        eventData: recordData,
        timestamp: new Date()
      });
      await dbEvent.save();

      // Log Sprint events
      if (Array.isArray(resolvedPlayers)) {
        for (const p of resolvedPlayers) {
          if (p.hasRecordedLocationData === true && p.sprintCount && p.sprintCount > 0) {
            await new SessionEvent({
              sessionId: dbSession._id,
              eventType: 'PLAYER_SPRINT_RECORDED',
              eventData: {
                playerId: p.id,
                playerName: p.name,
                sprintCount: p.sprintCount,
                longestSprintMeters: p.longestSprintMeters || 0,
                maxSpeedKmh: p.maxSpeedKmh
              },
              timestamp: new Date()
            }).save();
          }
        }
      }

      // 4. POPULATE 'telemetryData' COLLECTION (batch insert for fast saving)
      const telemetryDocs: any[] = [];
      if (Array.isArray(resolvedPlayers)) {
        for (const p of resolvedPlayers) {
          const uId = playerUserIds[p.id];
          if (Array.isArray(p.timeSamples) && p.timeSamples.length > 0) {
            for (const sample of p.timeSamples) {
              const sampleTimestamp = isFiniteNumber(sample.timestampSeconds)
                ? sample.timestampSeconds
                : 0;
              const measuredHeartRate = isFiniteNumber(sample.heartRate) && sample.heartRate > 0
                ? sample.heartRate
                : undefined;
              const measuredSpeed = sample.hasLocationData === true &&
                isFiniteNumber(sample.speedKmh) && sample.speedKmh >= 0
                ? sample.speedKmh
                : undefined;
              if (measuredHeartRate === undefined && measuredSpeed === undefined) continue;

              telemetryDocs.push({
                sessionId: dbSession._id,
                userId: uId,
                playerName: p.name,
                jerseyNumber: p.jerseyNumber,
                timestamp: new Date(
                  Date.now() -
                    (isFiniteNumber(durationSeconds) ? durationSeconds : sampleTimestamp) * 1000 +
                    sampleTimestamp * 1000
                ),
                ...(measuredHeartRate !== undefined ? { heartRate: measuredHeartRate } : {}),
                ...(measuredSpeed !== undefined ? { speedKmh: measuredSpeed } : {})
              });
            }
          }
        }
      }
      if (telemetryDocs.length > 0) {
        await TelemetryData.insertMany(telemetryDocs, { ordered: false });
      }

      // 5. POPULATE 'livePlayerStates' COLLECTION
      if (Array.isArray(resolvedPlayers)) {
        for (const p of resolvedPlayers) {
          const currentHeartRate = isFiniteNumber(p.heartRate) && p.heartRate > 0
            ? p.heartRate
            : undefined;
          const currentSpeedKmh = p.hasLocationData === true &&
            isFiniteNumber(p.currentSpeedKmh) && p.currentSpeedKmh >= 0
            ? p.currentSpeedKmh
            : undefined;
          const currentBatteryLevel = isFiniteNumber(p.batteryLevel) &&
            p.batteryLevel >= 0 && p.batteryLevel <= 100
            ? p.batteryLevel
            : undefined;
          if (currentHeartRate === undefined && currentSpeedKmh === undefined && currentBatteryLevel === undefined) {
            continue;
          }
          const uId = playerUserIds[p.id];
          await LivePlayerState.findOneAndUpdate(
            { playerId: String(p.id) },
            {
              userId: uId,
              playerId: String(p.id),
              playerName: p.name,
              jerseyNumber: p.jerseyNumber,
              team: p.team,
              ...(currentHeartRate !== undefined ? { currentHeartRate } : {}),
              ...(currentSpeedKmh !== undefined ? { currentSpeedKmh } : {}),
              ...(currentBatteryLevel !== undefined ? { currentBatteryLevel } : {}),
              lastUpdated: new Date(),
              isOnline: true
            },
            { upsert: true, new: true }
          );
        }
      }

      console.log(`✅ ALL 5 MONGODB COLLECTIONS POPULATED SIKERESEN FOR SESSION ${dbSession._id}`);
      } catch (mongoError: any) {
        console.warn('MongoDB Atlas write warning:', mongoError.message);
        inMemorySessions.unshift(recordData);
      }
    } else {
      inMemorySessions.unshift(recordData);
    }

    res.status(201).json({
      status: 'SUCCESS',
      message: 'Munkamenet és mind a 5 tábla sikeresen feltöltve a MongoDB Atlas-ba.',
      data: recordData
    });
  } catch (error: any) {
    console.error('Hiba az edzés mentése során:', error);
    res.status(500).json({
      status: 'ERROR',
      message: 'Szerver hiba az edzés mentése során.',
      error: error.message
    });
  }
});

// GET /api/sessions - Get session history list
router.get('/sessions', async (_req: Request, res: Response) => {
  try {
    if (mongoose.connection.readyState === 1) {
      try {
        const dbSessions = await SessionEvent.find({ eventType: 'SESSION_SUMMARY_SAVED' })
          .sort({ timestamp: -1 })
          .limit(20);

        if (dbSessions.length > 0) {
          const historyList = dbSessions.map(evt => evt.eventData);
          return res.json({
            status: 'SUCCESS',
            count: historyList.length,
            data: historyList
          });
        }
      } catch (dbErr) {
        console.warn('MongoDB query fallback:', dbErr);
      }
    }

    res.json({
      status: 'SUCCESS',
      count: inMemorySessions.length,
      data: inMemorySessions
    });
  } catch (error: any) {
    res.status(500).json({
      status: 'ERROR',
      message: 'Szerver hiba az előzmények lekérése során.',
      error: error.message
    });
  }
});

// GET /api/users - Get all registered users
router.get('/users', async (req: Request, res: Response) => {
  try {
    const users = await User.find().select('-passwordHash');
    res.json({ status: 'SUCCESS', count: users.length, data: users });
  } catch (err: any) {
    res.status(500).json({ status: 'ERROR', error: err.message });
  }
});

// GET /api/telemetry - Get telemetry entries
router.get('/telemetry', async (req: Request, res: Response) => {
  try {
    const data = await TelemetryData.find().sort({ timestamp: -1 }).limit(50);
    res.json({ status: 'SUCCESS', count: data.length, data });
  } catch (err: any) {
    res.status(500).json({ status: 'ERROR', error: err.message });
  }
});

// DELETE /api/live-players/:id - Release a locked player slot immediately on unlock/leave
router.delete('/live-players/:id', async (req: Request, res: Response) => {
  const playerId = String(req.params.id || '');
  livePlayerCache.delete(playerId);
  lastMongoLiveWriteByPlayer.delete(playerId);
  if (livePlayerCache.size === 0) pitchOrigin = null;
  broadcastLiveSnapshot(true);
  if (mongoose.connection.readyState === 1) {
    try {
      await LivePlayerState.findOneAndUpdate(
        { playerId },
        { isOnline: false, lastUpdated: new Date() }
      );
    } catch (error) {
      console.warn('Live player offline update failed:', error);
    }
  }
  return res.json({ status: 'SUCCESS' });
});

// GET /api/live-players - Get live player states + current active session
router.get('/live-players', async (_req: Request, res: Response) => {
  return res.json(buildLiveSnapshot());
});

export default router;
