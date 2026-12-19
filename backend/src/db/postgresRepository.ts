import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import type {
  BackendRepository,
  DriverRecord,
  OtpChannel,
  OtpPurpose,
  PaidSubscriptionTier,
  PaymentTransaction,
  RideSyncItem,
  SubscriptionPlan
} from "../types.js";
import { createPgPoolExecutor, type SqlExecutor } from "./sqlExecutor.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

function loadMigrationSql(): string {
  const candidates = [
    path.resolve(__dirname, "../../migrations/001_init.sql"),
    path.resolve(process.cwd(), "migrations/001_init.sql")
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      return fs.readFileSync(candidate, "utf8");
    }
  }
  throw new Error("Database migration file migrations/001_init.sql not found");
}

export class PostgresRepository implements BackendRepository {
  private executor: SqlExecutor;
  readonly backendEngineName: string;

  constructor(databaseUrlOrExecutor: string | SqlExecutor) {
    this.executor =
      typeof databaseUrlOrExecutor === "string"
        ? createPgPoolExecutor(databaseUrlOrExecutor)
        : databaseUrlOrExecutor;
    this.backendEngineName = this.executor.engineName;
  }

  async init(): Promise<void> {
    await this.executor.query("SELECT 1");
    const migrationSql = loadMigrationSql();
    await this.executor.execSchema(migrationSql);
  }

  async close(): Promise<void> {
    await this.executor.close();
  }

  async saveOtpChallenge(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    expiresAtMillis: number
  ): Promise<void> {
    await this.executor.query(
      `INSERT INTO otp_challenges (target, channel, purpose, code_hash, expires_at)
       VALUES ($1, $2, $3, $4, to_timestamp($5 / 1000.0))`,
      [target.trim().toLowerCase(), channel, purpose, codeHash, expiresAtMillis]
    );
  }

  async verifyAndConsumeOtp(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    nowMillis: number
  ): Promise<boolean> {
    const result = await this.executor.query(
      `UPDATE otp_challenges
       SET consumed = TRUE
       WHERE id = (
         SELECT id FROM otp_challenges
         WHERE target = $1
           AND channel = $2
           AND purpose = $3
           AND code_hash = $4
           AND consumed = FALSE
           AND expires_at > to_timestamp($5 / 1000.0)
         ORDER BY created_at DESC
         LIMIT 1
       )
       RETURNING id`,
      [target.trim().toLowerCase(), channel, purpose, codeHash, nowMillis]
    );
    return result.rows.length > 0;
  }

  async findDriverByPhone(phoneNumber: string): Promise<DriverRecord | null> {
    const res = await this.executor.query(
      `SELECT * FROM drivers WHERE phone_number = $1 LIMIT 1`,
      [phoneNumber.trim()]
    );
    return res.rows[0] ? mapDriverRow(res.rows[0]) : null;
  }

  async findDriverByGmail(gmail: string): Promise<DriverRecord | null> {
    const res = await this.executor.query(
      `SELECT * FROM drivers WHERE LOWER(linked_gmail) = LOWER($1) LIMIT 1`,
      [gmail.trim()]
    );
    return res.rows[0] ? mapDriverRow(res.rows[0]) : null;
  }

  async findDriverById(driverId: string): Promise<DriverRecord | null> {
    const res = await this.executor.query(
      `SELECT * FROM drivers WHERE id = $1 LIMIT 1`,
      [driverId]
    );
    return res.rows[0] ? mapDriverRow(res.rows[0]) : null;
  }

  async createDriverWithPhone(
    phoneNumber: string,
    language: "en" | "hi" | "mr"
  ): Promise<DriverRecord> {
    const res = await this.executor.query(
      `INSERT INTO drivers (phone_number, preferred_language)
       VALUES ($1, $2)
       ON CONFLICT (phone_number) DO UPDATE SET updated_at = NOW()
       RETURNING *`,
      [phoneNumber.trim(), language]
    );
    return mapDriverRow(res.rows[0]);
  }

  async linkGmailToDriver(driverId: string, gmail: string): Promise<DriverRecord> {
    const res = await this.executor.query(
      `UPDATE drivers
       SET linked_gmail = $2, updated_at = NOW()
       WHERE id = $1
       RETURNING *`,
      [driverId, gmail.trim().toLowerCase()]
    );
    return mapDriverRow(res.rows[0]);
  }

  async updateDriverProfile(
    driverId: string,
    fullName: string,
    stateName: string,
    cityName: string,
    workingCategories: string[],
    preferredLanguage: "en" | "hi" | "mr"
  ): Promise<DriverRecord> {
    const res = await this.executor.query(
      `UPDATE drivers
       SET full_name = $2,
           state_name = $3,
           city_name = $4,
           working_categories = $5,
           preferred_language = $6,
           updated_at = NOW()
       WHERE id = $1
       RETURNING *`,
      [driverId, fullName.trim(), stateName.trim(), cityName.trim(), workingCategories, preferredLanguage]
    );
    return mapDriverRow(res.rows[0]);
  }

