export const STANDARD_5V5_PITCH = Object.freeze({
  lengthMeters: 40,
  widthMeters: 20
});

export const SPRINT_START_KMH = 14.0;
export const SPRINT_CONTINUE_KMH = 11.5;
export const SPRINT_GRACE_MS = 1500;
export const SPRINT_MIN_DURATION_SEC = 1.5;
export const SPRINT_MIN_DISTANCE_METERS = 5.0;
export const ACTIVE_MOVEMENT_KMH = 2.0;
export const HIGH_INTENSITY_KMH = 10.0;

export type LiveTelemetrySampleInput = {
  playerId: string;
  playerName: string;
  jerseyNumber: number;
  team: 'WHITE' | 'BLACK';
  role: string;
  heartRate?: number;
  speedKmh?: number;
  distanceMeters?: number;
  currentX?: number;
  currentY?: number;
  latitude?: number;
  longitude?: number;
  hasLocationData: boolean;
  timestampMs: number;
};

export type SprintBurst = {
  startSec: number;
  endSec: number;
  durationSec: number;
  distanceMeters: number;
  peakSpeedKmh: number;
  startX: number;
  startY: number;
  endX: number;
  endY: number;
};

export type HrZoneDistribution = {
  z1Percent: number; // < 120
  z2Percent: number; // 120 - 139
  z3Percent: number; // 140 - 159
  z4Percent: number; // 160 - 179
  z5Percent: number; // >= 180
};

export type PlayerTimeSample = {
  timestampSeconds: number;
  heartRate: number;
  speedKmh: number;
  hasLocationData: boolean;
};

export type PlayerGameSummary = {
  id: string;
  name: string;
  jerseyNumber: number;
  team: 'WHITE' | 'BLACK';
  role: string;
  hasLocationData: boolean;
  hasRecordedLocationData: boolean;
  activeSamplesCount: number;
  distanceMeters: number;
  distanceKm: number;
  metersPerMinute: number;
  highIntensityDistanceMeters: number;
  maxSpeedKmh: number;
  maxSpeedAtSec: number;
  avgSpeedKmh: number;
  avgMovingSpeedKmh: number;
  activeMotionPercent: number;
  sprintCount: number;
  longestSprintMeters: number;
  longestSprintDurationSec: number;
  longestSprintPeakSpeedKmh: number;
  longestSprintAtSec: number;
  totalSprintDistanceMeters: number;
  heartRate: number;
  minHeartRate: number;
  avgHeartRate: number;
  maxHeartRate: number;
  maxHeartRateAtSec: number;
  highHrPercent: number;
  zoneDistribution: HrZoneDistribution;
  performanceScore: number;
  sprints: SprintBurst[];
  trail: Array<[number, number]>;
  timeSamples: PlayerTimeSample[];
};

export type MatchAward = {
  key:
    | 'FASTEST'
    | 'LONGEST_SPRINT'
    | 'HIGHEST_HR'
    | 'MOST_DISTANCE'
    | 'SPRINT_KING'
    | 'CALMEST_ENGINE';
  icon: string;
  title: string;
  subtitle: string;
  accent: 'emerald' | 'amber' | 'red' | 'sky' | 'purple' | 'cyan';
  playerId: string | null;
  playerName: string;
  team: 'WHITE' | 'BLACK' | null;
  jerseyNumber: number | null;
  valueText: string;
  detailText: string;
};

export type MatchInsight = {
  id: string;
  icon: string;
  category: string;
  title: string;
  detail: string;
};

export type TeamSummaryStats = {
  team: 'WHITE' | 'BLACK';
  playerCount: number;
  totalDistanceMeters: number;
  avgDistanceMeters: number;
  maxSpeedKmh: number;
  totalSprints: number;
  longestSprintMeters: number;
  avgHeartRate: number;
  maxHeartRate: number;
  avgPerformanceScore: number;
};

export type GameSummary = {
  gameKey: string;
  sessionId: string;
  sessionCode: string;
  title: string;
  gameNumber: number;
  dateFormatted: string;
  durationSeconds: number;
  pitchConfig: { lengthMeters: number; widthMeters: number };
  sprintThresholdKmh: number;
  totals: {
    participantCount: number;
    whiteCount: number;
    blackCount: number;
    totalDistanceMeters: number;
    totalDistanceKm: number;
    totalSprints: number;
    longestSprintMeters: number;
    longestSprintPlayerName: string;
    topSpeedKmh: number;
    topSpeedPlayerName: string;
    maxHeartRate: number;
    maxHeartRatePlayerName: string;
    avgHeartRate: number;
  };
  awards: MatchAward[];
  insights: MatchInsight[];
  teamComparison: {
    white: TeamSummaryStats;
    black: TeamSummaryStats;
  };
  players: PlayerGameSummary[];
};

type ActiveSprintState = {
  startSec: number;
  startTimestampMs: number;
  lastTimestampMs: number;
  lastAboveMs: number;
  startGameDistMeters: number;
  lastGameDistMeters: number;
  peakSpeedKmh: number;
  startX: number;
  startY: number;
  endX: number;
  endY: number;
  startLat?: number;
  startLon?: number;
  endLat?: number;
  endLon?: number;
};

type SecondBucket = {
  hrSum: number;
  hrCount: number;
  speedSum: number;
  speedCount: number;
  maxSpeed: number;
  hasLocationData: boolean;
};

