import cors from 'cors';
import express from 'express';
import callsRouter from './features/calls/calls.routes.js';

export function createApp(db) {
  const app = express();

  app.disable('x-powered-by');
  app.locals.db = db;
  app.use(cors());
  app.use(express.json({ limit: '1mb' }));
  app.use('/api/calls', callsRouter);

  app.get('/health', (_req, res) => {
    res.json({ ok: true });
  });

  return app;
}
