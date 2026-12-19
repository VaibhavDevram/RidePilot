import fs from "node:fs";
import path from "node:path";
import { Pool } from "pg";
import { PGlite } from "@electric-sql/pglite";
export function createPgPoolExecutor(databaseUrl) {
    const pool = new Pool({ connectionString: databaseUrl });
    return {
        engineName: "postgresql",
        async query(sql, params = []) {
            const res = await pool.query(sql, params);
            return { rows: res.rows, rowCount: res.rowCount };
        },
        async withTransaction(fn) {
            const client = await pool.connect();
            try {
                await client.query("BEGIN");
                const result = await fn({
                    query: async (sql, params = []) => {
                        const res = await client.query(sql, params);
                        return { rows: res.rows, rowCount: res.rowCount };
                    }
                });
                await client.query("COMMIT");
                return result;
            }
            catch (err) {
                await client.query("ROLLBACK");
                throw err;
            }
            finally {
                client.release();
            }
        },
        async execSchema(sql) {
            await pool.query(sql);
        },
        async close() {
            await pool.end();
        }
    };
}
export function createPgliteExecutor(dataDir) {
    if (dataDir !== "memory://") {
        fs.mkdirSync(path.resolve(dataDir), { recursive: true });
    }
    const db = new PGlite(dataDir);
    return {
        engineName: dataDir === "memory://" ? "pglite-memory" : "pglite-persistent",
        async query(sql, params = []) {
            const res = await db.query(sql, params);
            return {
                rows: res.rows,
                rowCount: res.affectedRows ?? res.rows.length
            };
        },
        async withTransaction(fn) {
            return await db.transaction(async (tx) => {
                return await fn({
                    query: async (sql, params = []) => {
                        const res = await tx.query(sql, params);
                        return {
                            rows: res.rows,
                            rowCount: res.affectedRows ?? res.rows.length
                        };
                    }
                });
            });
        },
        async execSchema(sql) {
            await db.exec(sql);
        },
        async close() {
            await db.close();
        }
    };
}
