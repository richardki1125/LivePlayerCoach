import { Schema, model, Document, Types } from 'mongoose';

export interface ISession extends Document {
  userId: Types.ObjectId;
  startTime: Date;
  endTime?: Date;
  deviceType: string;
  status: 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
}

const SessionSchema = new Schema<ISession>({
  userId: { type: Schema.Types.ObjectId, ref: 'User', required: true },
  startTime: { type: Date, default: Date.now },
  endTime: { type: Date },
  deviceType: { type: String, required: true },
  status: { type: String, enum: ['ACTIVE', 'COMPLETED', 'CANCELLED'], default: 'ACTIVE' }
});

export const Session = model<ISession>('Session', SessionSchema);