type PlayerAccumulator = {
  id: string;
  name: string;
  jerseyNumber: number;
  team: 'WHITE' | 'BLACK';
  role: string;
  hasRecordedLocationData: boolean;
  lastRawDistanceMeters: number | null;
  gameDistanceMeters: number;
  highIntensityDistanceMeters: number;
  lastHeartRate: number;
  minHeartRate: number;
  maxHeartRate: number;
  maxHeartRateAtSec: number;
  maxSpeedKmh: number;
  maxSpeedAtSec: number;
  sprints: SprintBurst[];
  activeSprint: ActiveSprintState | null;
  trail: Array<[number, number]>;
  secondBuckets: Map<number, SecondBucket>;
};

const round1 = (n: number): number => Math.round(n * 10) / 10;
const round2 = (n: number): number => Math.round(n * 100) / 100;

const formatSecClock = (sec: number): string => {
  const s = Math.max(0, Math.floor(sec));
  const mm = String(Math.floor(s / 60)).padStart(2, '0');
  const ss = String(s % 60).padStart(2, '0');
  return `${mm}:${ss}`;
};

const haversineMeters = (lat1: number, lon1: number, lat2: number, lon2: number): number => {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const R = 6371000;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) *
    Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
};

export class GameAnalyticsEngine {
  private sessionId = '';
  private sessionCode = '';
  private title = '5v5 Edzés';
  private gameNumber = 0;
  private accumulators = new Map<string, PlayerAccumulator>();
  private lastSummary: GameSummary | null = null;

  public resetSession(): void {
    this.sessionId = '';
    this.sessionCode = '';
    this.title = '5v5 Edzés';
    this.gameNumber = 0;
    this.accumulators.clear();
    this.lastSummary = null;
  }

  public startFreshGame(
    meta: { sessionId: string; sessionCode: string; title: string; gameNumber: number },
    seedPlayers: LiveTelemetrySampleInput[] = []
  ): void {
    this.sessionId = meta.sessionId;
    this.sessionCode = meta.sessionCode;
    this.title = meta.title;
    this.gameNumber = meta.gameNumber;
    this.accumulators.clear();
    this.lastSummary = null;

    for (const p of seedPlayers) {
      const acc = this.ensureAccumulator(p);
      // Seed baseline cumulative distance so the new game starts cleanly at 0 m
      if (p.hasLocationData && typeof p.distanceMeters === 'number' && Number.isFinite(p.distanceMeters)) {
        acc.lastRawDistanceMeters = p.distanceMeters;
      }
      if (typeof p.heartRate === 'number' && p.heartRate > 0) {
        acc.lastHeartRate = p.heartRate;
        acc.minHeartRate = p.heartRate;
        acc.maxHeartRate = p.heartRate;
        acc.maxHeartRateAtSec = 0;
      }
      if (p.hasLocationData && typeof p.currentX === 'number' && typeof p.currentY === 'number') {
        acc.hasRecordedLocationData = true;
        acc.trail.push([round2(p.currentX), round2(p.currentY)]);
      }
    }
  }

  public pauseGame(): void {
    for (const acc of this.accumulators.values()) {
      this.closeActiveSprint(acc);
    }
  }

  public recordTelemetry(sample: LiveTelemetrySampleInput, elapsedSeconds: number): void {
    const acc = this.ensureAccumulator(sample);
    const secKey = Math.max(0, Math.floor(elapsedSeconds));
    const nowMs = Number.isFinite(sample.timestampMs) ? sample.timestampMs : Date.now();

    let bucket = acc.secondBuckets.get(secKey);
    if (!bucket) {
      bucket = {
        hrSum: 0,
        hrCount: 0,
        speedSum: 0,
        speedCount: 0,
        maxSpeed: 0,
        hasLocationData: false
      };
      acc.secondBuckets.set(secKey, bucket);
    }

    // Heart rate tracking
    if (typeof sample.heartRate === 'number' && Number.isFinite(sample.heartRate) && sample.heartRate > 0) {
      const hr = Math.round(sample.heartRate);
      acc.lastHeartRate = hr;
      if (acc.minHeartRate === 0 || hr < acc.minHeartRate) {
        acc.minHeartRate = hr;
      }
      if (hr > acc.maxHeartRate) {
        acc.maxHeartRate = hr;
        acc.maxHeartRateAtSec = secKey;
      }
      bucket.hrSum += hr;
      bucket.hrCount += 1;
    }

    // GPS Speed, Distance, Trail, and Sprint state machine
    if (sample.hasLocationData) {
      acc.hasRecordedLocationData = true;
      const spd = typeof sample.speedKmh === 'number' && Number.isFinite(sample.speedKmh)
        ? Math.max(0, sample.speedKmh)
        : 0;

      // Delta distance tracking (resilient to phone resetting cumulative counter on new game)
      let deltaDist = 0;
      if (typeof sample.distanceMeters === 'number' && Number.isFinite(sample.distanceMeters) && sample.distanceMeters >= 0) {
        const rawDist = sample.distanceMeters;
        if (acc.lastRawDistanceMeters === null) {
          // If player joined mid-game with a small starting distance (<15m) or fresh reset, capture baseline cleanly
          acc.lastRawDistanceMeters = rawDist;
        } else if (rawDist >= acc.lastRawDistanceMeters) {
          const diff = rawDist - acc.lastRawDistanceMeters;
          if (diff <= 50) {
            deltaDist = diff;
            acc.gameDistanceMeters += diff;
          }
          acc.lastRawDistanceMeters = rawDist;
        } else {
          // Phone counter was reset (e.g. resetSessionDistance fired slightly after game/start)
          if (rawDist <= 25) {
            deltaDist = rawDist;
            acc.gameDistanceMeters += rawDist;
          }
          acc.lastRawDistanceMeters = rawDist;
        }
      }

      if (deltaDist > 0 && spd >= HIGH_INTENSITY_KMH) {
        acc.highIntensityDistanceMeters += deltaDist;
      }

      if (spd > acc.maxSpeedKmh) {
        acc.maxSpeedKmh = spd;
        acc.maxSpeedAtSec = secKey;
      }

      bucket.hasLocationData = true;
      bucket.speedSum += spd;
      bucket.speedCount += 1;
      bucket.maxSpeed = Math.max(bucket.maxSpeed, spd);

      const px = typeof sample.currentX === 'number' && Number.isFinite(sample.currentX) ? sample.currentX : 0.5;
      const py = typeof sample.currentY === 'number' && Number.isFinite(sample.currentY) ? sample.currentY : 0.5;
      const lastPt = acc.trail[acc.trail.length - 1];
      if (!lastPt || Math.hypot(lastPt[0] - px, lastPt[1] - py) > 0.008) {
        acc.trail.push([round2(px), round2(py)]);
        if (acc.trail.length > 220) acc.trail.shift();
      }

      // Hysteresis Sprint Detector
      this.updateSprintState(acc, {
        secKey,
        nowMs,
        speedKmh: spd,
        x: px,
        y: py,
        lat: sample.latitude,
        lon: sample.longitude
      });
    }
  }

