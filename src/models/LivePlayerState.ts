import { Schema, model, Document, Types } from 'mongoose';

export interface ILivePlayerState extends Document {
  userId: Types.ObjectId;
  playerId: string;
  playerName?: string;
  jerseyNumber?: number;
  team?: string;
  role?: string;
  currentHeartRate?: number;
  currentSpeedKmh?: number;
  distanceMeters?: number;
  currentX?: number;
  currentY?: number;
  hasLocationData: boolean;
  latitude?: number;
  longitude?: number;
  currentBatteryLevel?: number;
  lastUpdated: Date;
  isOnline: boolean;
}

const LivePlayerStateSchema = new Schema<ILivePlayerState>({
  userId: { type: Schema.Types.ObjectId, ref: 'User', required: true, unique: true },
  playerId: { type: String, required: true, index: true },
  playerName: { type: String },
  jerseyNumber: { type: Number },
  team: { type: String },
  role: { type: String },
  currentHeartRate: { type: Number },
  currentSpeedKmh: { type: Number },
  distanceMeters: { type: Number },
  currentX: { type: Number, min: 0, max: 1 },
  currentY: { type: Number, min: 0, max: 1 },
  hasLocationData: { type: Boolean, default: false },
  latitude: { type: Number, min: -90, max: 90 },
  longitude: { type: Number, min: -180, max: 180 },
  currentBatteryLevel: { type: Number },
  lastUpdated: { type: Date, default: Date.now },
  isOnline: { type: Boolean, default: true }
});

export const LivePlayerState = model<ILivePlayerState>('LivePlayerState', LivePlayerStateSchema);
