import dns from 'dns';
import mongoose from 'mongoose';

const isDnsSrvError = (error: unknown): boolean => {
  if (!error || typeof error !== 'object') return false;
  const err = error as { syscall?: string; code?: string; message?: string };
  return (
    err.syscall === 'querySrv' ||
    err.code === 'ECONNREFUSED' ||
    err.code === 'ESERVFAIL' ||
    err.code === 'ETIMEOUT' ||
    (typeof err.message === 'string' && err.message.includes('querySrv'))
  );
};

export const connectDB = async (): Promise<void> => {
  const connStr = process.env.MONGODB_URI || 'mongodb://127.0.0.1:27017/live_player_coach';
  const connectOptions: mongoose.ConnectOptions = {
    serverSelectionTimeoutMS: 5000,
    family: 4
  };

  try {
    await mongoose.connect(connStr, connectOptions);
    console.log('MongoDB sikeresen csatlakoztatva.');
    return;
  } catch (error) {
    if (connStr.startsWith('mongodb+srv://') && isDnsSrvError(error)) {
      console.warn('Alapértelmezett DNS elutasította a MongoDB SRV lekérdezést (pl. mobil hotspot). Újrapróbálás Google/Cloudflare DNS-sel (8.8.8.8, 1.1.1.1)...');
      try {
        dns.setServers(['8.8.8.8', '1.1.1.1']);
        await mongoose.connect(connStr, connectOptions);
        console.log('MongoDB sikeresen csatlakoztatva (publikus DNS fallback-kel).');
        return;
      } catch (retryError) {
        console.error('MongoDB csatlakozasi hiba (DNS fallback után is):', retryError);
        return;
      }
    }
    console.error('MongoDB csatlakozasi hiba:', error);
  }
};