  public finalizeGame(
    elapsedSeconds: number,
    fallbackPlayers: LiveTelemetrySampleInput[] = []
  ): GameSummary {
    // Ensure any online player who never sent a packet during RUNNING still appears
    for (const p of fallbackPlayers) {
      if (!this.accumulators.has(p.playerId)) {
        const acc = this.ensureAccumulator(p);
        if (typeof p.heartRate === 'number' && p.heartRate > 0) {
          acc.lastHeartRate = p.heartRate;
          acc.minHeartRate = p.heartRate;
          acc.maxHeartRate = p.heartRate;
        }
        if (p.hasLocationData) {
          acc.hasRecordedLocationData = true;
        }
      }
    }

    for (const acc of this.accumulators.values()) {
      this.closeActiveSprint(acc);
    }

    const summary = this.buildSummary(Math.max(1, Math.floor(elapsedSeconds)));
    this.lastSummary = summary;
    return summary;
  }

  public getLastSummary(): GameSummary | null {
    return this.lastSummary;
  }

  private ensureAccumulator(sample: LiveTelemetrySampleInput): PlayerAccumulator {
    let acc = this.accumulators.get(sample.playerId);
    if (!acc) {
      acc = {
        id: sample.playerId,
        name: sample.playerName,
        jerseyNumber: sample.jerseyNumber,
        team: sample.team,
        role: sample.role,
        hasRecordedLocationData: false,
        lastRawDistanceMeters: null,
        gameDistanceMeters: 0,
        highIntensityDistanceMeters: 0,
        lastHeartRate: 0,
        minHeartRate: 0,
        maxHeartRate: 0,
        maxHeartRateAtSec: 0,
        maxSpeedKmh: 0,
        maxSpeedAtSec: 0,
        sprints: [],
        activeSprint: null,
        trail: [],
        secondBuckets: new Map()
      };
      this.accumulators.set(sample.playerId, acc);
    } else {
      acc.name = sample.playerName;
      acc.jerseyNumber = sample.jerseyNumber;
      acc.team = sample.team;
      acc.role = sample.role;
    }
    return acc;
  }

  private updateSprintState(
    acc: PlayerAccumulator,
    point: {
      secKey: number;
      nowMs: number;
      speedKmh: number;
      x: number;
      y: number;
      lat?: number;
      lon?: number;
    }
  ): void {
    const active = acc.activeSprint;
    if (!active) {
      if (point.speedKmh >= SPRINT_START_KMH) {
        acc.activeSprint = {
          startSec: point.secKey,
          startTimestampMs: point.nowMs,
          lastTimestampMs: point.nowMs,
          lastAboveMs: point.nowMs,
          startGameDistMeters: acc.gameDistanceMeters,
          lastGameDistMeters: acc.gameDistanceMeters,
          peakSpeedKmh: point.speedKmh,
          startX: point.x,
          startY: point.y,
          endX: point.x,
          endY: point.y,
          startLat: point.lat,
          startLon: point.lon,
          endLat: point.lat,
          endLon: point.lon
        };
      }
      return;
    }

    if (point.speedKmh >= SPRINT_CONTINUE_KMH) {
      active.lastAboveMs = point.nowMs;
      active.lastTimestampMs = point.nowMs;
      active.lastGameDistMeters = acc.gameDistanceMeters;
      active.peakSpeedKmh = Math.max(active.peakSpeedKmh, point.speedKmh);
      active.endX = point.x;
      active.endY = point.y;
      if (point.lat !== undefined && point.lon !== undefined) {
        active.endLat = point.lat;
        active.endLon = point.lon;
      }
    } else if (point.nowMs - active.lastAboveMs > SPRINT_GRACE_MS) {
      this.closeActiveSprint(acc);
    }
  }

