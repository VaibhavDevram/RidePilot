import fs from "node:fs";
import path from "node:path";
import { Pool } from "pg";
import { PGlite } from "@electric-sql/pglite";

export interface SqlQueryResult<T = Record<string, any>> {
  rows: T[];
  rowCount?: number | null;
}

export interface SqlClient {
  query<T = Record<string, any>>(sql: string, params?: any[]): Promise<SqlQueryResult<T>>;
}

export interface SqlExecutor extends SqlClient {
  readonly engineName: string;
  withTransaction<T>(fn: (client: SqlClient) => Promise<T>): Promise<T>;
  execSchema(sql: string): Promise<void>;
  close(): Promise<void>;
}

export function createPgPoolExecutor(databaseUrl: string): SqlExecutor {
  const pool = new Pool({ connectionString: databaseUrl });

  return {
    engineName: "postgresql",
    async query<T = Record<string, any>>(sql: string, params: any[] = []): Promise<SqlQueryResult<T>> {
      const res = await pool.query(sql, params);
      return { rows: res.rows as T[], rowCount: res.rowCount };
    },
    async withTransaction<T>(fn: (client: SqlClient) => Promise<T>): Promise<T> {
      const client = await pool.connect();
      try {
        await client.query("BEGIN");
        const result = await fn({
          query: async <R = Record<string, any>>(sql: string, params: any[] = []) => {
            const res = await client.query(sql, params);
            return { rows: res.rows as R[], rowCount: res.rowCount };
          }
        });
        await client.query("COMMIT");
        return result;
      } catch (err) {
        await client.query("ROLLBACK");
        throw err;
      } finally {
        client.release();
      }
    },
    async execSchema(sql: string): Promise<void> {
      await pool.query(sql);
    },
    async close(): Promise<void> {
      await pool.end();
    }
  };
}

export function createPgliteExecutor(dataDir: string): SqlExecutor {
  if (dataDir !== "memory://") {
    fs.mkdirSync(path.resolve(dataDir), { recursive: true });
  }
  const db = new PGlite(dataDir);

  return {
    engineName: dataDir === "memory://" ? "pglite-memory" : "pglite-persistent",
    async query<T = Record<string, any>>(sql: string, params: any[] = []): Promise<SqlQueryResult<T>> {
      const res = await db.query<T>(sql, params);
      return {
        rows: res.rows,
        rowCount: res.affectedRows ?? res.rows.length
      };
    },
    async withTransaction<T>(fn: (client: SqlClient) => Promise<T>): Promise<T> {
      return await db.transaction(async (tx) => {
        return await fn({
          query: async <R = Record<string, any>>(sql: string, params: any[] = []) => {
            const res = await tx.query<R>(sql, params);
            return {
              rows: res.rows,
              rowCount: res.affectedRows ?? res.rows.length
            };
          }
        });
      });
    },
    async execSchema(sql: string): Promise<void> {
      await db.exec(sql);
    },
    async close(): Promise<void> {
      await db.close();
    }
  };
}
