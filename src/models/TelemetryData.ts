import { Schema, model, Document, Types } from 'mongoose';

export interface ITelemetryData extends Document {
  sessionId: Types.ObjectId;
  userId?: Types.ObjectId;
  playerName?: string;
  jerseyNumber?: number;
  timestamp: Date;
  heartRate?: number;
  speedKmh?: number;
  steps?: number;
  caloriesBurned?: number;
  batteryLevel?: number;
  latitude?: number;
  longitude?: number;
}

const TelemetryDataSchema = new Schema<ITelemetryData>({
  sessionId: { type: Schema.Types.ObjectId, ref: 'Session', required: true },
  userId: { type: Schema.Types.ObjectId, ref: 'User' },
  playerName: { type: String },
  jerseyNumber: { type: Number },
  timestamp: { type: Date, required: true },
  heartRate: { type: Number },
  speedKmh: { type: Number },
  steps: { type: Number },
  caloriesBurned: { type: Number },
  batteryLevel: { type: Number },
  latitude: { type: Number },
  longitude: { type: Number }
});

export const TelemetryData = model<ITelemetryData>('TelemetryData', TelemetryDataSchema);