  private closeActiveSprint(acc: PlayerAccumulator): void {
    const active = acc.activeSprint;
    if (!active) return;
    acc.activeSprint = null;

    const durationSec = Math.max(0, (active.lastTimestampMs - active.startTimestampMs) / 1000);
    const distFromCounter = Math.max(0, active.lastGameDistMeters - active.startGameDistMeters);
    let distFromCoords = 0;
    if (
      typeof active.startLat === 'number' &&
      typeof active.startLon === 'number' &&
      typeof active.endLat === 'number' &&
      typeof active.endLon === 'number'
    ) {
      distFromCoords = haversineMeters(active.startLat, active.startLon, active.endLat, active.endLon);
    }
    const distanceMeters = distFromCounter > 0 || distFromCoords >= 4
      ? Math.max(distFromCounter, distFromCoords)
      : 0;

    if (durationSec >= SPRINT_MIN_DURATION_SEC && distanceMeters >= SPRINT_MIN_DISTANCE_METERS) {
      acc.sprints.push({
        startSec: active.startSec,
        endSec: Math.max(active.startSec + 1, Math.round(active.startSec + durationSec)),
        durationSec: round1(durationSec),
        distanceMeters: round1(distanceMeters),
        peakSpeedKmh: round1(active.peakSpeedKmh),
        startX: round2(active.startX),
        startY: round2(active.startY),
        endX: round2(active.endX),
        endY: round2(active.endY)
      });
    }
  }