  async updateDriverPhone(driverId: string, newPhone: string): Promise<DriverRecord> {
    const res = await this.executor.query(
      `UPDATE drivers SET phone_number = $2, updated_at = NOW() WHERE id = $1 RETURNING *`,
      [driverId, newPhone.trim()]
    );
    return mapDriverRow(res.rows[0]);
  }

  async updateDriverGmail(driverId: string, newGmail: string): Promise<DriverRecord> {
    const res = await this.executor.query(
      `UPDATE drivers SET linked_gmail = $2, updated_at = NOW() WHERE id = $1 RETURNING *`,
      [driverId, newGmail.trim().toLowerCase()]
    );
    return mapDriverRow(res.rows[0]);
  }

  async upsertAdminDriver(params: {
    phoneNumber: string;
    preferredLanguage: "en" | "hi" | "mr";
    validUntilMillis: number;
  }): Promise<DriverRecord> {
    const phone = params.phoneNumber.trim();
    const res = await this.executor.query(
      `INSERT INTO drivers (
         phone_number,
         linked_gmail,
         full_name,
         state_name,
         city_name,
         working_categories,
         preferred_language,
         subscription_tier,
         subscription_valid_until
       )
       VALUES ($1, 'admin@ridepilot.local', 'RidePilot Admin', 'Maharashtra', 'Thane', ARRAY['AUTO','CAB'], $2, 'MONTHLY', to_timestamp($3 / 1000.0))
       ON CONFLICT (phone_number) DO UPDATE SET
         linked_gmail = COALESCE(NULLIF(drivers.linked_gmail, ''), 'admin@ridepilot.local'),
         full_name = COALESCE(NULLIF(drivers.full_name, ''), 'RidePilot Admin'),
         state_name = COALESCE(NULLIF(drivers.state_name, ''), 'Maharashtra'),
         city_name = COALESCE(NULLIF(drivers.city_name, ''), 'Thane'),
         working_categories = CASE
           WHEN COALESCE(array_length(drivers.working_categories, 1), 0) = 0 THEN ARRAY['AUTO','CAB']
           ELSE drivers.working_categories
         END,
         subscription_tier = 'MONTHLY',
         subscription_valid_until = GREATEST(COALESCE(drivers.subscription_valid_until, to_timestamp(0)), to_timestamp($3 / 1000.0)),
         updated_at = NOW()
       RETURNING *`,
      [phone, params.preferredLanguage, params.validUntilMillis]
    );
    return mapDriverRow(res.rows[0]);
  }

  async getSubscriptionPlans(): Promise<SubscriptionPlan[]> {
    const res = await this.executor.query(
      `SELECT tier, title, duration_hours, price_rupees
       FROM subscription_plans
       WHERE active = TRUE
       ORDER BY price_rupees ASC`
    );
    return res.rows.map((r) => ({
      tier: r.tier as PaidSubscriptionTier,
      title: String(r.title),
      durationHours: Number(r.duration_hours),
      priceRupees: Number(r.price_rupees)
    }));
  }

  async createPaymentOrder(
    driverId: string,
    orderId: string,
    tier: PaidSubscriptionTier,
    amountRupees: number,
    upiAppPackage: string,
    gatewayProvider: string = "UPI_INTENT",
    gatewayOrderId: string | null = null
  ): Promise<PaymentTransaction> {
    const res = await this.executor.query(
      `INSERT INTO payment_transactions (
         driver_id, order_id, tier, amount_rupees, upi_app_package,
         gateway_provider, gateway_order_id, status
       )
       VALUES ($1, $2, $3, $4, $5, $6, $7, 'INITIATED')
       RETURNING *`,
      [driverId, orderId, tier, amountRupees, upiAppPackage, gatewayProvider, gatewayOrderId]
    );
    return mapPaymentRow(res.rows[0]);
  }

  async findPaymentByOrderId(orderId: string): Promise<PaymentTransaction | null> {
    const res = await this.executor.query(
      `SELECT * FROM payment_transactions WHERE order_id = $1 LIMIT 1`,
      [orderId]
    );
    return res.rows[0] ? mapPaymentRow(res.rows[0]) : null;
  }

  async findPaymentByGatewayReferenceId(refId: string): Promise<PaymentTransaction | null> {
    const res = await this.executor.query(
      `SELECT * FROM payment_transactions WHERE gateway_reference_id = $1 AND status = 'VERIFIED' LIMIT 1`,
      [refId.trim()]
    );
    return res.rows[0] ? mapPaymentRow(res.rows[0]) : null;
  }

  async listPaymentsByDriver(driverId: string): Promise<PaymentTransaction[]> {
    const res = await this.executor.query(
      `SELECT * FROM payment_transactions WHERE driver_id = $1 ORDER BY created_at DESC LIMIT 25`,
      [driverId]
    );
    return res.rows.map(mapPaymentRow);
  }

