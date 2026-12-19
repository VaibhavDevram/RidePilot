import crypto from "node:crypto";
const DEFAULT_PLANS = [
    { tier: "PASS_24H", title: "24 Hours Pass", durationHours: 24, priceRupees: 29 },
    { tier: "WEEKLY", title: "Weekly Pass (7 Days)", durationHours: 168, priceRupees: 99 },
    { tier: "MONTHLY", title: "Monthly Pass (30 Days)", durationHours: 720, priceRupees: 299 }
];
/**
 * In-memory repository used only for automated unit tests or local dev when DATABASE_URL is unset.
 */
export class DevMemoryRepository {
    backendEngineName = "memory-test";
    drivers = new Map();
    otps = [];
    payments = new Map();
    ridesByDriver = new Map();
    async init() { }
    async saveOtpChallenge(target, channel, purpose, codeHash, expiresAtMillis) {
        this.otps.push({
            target: target.trim().toLowerCase(),
            channel,
            purpose,
            codeHash,
            expiresAtMillis,
            consumed: false
        });
    }
    async verifyAndConsumeOtp(target, channel, purpose, codeHash, nowMillis) {
        const cleanTarget = target.trim().toLowerCase();
        for (let i = this.otps.length - 1; i >= 0; i--) {
            const item = this.otps[i];
            if (item.target === cleanTarget &&
                item.channel === channel &&
                item.purpose === purpose &&
                item.codeHash === codeHash &&
                !item.consumed &&
                item.expiresAtMillis > nowMillis) {
                item.consumed = true;
                return true;
            }
        }
        return false;
    }
    async findDriverByPhone(phoneNumber) {
        const clean = phoneNumber.trim();
        for (const d of this.drivers.values()) {
            if (d.phoneNumber === clean)
                return { ...d };
        }
        return null;
    }
    async findDriverByGmail(gmail) {
        const clean = gmail.trim().toLowerCase();
        for (const d of this.drivers.values()) {
            if (d.linkedGmail?.toLowerCase() === clean)
                return { ...d };
        }
        return null;
    }
    async findDriverById(driverId) {
        const found = this.drivers.get(driverId);
        return found ? { ...found } : null;
    }
    async createDriverWithPhone(phoneNumber, language) {
        const existing = await this.findDriverByPhone(phoneNumber);
        if (existing)
            return existing;
        const now = Date.now();
        const record = {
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
    async linkGmailToDriver(driverId, gmail) {
        const driver = this.drivers.get(driverId);
        if (!driver)
            throw new Error("Driver not found");
        const updated = {
            ...driver,
            linkedGmail: gmail.trim().toLowerCase(),
            updatedAtMillis: Date.now()
        };
        this.drivers.set(driverId, updated);
        return { ...updated };
    }
    async updateDriverProfile(driverId, fullName, stateName, cityName, workingCategories, preferredLanguage) {
        const driver = this.drivers.get(driverId);
        if (!driver)
            throw new Error("Driver not found");
        const updated = {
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
    async updateDriverPhone(driverId, newPhone) {
        const driver = this.drivers.get(driverId);
        if (!driver)
            throw new Error("Driver not found");
        const updated = {
            ...driver,
            phoneNumber: newPhone.trim(),
            updatedAtMillis: Date.now()
        };
        this.drivers.set(driverId, updated);
        return { ...updated };
    }
    async updateDriverGmail(driverId, newGmail) {
        const driver = this.drivers.get(driverId);
        if (!driver)
            throw new Error("Driver not found");
        const updated = {
            ...driver,
            linkedGmail: newGmail.trim().toLowerCase(),
            updatedAtMillis: Date.now()
        };
        this.drivers.set(driverId, updated);
        return { ...updated };
    }
    async upsertAdminDriver(params) {
        const phone = params.phoneNumber.trim();
        const existing = await this.findDriverByPhone(phone);
        const now = Date.now();
        if (existing) {
            const updated = {
                ...existing,
                fullName: existing.fullName || "RidePilot Admin",
                stateName: existing.stateName || "Maharashtra",
                cityName: existing.cityName || "Thane",
                workingCategories: existing.workingCategories.length > 0 ? existing.workingCategories : ["AUTO", "CAB"],
                linkedGmail: existing.linkedGmail || "admin@ridepilot.local",
                subscriptionTier: "MONTHLY",
                subscriptionValidUntilMillis: Math.max(existing.subscriptionValidUntilMillis ?? 0, params.validUntilMillis),
                updatedAtMillis: now
            };
            this.drivers.set(updated.id, updated);
            return { ...updated };
        }
        const created = {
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
    async getSubscriptionPlans() {
        return DEFAULT_PLANS;
    }
    async createPaymentOrder(driverId, orderId, tier, amountRupees, upiAppPackage, gatewayProvider = "UPI_INTENT", gatewayOrderId = null) {
        const now = Date.now();
        const tx = {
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
    async findPaymentByOrderId(orderId) {
        const tx = this.payments.get(orderId);
        return tx ? { ...tx } : null;
    }
    async findPaymentByGatewayReferenceId(refId) {
        const clean = refId.trim();
        for (const p of this.payments.values()) {
            if (p.status === "VERIFIED" && p.gatewayReferenceId === clean) {
                return { ...p };
            }
        }
        return null;
    }
    async listPaymentsByDriver(driverId) {
        return Array.from(this.payments.values())
            .filter((p) => p.driverId === driverId)
            .sort((a, b) => b.createdAtMillis - a.createdAtMillis)
            .map((p) => ({ ...p }));
    }
    async markPaymentFailed(orderId, gatewayReferenceId = null) {
        const tx = this.payments.get(orderId);
        if (!tx || tx.status === "VERIFIED")
            return null;
        const updated = {
            ...tx,
            status: "FAILED",
            gatewayReferenceId: gatewayReferenceId ?? tx.gatewayReferenceId,
            updatedAtMillis: Date.now()
        };
        this.payments.set(orderId, updated);
        return { ...updated };
    }
    async markPaymentVerifiedAndActivateSubscription(orderId, gatewayReferenceId, durationHours, nowMillis) {
        const tx = this.payments.get(orderId);
        if (!tx)
            throw new Error("Order not found");
        const driver = this.drivers.get(tx.driverId);
        if (!driver)
            throw new Error("Driver not found");
        const updatedTx = {
            ...tx,
            status: "VERIFIED",
            webhookVerified: true,
            gatewayReferenceId,
            updatedAtMillis: nowMillis
        };
        this.payments.set(orderId, updatedTx);
        const baseTime = Math.max(nowMillis, driver.subscriptionValidUntilMillis ?? 0);
        const updatedDriver = {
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
    async upsertRides(driverId, rides) {
        const list = this.ridesByDriver.get(driverId) ?? [];
        list.push(...rides);
        this.ridesByDriver.set(driverId, list);
        return rides.length;
    }
}