  private buildSummary(durationSeconds: number): GameSummary {
    const durationMinutes = Math.max(1 / 60, durationSeconds / 60);

    const players: PlayerGameSummary[] = [...this.accumulators.values()].map((acc) => {
      const sortedSeconds = [...acc.secondBuckets.keys()].sort((a, b) => a - b);
      const timeSamples: PlayerTimeSample[] = sortedSeconds.map((sec) => {
        const b = acc.secondBuckets.get(sec)!;
        return {
          timestampSeconds: sec,
          heartRate: b.hrCount > 0 ? Math.round(b.hrSum / b.hrCount) : 0,
          speedKmh: b.speedCount > 0 ? round1(b.speedSum / b.speedCount) : 0,
          hasLocationData: b.hasLocationData
        };
      });

      const hrSamples = timeSamples.map((s) => s.heartRate).filter((v) => v > 0);
      const avgHeartRate = hrSamples.length > 0
        ? Math.round(hrSamples.reduce((a, b) => a + b, 0) / hrSamples.length)
        : acc.lastHeartRate;

      const zCounts = [0, 0, 0, 0, 0];
      for (const hr of hrSamples) {
        if (hr < 120) zCounts[0]++;
        else if (hr < 140) zCounts[1]++;
        else if (hr < 160) zCounts[2]++;
        else if (hr < 180) zCounts[3]++;
        else zCounts[4]++;
      }
      const hrTotal = hrSamples.length || 1;
      const zoneDistribution: HrZoneDistribution = hrSamples.length > 0
        ? {
            z1Percent: round1((zCounts[0] * 100) / hrTotal),
            z2Percent: round1((zCounts[1] * 100) / hrTotal),
            z3Percent: round1((zCounts[2] * 100) / hrTotal),
            z4Percent: round1((zCounts[3] * 100) / hrTotal),
            z5Percent: round1((zCounts[4] * 100) / hrTotal)
          }
        : { z1Percent: 0, z2Percent: 0, z3Percent: 0, z4Percent: 0, z5Percent: 0 };
      const highHrPercent = round1(zoneDistribution.z4Percent + zoneDistribution.z5Percent);

      const locSamples = timeSamples.filter((s) => s.hasLocationData);
      const movingSamples = locSamples.filter((s) => s.speedKmh >= ACTIVE_MOVEMENT_KMH);
      const avgSpeedKmh = locSamples.length > 0
        ? round1(locSamples.reduce((s, x) => s + x.speedKmh, 0) / locSamples.length)
        : 0;
      const avgMovingSpeedKmh = movingSamples.length > 0
        ? round1(movingSamples.reduce((s, x) => s + x.speedKmh, 0) / movingSamples.length)
        : 0;
      const activeMotionPercent = locSamples.length > 0
        ? Math.round((movingSamples.length * 100) / locSamples.length)
        : 0;

      const distanceMeters = round1(acc.gameDistanceMeters);
      const distanceKm = round2(distanceMeters / 1000);
      const metersPerMinute = round1(distanceMeters / durationMinutes);

      const longestSprint = acc.sprints.reduce<SprintBurst | null>(
        (best, cur) => (!best || cur.distanceMeters > best.distanceMeters ? cur : best),
        null
      );
      const totalSprintDistanceMeters = round1(
        acc.sprints.reduce((sum, sp) => sum + sp.distanceMeters, 0)
      );

      // Work-rate / Performance Score (0–100), normalized for 5v5 kispálya & goalkeeper role
      const paceTarget = acc.role === 'GK' ? 35 : 95;
      const speedTarget = acc.role === 'GK' ? 16 : 22;
      const paceScore = Math.min(35, (metersPerMinute / paceTarget) * 35);
      const speedScore = Math.min(25, (acc.maxSpeedKmh / speedTarget) * 25);
      const sprintScore = Math.min(
        20,
        acc.sprints.length * 3.5 + (longestSprint ? Math.min(10, (longestSprint.distanceMeters / 25) * 10) : 0)
      );
      const intensityScore = Math.min(
        20,
        (activeMotionPercent / 100) * 12 + (Math.min(60, zoneDistribution.z3Percent + highHrPercent) / 60) * 8
      );
      const performanceScore = acc.hasRecordedLocationData || hrSamples.length > 0
        ? Math.max(1, Math.min(100, Math.round(paceScore + speedScore + sprintScore + intensityScore)))
        : 0;

      return {
        id: acc.id,
        name: acc.name,
        jerseyNumber: acc.jerseyNumber,
        team: acc.team,
        role: acc.role,
        hasLocationData: acc.hasRecordedLocationData,
        hasRecordedLocationData: acc.hasRecordedLocationData,
        activeSamplesCount: timeSamples.length,
        distanceMeters,
        distanceKm,
        metersPerMinute,
        highIntensityDistanceMeters: round1(acc.highIntensityDistanceMeters),
        maxSpeedKmh: round1(acc.maxSpeedKmh),
        maxSpeedAtSec: acc.maxSpeedAtSec,
        avgSpeedKmh,
        avgMovingSpeedKmh,
        activeMotionPercent,
        sprintCount: acc.sprints.length,
        longestSprintMeters: longestSprint ? longestSprint.distanceMeters : 0,
        longestSprintDurationSec: longestSprint ? longestSprint.durationSec : 0,
        longestSprintPeakSpeedKmh: longestSprint ? longestSprint.peakSpeedKmh : 0,
        longestSprintAtSec: longestSprint ? longestSprint.startSec : 0,
        totalSprintDistanceMeters,
        heartRate: acc.lastHeartRate,
        minHeartRate: acc.minHeartRate,
        avgHeartRate,
        maxHeartRate: acc.maxHeartRate,
        maxHeartRateAtSec: acc.maxHeartRateAtSec,
        highHrPercent,
        zoneDistribution,
        performanceScore,
        sprints: acc.sprints,
        trail: acc.trail,
        timeSamples
      };
    });

    players.sort((a, b) => {
      if (b.performanceScore !== a.performanceScore) return b.performanceScore - a.performanceScore;
      return b.distanceMeters - a.distanceMeters;
    });

    const whitePlayers = players.filter((p) => p.team === 'WHITE');
    const blackPlayers = players.filter((p) => p.team === 'BLACK');

    const totalDistanceMeters = round1(players.reduce((s, p) => s + p.distanceMeters, 0));
    const totalDistanceKm = round2(totalDistanceMeters / 1000);
    const totalSprints = players.reduce((s, p) => s + p.sprintCount, 0);

    const fastestPlayer = players
      .filter((p) => p.maxSpeedKmh > 0)
      .sort((a, b) => b.maxSpeedKmh - a.maxSpeedKmh)[0] || null;

    const longestSprintPlayer = players
      .filter((p) => p.longestSprintMeters > 0)
      .sort((a, b) => b.longestSprintMeters - a.longestSprintMeters)[0] || null;

    const maxHrPlayer = players
      .filter((p) => p.maxHeartRate > 0)
      .sort((a, b) => b.maxHeartRate - a.maxHeartRate)[0] || null;

    const validAvgHrs = players.map((p) => p.avgHeartRate).filter((v) => v > 0);
    const avgHeartRate = validAvgHrs.length > 0
      ? Math.round(validAvgHrs.reduce((a, b) => a + b, 0) / validAvgHrs.length)
      : 0;

    const teamComparison = {
      white: this.computeTeamStats('WHITE', whitePlayers),
      black: this.computeTeamStats('BLACK', blackPlayers)
    };

    const awards = this.buildAwards(players);
    const insights = this.buildInsights(players, teamComparison, durationSeconds, totalDistanceMeters);

    return {
      gameKey: `${this.sessionId}_g${this.gameNumber}`,
      sessionId: this.sessionId,
      sessionCode: this.sessionCode,
      title: `${this.title} (#${Math.max(1, this.gameNumber)})`,
      gameNumber: Math.max(1, this.gameNumber),
      dateFormatted: new Date().toISOString().replace('T', ' ').substring(0, 16),
      durationSeconds,
      pitchConfig: { ...STANDARD_5V5_PITCH },
      sprintThresholdKmh: SPRINT_START_KMH,
      totals: {
        participantCount: players.length,
        whiteCount: whitePlayers.length,
        blackCount: blackPlayers.length,
        totalDistanceMeters,
        totalDistanceKm,
        totalSprints,
        longestSprintMeters: longestSprintPlayer ? longestSprintPlayer.longestSprintMeters : 0,
        longestSprintPlayerName: longestSprintPlayer ? longestSprintPlayer.name : '',
        topSpeedKmh: fastestPlayer ? fastestPlayer.maxSpeedKmh : 0,
        topSpeedPlayerName: fastestPlayer ? fastestPlayer.name : '',
        maxHeartRate: maxHrPlayer ? maxHrPlayer.maxHeartRate : 0,
        maxHeartRatePlayerName: maxHrPlayer ? maxHrPlayer.name : '',
        avgHeartRate
      },
      awards,
      insights,
      teamComparison,
      players
    };
  }