  async markPaymentFailed(
    orderId: string,
    gatewayReferenceId: string | null = null
  ): Promise<PaymentTransaction | null> {
    const res = await this.executor.query(
      `UPDATE payment_transactions
       SET status = 'FAILED',
           gateway_reference_id = COALESCE($2, gateway_reference_id),
           updated_at = NOW()
       WHERE order_id = $1 AND status <> 'VERIFIED'
       RETURNING *`,
      [orderId, gatewayReferenceId]
    );
    return res.rows[0] ? mapPaymentRow(res.rows[0]) : null;
  }

  async markPaymentVerifiedAndActivateSubscription(
    orderId: string,
    gatewayReferenceId: string,
    durationHours: number,
    nowMillis: number
  ): Promise<{ transaction: PaymentTransaction; driver: DriverRecord }> {
    return await this.executor.withTransaction(async (client) => {
      const txRes = await client.query(
        `UPDATE payment_transactions
         SET status = 'VERIFIED',
             webhook_verified = TRUE,
             gateway_reference_id = $2,
             updated_at = NOW()
         WHERE order_id = $1
         RETURNING *`,
        [orderId, gatewayReferenceId]
      );
      const txRow = txRes.rows[0];
      const driverRes = await client.query(`SELECT * FROM drivers WHERE id = $1 FOR UPDATE`, [
        txRow.driver_id
      ]);
      const currentExpiry = driverRes.rows[0]?.subscription_valid_until
        ? new Date(driverRes.rows[0].subscription_valid_until).getTime()
        : 0;
      const baseTime = Math.max(nowMillis, currentExpiry);
      const newExpiry = baseTime + durationHours * 60 * 60 * 1000;

      const updatedDriver = await client.query(
        `UPDATE drivers
         SET subscription_tier = $2,
             subscription_valid_until = to_timestamp($3 / 1000.0),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [txRow.driver_id, txRow.tier, newExpiry]
      );
      return {
        transaction: mapPaymentRow(txRow),
        driver: mapDriverRow(updatedDriver.rows[0])
      };
    });
  }

  async upsertRides(driverId: string, rides: RideSyncItem[]): Promise<number> {
    let count = 0;
    for (const r of rides) {
      await this.executor.query(
        `INSERT INTO rides (
           driver_id, local_id, platform, service_category, fare_rupees, distance_km,
           pickup_distance_km, duration_minutes, status, pickup_area, drop_area, notes,
           source, verified_capture, occurred_at
         )
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, to_timestamp($15 / 1000.0))
         ON CONFLICT (driver_id, local_id, occurred_at) DO UPDATE SET status = EXCLUDED.status`,
        [
          driverId,
          r.localId,
          r.platform,
          r.serviceCategory,
          r.fareRupees,
          r.distanceKm,
          r.pickupDistanceKm,
          r.durationMinutes,
          r.status,
          r.pickupArea,
          r.dropArea,
          r.notes,
          r.source,
          r.verifiedCapture,
          r.createdAtMillis
        ]
      );
      count++;
    }
    return count;
  }
}

function mapDriverRow(row: Record<string, any>): DriverRecord {
  return {
    id: String(row.id),
    phoneNumber: String(row.phone_number),
    linkedGmail: row.linked_gmail ? String(row.linked_gmail) : null,
    fullName: String(row.full_name ?? ""),
    stateName: String(row.state_name ?? ""),
    cityName: String(row.city_name ?? ""),
    workingCategories: Array.isArray(row.working_categories)
      ? row.working_categories.map(String)
      : [],
    preferredLanguage: (row.preferred_language as "en" | "hi" | "mr") ?? "en",
    subscriptionTier: row.subscription_tier ?? "NONE",
    subscriptionValidUntilMillis: row.subscription_valid_until
      ? new Date(row.subscription_valid_until).getTime()
      : null,
    createdAtMillis: new Date(row.created_at).getTime(),
    updatedAtMillis: new Date(row.updated_at).getTime()
  };
}

function mapPaymentRow(row: Record<string, any>): PaymentTransaction {
  return {
    orderId: String(row.order_id),
    driverId: String(row.driver_id),
    tier: row.tier as PaidSubscriptionTier,
    amountRupees: Number(row.amount_rupees),
    upiAppPackage: String(row.upi_app_package ?? ""),
    gatewayProvider: String(row.gateway_provider ?? "UPI_INTENT"),
    gatewayOrderId: row.gateway_order_id ? String(row.gateway_order_id) : null,
    gatewayReferenceId: row.gateway_reference_id ? String(row.gateway_reference_id) : null,
    status: row.status,
    webhookVerified: Boolean(row.webhook_verified),
    createdAtMillis: new Date(row.created_at).getTime(),
    updatedAtMillis: new Date(row.updated_at).getTime()
  };
}
