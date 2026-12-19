import "dotenv/config";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createRidePilotApp } from "./app.js";
import { PostgresRepository } from "./db/postgresRepository.js";
import { createPgPoolExecutor, createPgliteExecutor } from "./db/sqlExecutor.js";
import { activeGatewayProviderName } from "./payments/upiGateway.js";
const __dirname = path.dirname(fileURLToPath(import.meta.url));
async function main() {
    const port = Number(process.env.PORT ?? 4000);
    const databaseUrl = process.env.DATABASE_URL?.trim() ?? "";
    const dataDir = process.env.PGLITE_DATA_DIR?.trim() || path.resolve(__dirname, "../data/pgdata");
    const jwtSecret = process.env.JWT_SECRET?.trim() || "dev-only-ridepilot-secret-do-not-use-in-prod";
    const allowDevSimulation = process.env.ALLOW_DEV_SIMULATION !== "false";
    const adminPasskey = process.env.ADMIN_PASSKEY?.trim() || (allowDevSimulation ? "202600" : "");
    const executor = databaseUrl
        ? createPgPoolExecutor(databaseUrl)
        : createPgliteExecutor(dataDir);
    const repo = new PostgresRepository(executor);
    await repo.init();
    if (databaseUrl) {
        console.log("[RidePilot] Connected to external PostgreSQL & verified schema.");
    }
    else {
        console.log(`[RidePilot] Running persistent embedded PostgreSQL (PGlite) at ${dataDir}`);
    }
    const paymentConfig = {
        allowDevSimulation,
        merchantUpiVpa: process.env.MERCHANT_UPI_VPA?.trim() ?? "",
        merchantDisplayName: process.env.MERCHANT_DISPLAY_NAME?.trim() || "RidePilot India",
        merchantMcc: process.env.MERCHANT_MCC?.trim() ?? "",
        allowDirectUpiIntentProof: process.env.UPI_ALLOW_INTENT_PROOF === "true",
        cashfreeClientId: process.env.CASHFREE_CLIENT_ID?.trim() || undefined,
        cashfreeClientSecret: process.env.CASHFREE_CLIENT_SECRET?.trim() || undefined,
        cashfreeWebhookSecret: process.env.CASHFREE_WEBHOOK_SECRET?.trim() || undefined,
        cashfreeEnv: process.env.CASHFREE_ENV?.trim() === "production" ? "production" : "sandbox",
        razorpayKeyId: process.env.RAZORPAY_KEY_ID?.trim() || undefined,
        razorpayKeySecret: process.env.RAZORPAY_KEY_SECRET?.trim() || undefined,
        razorpayWebhookSecret: process.env.RAZORPAY_WEBHOOK_SECRET?.trim() || undefined
    };
    console.log(`[RidePilot] Active UPI payment mode: ${activeGatewayProviderName(paymentConfig)}`);
    const app = createRidePilotApp({
        repo,
        jwtSecret,
        paymentConfig,
        adminPasskey
    });
    const server = app.listen(port, "0.0.0.0", () => {
        console.log(`[RidePilot] API server listening on http://0.0.0.0:${port}`);
    });
    const shutdown = async () => {
        server.close();
        await repo.close?.();
        process.exit(0);
    };
    process.on("SIGINT", shutdown);
    process.on("SIGTERM", shutdown);
}
main().catch((err) => {
    console.error("Failed to start RidePilot backend:", err);
    process.exit(1);
});