  private computeTeamStats(team: 'WHITE' | 'BLACK', list: PlayerGameSummary[]): TeamSummaryStats {
    if (list.length === 0) {
      return {
        team,
        playerCount: 0,
        totalDistanceMeters: 0,
        avgDistanceMeters: 0,
        maxSpeedKmh: 0,
        totalSprints: 0,
        longestSprintMeters: 0,
        avgHeartRate: 0,
        maxHeartRate: 0,
        avgPerformanceScore: 0
      };
    }
    const totalDist = round1(list.reduce((s, p) => s + p.distanceMeters, 0));
    const hrs = list.map((p) => p.avgHeartRate).filter((v) => v > 0);
    return {
      team,
      playerCount: list.length,
      totalDistanceMeters: totalDist,
      avgDistanceMeters: round1(totalDist / list.length),
      maxSpeedKmh: round1(Math.max(...list.map((p) => p.maxSpeedKmh))),
      totalSprints: list.reduce((s, p) => s + p.sprintCount, 0),
      longestSprintMeters: round1(Math.max(...list.map((p) => p.longestSprintMeters))),
      avgHeartRate: hrs.length > 0 ? Math.round(hrs.reduce((a, b) => a + b, 0) / hrs.length) : 0,
      maxHeartRate: Math.max(...list.map((p) => p.maxHeartRate)),
      avgPerformanceScore: Math.round(list.reduce((s, p) => s + p.performanceScore, 0) / list.length)
    };
  }

  private buildAwards(players: PlayerGameSummary[]): MatchAward[] {
    const fastest = players
      .filter((p) => p.maxSpeedKmh > 0)
      .sort((a, b) => b.maxSpeedKmh - a.maxSpeedKmh)[0] || null;

    const longestSprint = players
      .filter((p) => p.longestSprintMeters > 0)
      .sort((a, b) => b.longestSprintMeters - a.longestSprintMeters)[0] || null;

    const highestHr = players
      .filter((p) => p.maxHeartRate > 0)
      .sort((a, b) => b.maxHeartRate - a.maxHeartRate)[0] || null;

    const mostDistance = players
      .filter((p) => p.distanceMeters > 0)
      .sort((a, b) => b.distanceMeters - a.distanceMeters)[0] || null;

    const sprintKing = players
      .filter((p) => p.sprintCount > 0)
      .sort((a, b) => {
        if (b.sprintCount !== a.sprintCount) return b.sprintCount - a.sprintCount;
        return b.totalSprintDistanceMeters - a.totalSprintDistanceMeters;
      })[0] || null;

    const calmest = players
      .filter((p) => p.avgHeartRate > 0)
      .sort((a, b) => a.avgHeartRate - b.avgHeartRate)[0] || null;

    return [
      {
        key: 'FASTEST',
        icon: '⚡',
        title: 'Leggyorsabb játékos',
        subtitle: 'VILLÁM • TOP SEBESSÉG',
        accent: 'amber',
        playerId: fastest?.id ?? null,
        playerName: fastest?.name ?? 'Nincs mért sebesség',
        team: fastest?.team ?? null,
        jerseyNumber: fastest?.jerseyNumber ?? null,
        valueText: fastest ? `${fastest.maxSpeedKmh.toFixed(1)} km/h` : '--',
        detailText: fastest
          ? `${formatSecClock(fastest.maxSpeedAtSec)}-nál • Átlag mozgás: ${fastest.avgMovingSpeedKmh.toFixed(1)} km/h`
          : 'Még nem érkezett GPS sebességadat'
      },
      {
        key: 'LONGEST_SPRINT',
        icon: '🚀',
        title: 'Leghosszabb sprint',
        subtitle: `≥${SPRINT_START_KMH.toFixed(0)} KM/H ROBBANÁS`,
        accent: 'emerald',
        playerId: longestSprint?.id ?? null,
        playerName: longestSprint?.name ?? 'Nem volt sprint',
        team: longestSprint?.team ?? null,
        jerseyNumber: longestSprint?.jerseyNumber ?? null,
        valueText: longestSprint ? `${longestSprint.longestSprintMeters.toFixed(1)} m` : '0 m',
        detailText: longestSprint
          ? `${longestSprint.longestSprintDurationSec.toFixed(1)} mp • ${longestSprint.longestSprintPeakSpeedKmh.toFixed(1)} km/h (${formatSecClock(longestSprint.longestSprintAtSec)})`
          : `Legalább ${SPRINT_START_KMH.toFixed(0)} km/h (${SPRINT_MIN_DISTANCE_METERS}m+, ${SPRINT_MIN_DURATION_SEC}mp+) szükséges`
      },
      {
        key: 'HIGHEST_HR',
        icon: '❤️‍🔥',
        title: 'Legmagasabb pulzus',
        subtitle: 'VÖRÖS ZÓNA CSÚCS',
        accent: 'red',
        playerId: highestHr?.id ?? null,
        playerName: highestHr?.name ?? 'Nincs pulzusadat',
        team: highestHr?.team ?? null,
        jerseyNumber: highestHr?.jerseyNumber ?? null,
        valueText: highestHr ? `${highestHr.maxHeartRate} bpm` : '--',
        detailText: highestHr
          ? `${formatSecClock(highestHr.maxHeartRateAtSec)}-nál • Átlag: ${highestHr.avgHeartRate} bpm • Z4–Z5: ${highestHr.highHrPercent.toFixed(0)}%`
          : 'Nincs rögzített pulzusmérés'
      },
      {
        key: 'MOST_DISTANCE',
        icon: '🏃',
        title: 'Legtöbbet futó',
        subtitle: 'MARATONISTA • ÖSSZTÁV',
        accent: 'sky',
        playerId: mostDistance?.id ?? null,
        playerName: mostDistance?.name ?? 'Nincs mért táv',
        team: mostDistance?.team ?? null,
        jerseyNumber: mostDistance?.jerseyNumber ?? null,
        valueText: mostDistance
          ? (mostDistance.distanceMeters >= 1000
              ? `${mostDistance.distanceKm.toFixed(2)} km`
              : `${Math.round(mostDistance.distanceMeters)} m`)
          : '0 m',
        detailText: mostDistance
          ? `${mostDistance.metersPerMinute.toFixed(0)} m/perc • ${mostDistance.activeMotionPercent}% aktív mozgás`
          : 'Nem történt mért elmozdulás'
      },
      {
        key: 'SPRINT_KING',
        icon: '💥',
        title: 'Sprintkirály',
        subtitle: 'ROBBANÉKONYSÁG',
        accent: 'purple',
        playerId: sprintKing?.id ?? null,
        playerName: sprintKing?.name ?? 'Nem volt sprint',
        team: sprintKing?.team ?? null,
        jerseyNumber: sprintKing?.jerseyNumber ?? null,
        valueText: sprintKing ? `${sprintKing.sprintCount} db` : '0 db',
        detailText: sprintKing
          ? `Összesen ${Math.round(sprintKing.totalSprintDistanceMeters)} m sprintben`
          : 'Egyetlen játékos sem ért el sprint küszöböt'
      },
      {
        key: 'CALMEST_ENGINE',
        icon: '🧊',
        title: 'Jégideg',
        subtitle: 'LEGALACSONYABB ÁTLAGPULZUS',
        accent: 'cyan',
        playerId: calmest?.id ?? null,
        playerName: calmest?.name ?? 'Nincs pulzusadat',
        team: calmest?.team ?? null,
        jerseyNumber: calmest?.jerseyNumber ?? null,
        valueText: calmest ? `${calmest.avgHeartRate} bpm` : '--',
        detailText: calmest
          ? `Min: ${calmest.minHeartRate} / Max: ${calmest.maxHeartRate} bpm • ${Math.round(calmest.distanceMeters)} m`
          : 'Nincs rögzített pulzusmérés'
      }
    ];
  }

