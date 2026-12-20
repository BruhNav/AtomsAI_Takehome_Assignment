import 'dotenv/config';
import { createApp } from './app.js';
import { openDatabase } from './database/connection.js';

const port = Number(process.env.PORT ?? 3000);
const databasePath = process.env.DATABASE_PATH ?? './data/call-center.db';

const db = openDatabase(databasePath);

const app = createApp(db);
app.listen(port, () => {
  console.log(`Call center backend listening on http://localhost:${port}`);
});
