import express, { Application, Request, Response } from 'express';
import dotenv from 'dotenv';
import cors from 'cors';
import os from 'os';
import path from 'path';
import { connectDB } from './config/db';
import sessionRoutes from './routes/sessionRoutes';

dotenv.config();

const app: Application = express();
const PORT = Number(process.env.PORT) || 3000;

app.use(cors());
app.use(express.json());

// Adatbazis csatlakozas
connectDB();

app.use('/api', sessionRoutes);

// Webes Coach felulet kiszolgalasa (Windows / Mac / Tablet bongeszohoz)
const coachPublicDir = path.resolve(__dirname, '../public/coach');
app.use('/coach', express.static(coachPublicDir));
app.get('/coach', (_req: Request, res: Response) => {
  res.sendFile(path.join(coachPublicDir, 'index.html'));
});

// Basic healthcheck route
app.get('/', (_req: Request, res: Response) => {
  res.json({
    status: 'OK',
    message: 'Live Player Coach Backend Running',
    coachWebUrl: `/coach`,
    timestamp: new Date().toISOString()
  });
});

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

app.listen(PORT, '0.0.0.0', () => {
  console.log(`Server listening on port ${PORT}`);
  console.log(`Web Coach (local): http://localhost:${PORT}/coach`);
  for (const ip of getLanAddresses()) {
    console.log(`Web Coach (Wi-Fi): http://${ip}:${PORT}/coach`);
    console.log(`Android App Backend URL: http://${ip}:${PORT}/`);
  }
});