  private buildInsights(
    players: PlayerGameSummary[],
    teams: { white: TeamSummaryStats; black: TeamSummaryStats },
    durationSeconds: number,
    totalDistanceMeters: number
  ): MatchInsight[] {
    const insights: MatchInsight[] = [];

    if (players.length === 0) {
      insights.push({
        id: 'empty',
        icon: '📡',
        category: 'Rendszer',
        title: 'Nem érkezett telemetria a játék alatt',
        detail: 'A következő meccs előtt zárold a játékosokat az Android appban, majd indítsd el a Játékot.'
      });
      return insights;
    }

    // 1. White vs Black Team Distance Comparison
    if (teams.white.playerCount > 0 && teams.black.playerCount > 0 && (teams.white.totalDistanceMeters > 0 || teams.black.totalDistanceMeters > 0)) {
      const wDist = teams.white.totalDistanceMeters;
      const bDist = teams.black.totalDistanceMeters;
      const leader = wDist >= bDist ? 'Fehér csapat' : 'Fekete csapat';
      const trailer = wDist >= bDist ? 'Fekete csapat' : 'Fehér csapat';
      const hi = Math.max(wDist, bDist);
      const lo = Math.min(wDist, bDist);
      const diffPct = lo > 0 ? Math.round(((hi - lo) / lo) * 100) : 100;
      insights.push({
        id: 'team-battle',
        icon: '⚔️',
        category: 'Csapatpárharc',
        title: diffPct >= 3 ? `A ${leader} ${diffPct}%-kal többet futott` : 'Fej-fej melletti futóteljesítmény',
        detail: `Fehér: ${Math.round(wDist)} m (${teams.white.totalSprints} sprint) vs. Fekete: ${Math.round(bDist)} m (${teams.black.totalSprints} sprint) — a ${trailer} ${Math.round(hi - lo)} m-rel maradt le.`
      });
    }

    // 2. Real-world distance comparison (400m athletics track & 40m 5v5 pitch lengths)
    if (totalDistanceMeters >= 20) {
      const pitchLengths = round1(totalDistanceMeters / STANDARD_5V5_PITCH.lengthMeters);
      const trackLaps = round2(totalDistanceMeters / 400);
      insights.push({
        id: 'distance-fun',
        icon: '🏟️',
        category: 'Pálya-hasonlat',
        title: `${totalDistanceMeters >= 1000 ? `${round2(totalDistanceMeters / 1000).toFixed(2)} km` : `${Math.round(totalDistanceMeters)} m`} összesített mezőnytáv`,
        detail: `Ez ${pitchLengths} darab 40m-es 5v5 kispálya-hossznak, vagy ${trackLaps} szabványos (400m) atlétikai körnek felel meg.`
      });
    }

    // 3. Longest sprint breakdown
    const longestSpPlayer = players
      .filter((p) => p.longestSprintMeters > 0)
      .sort((a, b) => b.longestSprintMeters - a.longestSprintMeters)[0];
    if (longestSpPlayer) {
      insights.push({
        id: 'longest-sprint-story',
        icon: '🚀',
        category: 'Csúcsrobbanás',
        title: `${longestSpPlayer.name} futotta a meccs leghosszabb sprintjét`,
        detail: `${formatSecClock(longestSpPlayer.longestSprintAtSec)}-nál ${longestSpPlayer.longestSprintMeters.toFixed(1)} m-t tett meg mindössze ${longestSpPlayer.longestSprintDurationSec.toFixed(1)} mp alatt (${longestSpPlayer.longestSprintPeakSpeedKmh.toFixed(1)} km/h csúcssebességgel).`
      });
    }

    // 4. Most intense minute (Peak Minute)
    const minuteStats = new Map<number, { hrSum: number; hrCount: number; spdSum: number; spdCount: number; sprints: number }>();
    for (const p of players) {
      for (const s of p.timeSamples) {
        const minIdx = Math.floor(s.timestampSeconds / 60);
        let entry = minuteStats.get(minIdx);
        if (!entry) {
          entry = { hrSum: 0, hrCount: 0, spdSum: 0, spdCount: 0, sprints: 0 };
          minuteStats.set(minIdx, entry);
        }
        if (s.heartRate > 0) {
          entry.hrSum += s.heartRate;
          entry.hrCount += 1;
        }
        if (s.hasLocationData) {
          entry.spdSum += s.speedKmh;
          entry.spdCount += 1;
        }
      }
      for (const sp of p.sprints) {
        const minIdx = Math.floor(sp.startSec / 60);
        const entry = minuteStats.get(minIdx);
        if (entry) entry.sprints += 1;
      }
    }
    if (minuteStats.size >= 1) {
      let peakMinute = -1;
      let peakScore = -1;
      let peakAvgHr = 0;
      let peakAvgSpd = 0;
      let peakSprints = 0;
      for (const [minIdx, st] of minuteStats.entries()) {
        const avgHr = st.hrCount > 0 ? st.hrSum / st.hrCount : 0;
        const avgSpd = st.spdCount > 0 ? st.spdSum / st.spdCount : 0;
        const score = avgHr * 0.6 + avgSpd * 8 + st.sprints * 18;
        if (score > peakScore) {
          peakScore = score;
          peakMinute = minIdx;
          peakAvgHr = Math.round(avgHr);
          peakAvgSpd = round1(avgSpd);
          peakSprints = st.sprints;
        }
      }
      if (peakMinute >= 0 && (peakAvgHr > 0 || peakAvgSpd > 0)) {
        const rangeLabel = `${formatSecClock(peakMinute * 60)}–${formatSecClock((peakMinute + 1) * 60)}`;
        insights.push({
          id: 'peak-minute',
          icon: '🔥',
          category: 'Legintenzívebb perc',
          title: `A ${rangeLabel} szakasz volt a meccs csúcspontja`,
          detail: `Ebben a percben ${peakAvgHr > 0 ? `${peakAvgHr} bpm átlagpulzus` : 'magas intenzitás'}, ${peakAvgSpd.toFixed(1)} km/h átlagos mozgássebesség és ${peakSprints} sprint született.`
        });
      }
    }

    // 5. Red Zone Hero (Z4 + Z5 heart rate intensity)
    const redZoneHero = players
      .filter((p) => p.highHrPercent > 0)
      .sort((a, b) => b.highHrPercent - a.highHrPercent)[0];
    if (redZoneHero) {
      insights.push({
        id: 'red-zone-hero',
        icon: '❤️',
        category: 'Pulzusterhelés',
        title: `${redZoneHero.name} töltötte a legtöbb időt a vörös zónában`,
        detail: `A játékidő ${redZoneHero.highHrPercent.toFixed(0)}%-ában 160+ BPM felett dolgozott (max: ${redZoneHero.maxHeartRate} bpm, átlag: ${redZoneHero.avgHeartRate} bpm).`
      });
    }

    // 6. First Half vs Second Half Pace Trend (only when game >= 90s)
    if (durationSeconds >= 90) {
      const midSec = durationSeconds / 2;
      let h1Sum = 0;
      let h1Cnt = 0;
      let h2Sum = 0;
      let h2Cnt = 0;
      for (const p of players) {
        for (const s of p.timeSamples) {
          if (!s.hasLocationData) continue;
          if (s.timestampSeconds < midSec) {
            h1Sum += s.speedKmh;
            h1Cnt++;
          } else {
            h2Sum += s.speedKmh;
            h2Cnt++;
          }
        }
      }
      if (h1Cnt >= 10 && h2Cnt >= 10) {
        const h1Avg = h1Sum / h1Cnt;
        const h2Avg = h2Sum / h2Cnt;
        if (h1Avg > 0.5) {
          const deltaPct = Math.round(((h2Avg - h1Avg) / h1Avg) * 100);
          insights.push({
            id: 'half-trend',
            icon: deltaPct >= 0 ? '📈' : '📉',
            category: 'Tempó trend',
            title:
              deltaPct >= 5
                ? `Erősebb hajrá (+${deltaPct}% a 2. félidőben)`
                : deltaPct <= -5
                  ? `Fáradás a hajrára (${deltaPct}% a 2. félidőben)`
                  : 'Kiegyensúlyozott tempó végig a meccsen',
            detail: `1. félidő átlagsebessége: ${h1Avg.toFixed(1)} km/h • 2. félidő átlagsebessége: ${h2Avg.toFixed(1)} km/h.`
          });
        }
      }
    }

    // 7. Goalkeeper Activity Spotlight
    const keepers = players.filter((p) => p.role === 'GK' && p.hasRecordedLocationData);
    if (keepers.length > 0) {
      const topGk = keepers.sort((a, b) => b.distanceMeters - a.distanceMeters)[0];
      insights.push({
        id: 'gk-spotlight',
        icon: '🧤',
        category: 'Kapus aktivitás',
        title: `${topGk.name} aktívan segítette a védelmet`,
        detail: `${Math.round(topGk.distanceMeters)} m-t mozgott a kapu előtt, ${topGk.maxSpeedKmh.toFixed(1)} km/h csúcssebességgel és ${topGk.sprintCount} gyors kimozdulással.`
      });
    }

    return insights.slice(0, 6);
  }
}

export const gameAnalytics = new GameAnalyticsEngine();
