import crypto from "node:crypto";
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

interface StoredOtp {
  target: string;
  channel: OtpChannel;
  purpose: OtpPurpose;
  codeHash: string;
  expiresAtMillis: number;
  consumed: boolean;
}

const DEFAULT_PLANS: SubscriptionPlan[] = [
  { tier: "PASS_24H", title: "24 Hours Pass", durationHours: 24, priceRupees: 29 },
  { tier: "WEEKLY", title: "Weekly Pass (7 Days)", durationHours: 168, priceRupees: 99 },
  { tier: "MONTHLY", title: "Monthly Pass (30 Days)", durationHours: 720, priceRupees: 299 }
];

/**
 * In-memory repository used only for automated unit tests or local dev when DATABASE_URL is unset.
 */
export class DevMemoryRepository implements BackendRepository {
  readonly backendEngineName = "memory-test";
  private drivers = new Map<string, DriverRecord>();
  private otps: StoredOtp[] = [];
  private payments = new Map<string, PaymentTransaction>();
  private ridesByDriver = new Map<string, RideSyncItem[]>();

  async init(): Promise<void> {}

  async saveOtpChallenge(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    expiresAtMillis: number
  ): Promise<void> {
    this.otps.push({
      target: target.trim().toLowerCase(),
      channel,
      purpose,
      codeHash,
      expiresAtMillis,
      consumed: false
    });
  }

  async verifyAndConsumeOtp(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    nowMillis: number
  ): Promise<boolean> {
    const cleanTarget = target.trim().toLowerCase();
    for (let i = this.otps.length - 1; i >= 0; i--) {
      const item = this.otps[i];
      if (
        item.target === cleanTarget &&
        item.channel === channel &&
        item.purpose === purpose &&
        item.codeHash === codeHash &&
        !item.consumed &&
        item.expiresAtMillis > nowMillis
      ) {
        item.consumed = true;
        return true;
      }
    }
    return false;
  }

  async findDriverByPhone(phoneNumber: string): Promise<DriverRecord | null> {
    const clean = phoneNumber.trim();
    for (const d of this.drivers.values()) {
      if (d.phoneNumber === clean) return { ...d };
    }
    return null;
  }

  async findDriverByGmail(gmail: string): Promise<DriverRecord | null> {
    const clean = gmail.trim().toLowerCase();
    for (const d of this.drivers.values()) {
      if (d.linkedGmail?.toLowerCase() === clean) return { ...d };
    }
    return null;
  }

  async findDriverById(driverId: string): Promise<DriverRecord | null> {
    const found = this.drivers.get(driverId);
    return found ? { ...found } : null;
  }

  async createDriverWithPhone(
    phoneNumber: string,
    language: "en" | "hi" | "mr"
  ): Promise<DriverRecord> {
    const existing = await this.findDriverByPhone(phoneNumber);
    if (existing) return existing;
    const now = Date.now();
    const record: DriverRecord = {
      id: crypto.randomUUID(),
      phoneNumber: phoneNumber.trim(),
      linkedGmail: null,
      fullName: "",
      stateName: "",
      cityName: "",
      workingCategories: [],
      preferredLanguage: language,
      subscriptionTier: "NONE",
      subscriptionValidUntilMillis: null,
      createdAtMillis: now,
      updatedAtMillis: now
    };
    this.drivers.set(record.id, record);
    return { ...record };
  }

  async linkGmailToDriver(driverId: string, gmail: string): Promise<DriverRecord> {
    const driver = this.drivers.get(driverId);
    if (!driver) throw new Error("Driver not found");
    const updated: DriverRecord = {
      ...driver,
      linkedGmail: gmail.trim().toLowerCase(),
      updatedAtMillis: Date.now()
    };
    this.drivers.set(driverId, updated);
    return { ...updated };
  }

  async updateDriverProfile(
    driverId: string,
    fullName: string,
    stateName: string,
    cityName: string,
    workingCategories: string[],
    preferredLanguage: "en" | "hi" | "mr"
  ): Promise<DriverRecord> {
    const driver = this.drivers.get(driverId);
    if (!driver) throw new Error("Driver not found");
    const updated: DriverRecord = {
      ...driver,
      fullName: fullName.trim(),
      stateName: stateName.trim(),
      cityName: cityName.trim(),
      workingCategories: [...workingCategories],
      preferredLanguage,
      updatedAtMillis: Date.now()
    };
    this.drivers.set(driverId, updated);
    return { ...updated };
  }

  async updateDriverPhone(driverId: string, newPhone: string): Promise<DriverRecord> {
    const driver = this.drivers.get(driverId);
    if (!driver) throw new Error("Driver not found");
    const updated: DriverRecord = {
      ...driver,
      phoneNumber: newPhone.trim(),
      updatedAtMillis: Date.now()
    };
    this.drivers.set(driverId, updated);
    return { ...updated };
  }

  async updateDriverGmail(driverId: string, newGmail: string): Promise<DriverRecord> {
    const driver = this.drivers.get(driverId);
    if (!driver) throw new Error("Driver not found");
    const updated: DriverRecord = {
      ...driver,
      linkedGmail: newGmail.trim().toLowerCase(),
      updatedAtMillis: Date.now()
    };
    this.drivers.set(driverId, updated);
    return { ...updated };
  }

