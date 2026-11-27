import { Schema, model, Document, Types } from 'mongoose';

export interface ISessionEvent extends Document {
  sessionId: Types.ObjectId;
  eventType: string;
  eventData: Record<string, any>;
  timestamp: Date;
}

const SessionEventSchema = new Schema<ISessionEvent>({
  sessionId: { type: Schema.Types.ObjectId, ref: 'Session', required: true },
  eventType: { type: String, required: true },
  eventData: { type: Schema.Types.Mixed, default: {} },
  timestamp: { type: Date, default: Date.now }
});

export const SessionEvent = model<ISessionEvent>('SessionEvent', SessionEventSchema);