  async upsertAdminDriver(params: {
    phoneNumber: string;
    preferredLanguage: "en" | "hi" | "mr";
    validUntilMillis: number;
  }): Promise<DriverRecord> {
    const phone = params.phoneNumber.trim();
    const existing = await this.findDriverByPhone(phone);
    const now = Date.now();
    if (existing) {
      const updated: DriverRecord = {
        ...existing,
        fullName: existing.fullName || "RidePilot Admin",
        stateName: existing.stateName || "Maharashtra",
        cityName: existing.cityName || "Thane",
        workingCategories:
          existing.workingCategories.length > 0 ? existing.workingCategories : ["AUTO", "CAB"],
        linkedGmail: existing.linkedGmail || "admin@ridepilot.local",
        subscriptionTier: "MONTHLY",
        subscriptionValidUntilMillis: Math.max(
          existing.subscriptionValidUntilMillis ?? 0,
          params.validUntilMillis
        ),
        updatedAtMillis: now
      };
      this.drivers.set(updated.id, updated);
      return { ...updated };
    }
    const created: DriverRecord = {
      id: crypto.randomUUID(),
      phoneNumber: phone,
      linkedGmail: "admin@ridepilot.local",
      fullName: "RidePilot Admin",
      stateName: "Maharashtra",
      cityName: "Thane",
      workingCategories: ["AUTO", "CAB"],
      preferredLanguage: params.preferredLanguage,
      subscriptionTier: "MONTHLY",
      subscriptionValidUntilMillis: params.validUntilMillis,
      createdAtMillis: now,
      updatedAtMillis: now
    };
    this.drivers.set(created.id, created);
    return { ...created };
  }

  async getSubscriptionPlans(): Promise<SubscriptionPlan[]> {
    return DEFAULT_PLANS;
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
    const now = Date.now();
    const tx: PaymentTransaction = {
      orderId,
      driverId,
      tier,
      amountRupees,
      upiAppPackage,
      gatewayProvider,
      gatewayOrderId,
      gatewayReferenceId: null,
      status: "INITIATED",
      webhookVerified: false,
      createdAtMillis: now,
      updatedAtMillis: now
    };
    this.payments.set(orderId, tx);
    return { ...tx };
  }

  async findPaymentByOrderId(orderId: string): Promise<PaymentTransaction | null> {
    const tx = this.payments.get(orderId);
    return tx ? { ...tx } : null;
  }

  async findPaymentByGatewayReferenceId(refId: string): Promise<PaymentTransaction | null> {
    const clean = refId.trim();
    for (const p of this.payments.values()) {
      if (p.status === "VERIFIED" && p.gatewayReferenceId === clean) {
        return { ...p };
      }
    }
    return null;
  }

  async listPaymentsByDriver(driverId: string): Promise<PaymentTransaction[]> {
    return Array.from(this.payments.values())
      .filter((p) => p.driverId === driverId)
      .sort((a, b) => b.createdAtMillis - a.createdAtMillis)
      .map((p) => ({ ...p }));
  }

  async markPaymentFailed(
    orderId: string,
    gatewayReferenceId: string | null = null
  ): Promise<PaymentTransaction | null> {
    const tx = this.payments.get(orderId);
    if (!tx || tx.status === "VERIFIED") return null;
    const updated: PaymentTransaction = {
      ...tx,
      status: "FAILED",
      gatewayReferenceId: gatewayReferenceId ?? tx.gatewayReferenceId,
      updatedAtMillis: Date.now()
    };
    this.payments.set(orderId, updated);
    return { ...updated };
  }

  async markPaymentVerifiedAndActivateSubscription(
    orderId: string,
    gatewayReferenceId: string,
    durationHours: number,
    nowMillis: number
  ): Promise<{ transaction: PaymentTransaction; driver: DriverRecord }> {
    const tx = this.payments.get(orderId);
    if (!tx) throw new Error("Order not found");
    const driver = this.drivers.get(tx.driverId);
    if (!driver) throw new Error("Driver not found");

    const updatedTx: PaymentTransaction = {
      ...tx,
      status: "VERIFIED",
      webhookVerified: true,
      gatewayReferenceId,
      updatedAtMillis: nowMillis
    };
    this.payments.set(orderId, updatedTx);

    const baseTime = Math.max(nowMillis, driver.subscriptionValidUntilMillis ?? 0);
    const updatedDriver: DriverRecord = {
      ...driver,
      subscriptionTier: tx.tier,
      subscriptionValidUntilMillis: baseTime + durationHours * 60 * 60 * 1000,
      updatedAtMillis: nowMillis
    };
    this.drivers.set(driver.id, updatedDriver);

    return {
      transaction: { ...updatedTx },
      driver: { ...updatedDriver }
    };
  }

  async upsertRides(driverId: string, rides: RideSyncItem[]): Promise<number> {
    const list = this.ridesByDriver.get(driverId) ?? [];
    list.push(...rides);
    this.ridesByDriver.set(driverId, list);
    return rides.length;
  }
}
