import crypto from "node:crypto";
import express from "express";
import cors from "cors";
import { z } from "zod";
import { generateSixDigitOtp, hashOtp, requireAuth, signSessionToken } from "./security/auth.js";
import { activeGatewayProviderName, checkGatewayOrderPaid, createUpiOrderWithGateway, parseUpiIntentResponse, verifyHmacSignature } from "./payments/upiGateway.js";
const phoneRegex = /^[6-9]\d{9}$/;
const emailSchema = z.string().trim().email();
export function createRidePilotApp(config) {
    const paymentCfg = config.paymentConfig ?? {
        allowDevSimulation: config.allowDevSimulation ?? false,
        merchantUpiVpa: config.merchantUpiVpa ?? "",
        merchantDisplayName: config.merchantDisplayName ?? "RidePilot India",
        merchantMcc: "4121",
        allowDirectUpiIntentProof: false
    };
    const app = express();
    app.use(cors());
    app.use(express.json({
        limit: "1mb",
        verify: (req, _res, buf) => {
            req.rawBody = buf;
        }
    }));
    const authMiddleware = requireAuth(config.jwtSecret);
    app.get("/health", (_req, res) => {
        res.json({
            status: "ok",
            service: "ridepilot-backend",
            database: config.repo.backendEngineName,
            paymentProvider: activeGatewayProviderName(paymentCfg),
            devSimulation: paymentCfg.allowDevSimulation
        });
    });
    // 1. Auth: Request Phone OTP
    app.post("/v1/auth/request-otp", async (req, res) => {
        const parsed = z.object({ phoneNumber: z.string().trim() }).safeParse(req.body);
        if (!parsed.success || !phoneRegex.test(parsed.data.phoneNumber)) {
            res.status(400).json({ error: "Enter a valid 10-digit Indian mobile number" });
            return;
        }
        const phone = parsed.data.phoneNumber;
        const code = generateSixDigitOtp();
        const expiresAt = Date.now() + 5 * 60 * 1000;
        await config.repo.saveOtpChallenge(phone, "PHONE", "LOGIN", hashOtp(phone, code), expiresAt);
        // In production, integrate MSG91 / Fast2SMS / DLT SMS gateway here.
        res.json({
            sent: true,
            expiresInSeconds: 300,
            ...(paymentCfg.allowDevSimulation ? { devOtp: code } : {})
        });
    });
    // 2. Auth: Verify Phone OTP -> Returns Session JWT + Existing Account & Subscription
    app.post("/v1/auth/verify-otp", async (req, res) => {
        const parsed = z
            .object({
            phoneNumber: z.string().trim(),
            otp: z.string().trim().length(6),
            preferredLanguage: z.enum(["en", "hi", "mr"]).optional()
        })
            .safeParse(req.body);
        if (!parsed.success || !phoneRegex.test(parsed.data.phoneNumber)) {
            res.status(400).json({ error: "Invalid mobile number or 6-digit OTP" });
            return;
        }
        const { phoneNumber, otp, preferredLanguage } = parsed.data;
        const valid = await config.repo.verifyAndConsumeOtp(phoneNumber, "PHONE", "LOGIN", hashOtp(phoneNumber, otp), Date.now());
        if (!valid) {
            res.status(401).json({ error: "Invalid or expired OTP" });
            return;
        }
        const existing = await config.repo.findDriverByPhone(phoneNumber);
        const driver = existing ?? (await config.repo.createDriverWithPhone(phoneNumber, preferredLanguage ?? "en"));
        const token = signSessionToken({ sub: driver.id, phone: driver.phoneNumber }, config.jwtSecret);
        res.json({
            token,
            driver,
            isExistingUser: Boolean(existing && existing.fullName.length > 0)
        });
    });
    // 2b. Auth: Developer / Owner Admin Login (active only when adminPasskey is configured)
    app.post("/v1/auth/admin-login", async (req, res) => {
        const expectedPasskey = (config.adminPasskey ?? (paymentCfg.allowDevSimulation ? "202600" : "")).trim();
        if (!expectedPasskey) {
            res.status(403).json({ error: "Admin login is disabled on this server" });
            return;
        }
        const parsed = z
            .object({
            phoneNumber: z.string().trim().optional(),
            passkey: z.string().trim().min(4),
            preferredLanguage: z.enum(["en", "hi", "mr"]).optional()
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Provide a valid admin PIN / passkey" });
            return;
        }
        const expectedHash = crypto.createHash("sha256").update(expectedPasskey).digest();
        const providedHash = crypto.createHash("sha256").update(parsed.data.passkey).digest();
        if (!crypto.timingSafeEqual(expectedHash, providedHash)) {
            res.status(401).json({ error: "Invalid admin PIN" });
            return;
        }
        const candidatePhone = parsed.data.phoneNumber?.trim() || "";
        const phone = phoneRegex.test(candidatePhone) ? candidatePhone : "9999999999";
        const oneYearMs = 365 * 24 * 60 * 60 * 1000;
        const driver = await config.repo.upsertAdminDriver({
            phoneNumber: phone,
            preferredLanguage: parsed.data.preferredLanguage ?? "en",
            validUntilMillis: Date.now() + oneYearMs
        });
        const token = signSessionToken({ sub: driver.id, phone: driver.phoneNumber }, config.jwtSecret);
        res.json({
            token,
            driver,
            isExistingUser: true,
            isAdmin: true
        });
    });
    // 3. Link Gmail (1 Gmail <-> 1 Phone Number strictly enforced)
    app.post("/v1/auth/link-gmail", authMiddleware, async (req, res) => {
        const parsed = z.object({ gmail: emailSchema }).safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Invalid Gmail address" });
            return;
        }
        const gmail = parsed.data.gmail.toLowerCase();
        const driverId = req.auth.sub;
        const currentDriver = await config.repo.findDriverById(driverId);
        if (!currentDriver) {
            res.status(404).json({ error: "Driver account not found" });
            return;
        }
        if (currentDriver.linkedGmail && currentDriver.linkedGmail.toLowerCase() === gmail) {
            res.json({ driver: currentDriver });
            return;
        }
        if (currentDriver.linkedGmail && currentDriver.linkedGmail.toLowerCase() !== gmail) {
            res.status(409).json({
                error: "A different Gmail is already linked. Use Change Email with dual OTP verification."
            });
            return;
        }
        const ownerOfGmail = await config.repo.findDriverByGmail(gmail);
        if (ownerOfGmail && ownerOfGmail.id !== driverId) {
            res.status(409).json({
                error: "This Gmail is already linked to another RidePilot mobile number."
            });
            return;
        }
        const updated = await config.repo.linkGmailToDriver(driverId, gmail);
        res.json({ driver: updated });
    });
    // 4. Fetch Current Driver + Active Subscription
    app.get("/v1/driver/me", authMiddleware, async (req, res) => {
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        res.json({ driver });
    });
    // 5. Save / Update Driver Profile (Name, State, City, Working Categories)
    app.put("/v1/driver/profile", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            fullName: z.string().trim().min(2),
            stateName: z.string().trim().min(2),
            cityName: z.string().trim().min(2),
            workingCategories: z.array(z.string().trim().min(1)).min(1),
            preferredLanguage: z.enum(["en", "hi", "mr"]).optional()
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Full name, state, city, and at least one vehicle type are required" });
            return;
        }
        const current = await config.repo.findDriverById(req.auth.sub);
        if (!current) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        const updated = await config.repo.updateDriverProfile(current.id, parsed.data.fullName, parsed.data.stateName, parsed.data.cityName, parsed.data.workingCategories, parsed.data.preferredLanguage ?? current.preferredLanguage);
        res.json({ driver: updated });
    });
    // 6. Dual-OTP Change Mobile Number
    app.post("/v1/account/request-phone-change", authMiddleware, async (req, res) => {
        const parsed = z.object({ newPhoneNumber: z.string().trim() }).safeParse(req.body);
        if (!parsed.success || !phoneRegex.test(parsed.data.newPhoneNumber)) {
            res.status(400).json({ error: "Enter a valid 10-digit new mobile number" });
            return;
        }
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        const newPhone = parsed.data.newPhoneNumber;
        if (newPhone === driver.phoneNumber) {
            res.status(400).json({ error: "New mobile number must be different from current number" });
            return;
        }
        const conflict = await config.repo.findDriverByPhone(newPhone);
        if (conflict) {
            res.status(409).json({ error: "New mobile number is already registered to another account" });
            return;
        }
        const oldOtp = generateSixDigitOtp();
        const newOtp = generateSixDigitOtp();
        const expiresAt = Date.now() + 5 * 60 * 1000;
        await config.repo.saveOtpChallenge(driver.phoneNumber, "PHONE", "CHANGE_OLD", hashOtp(driver.phoneNumber, oldOtp), expiresAt);
        await config.repo.saveOtpChallenge(newPhone, "PHONE", "CHANGE_NEW", hashOtp(newPhone, newOtp), expiresAt);
        res.json({
            sent: true,
            ...(paymentCfg.allowDevSimulation ? { devOldOtp: oldOtp, devNewOtp: newOtp } : {})
        });
    });
    app.post("/v1/account/confirm-phone-change", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            newPhoneNumber: z.string().trim(),
            oldOtp: z.string().trim().length(6),
            newOtp: z.string().trim().length(6)
        })
            .safeParse(req.body);
        if (!parsed.success || !phoneRegex.test(parsed.data.newPhoneNumber)) {
            res.status(400).json({ error: "Provide valid new number and both 6-digit OTPs" });
            return;
        }
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        const { newPhoneNumber, oldOtp, newOtp } = parsed.data;
        const now = Date.now();
        const oldOk = await config.repo.verifyAndConsumeOtp(driver.phoneNumber, "PHONE", "CHANGE_OLD", hashOtp(driver.phoneNumber, oldOtp), now);
        const newOk = await config.repo.verifyAndConsumeOtp(newPhoneNumber, "PHONE", "CHANGE_NEW", hashOtp(newPhoneNumber, newOtp), now);
        if (!oldOk || !newOk) {
            res.status(401).json({ error: "Both current and new mobile OTPs must be valid" });
            return;
        }
        const conflict = await config.repo.findDriverByPhone(newPhoneNumber);
        if (conflict && conflict.id !== driver.id) {
            res.status(409).json({ error: "New mobile number is already taken" });
            return;
        }
        const updated = await config.repo.updateDriverPhone(driver.id, newPhoneNumber);
        const token = signSessionToken({ sub: updated.id, phone: updated.phoneNumber }, config.jwtSecret);
        res.json({ driver: updated, token });
    });
    // 7. Dual-OTP Change Linked Gmail
    app.post("/v1/account/request-email-change", authMiddleware, async (req, res) => {
        const parsed = z.object({ newGmail: emailSchema }).safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Enter a valid new Gmail address" });
            return;
        }
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        const newGmail = parsed.data.newGmail.toLowerCase();
        if (driver.linkedGmail?.toLowerCase() === newGmail) {
            res.status(400).json({ error: "New Gmail must be different from current Gmail" });
            return;
        }
        const conflict = await config.repo.findDriverByGmail(newGmail);
        if (conflict) {
            res.status(409).json({ error: "This Gmail is already linked to another RidePilot account" });
            return;
        }
        const oldTarget = driver.linkedGmail ?? driver.phoneNumber;
        const oldChannel = driver.linkedGmail ? "EMAIL" : "PHONE";
        const oldOtp = generateSixDigitOtp();
        const newOtp = generateSixDigitOtp();
        const expiresAt = Date.now() + 5 * 60 * 1000;
        await config.repo.saveOtpChallenge(oldTarget, oldChannel, "CHANGE_OLD", hashOtp(oldTarget, oldOtp), expiresAt);
        await config.repo.saveOtpChallenge(newGmail, "EMAIL", "CHANGE_NEW", hashOtp(newGmail, newOtp), expiresAt);
        res.json({
            sent: true,
            ...(paymentCfg.allowDevSimulation ? { devOldOtp: oldOtp, devNewOtp: newOtp } : {})
        });
    });
    app.post("/v1/account/confirm-email-change", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            newGmail: emailSchema,
            oldOtp: z.string().trim().length(6),
            newOtp: z.string().trim().length(6)
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Provide valid new Gmail and both 6-digit OTPs" });
            return;
        }
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver not found" });
            return;
        }
        const newGmail = parsed.data.newGmail.toLowerCase();
        const oldTarget = driver.linkedGmail ?? driver.phoneNumber;
        const oldChannel = driver.linkedGmail ? "EMAIL" : "PHONE";
        const now = Date.now();
        const oldOk = await config.repo.verifyAndConsumeOtp(oldTarget, oldChannel, "CHANGE_OLD", hashOtp(oldTarget, parsed.data.oldOtp), now);
        const newOk = await config.repo.verifyAndConsumeOtp(newGmail, "EMAIL", "CHANGE_NEW", hashOtp(newGmail, parsed.data.newOtp), now);
        if (!oldOk || !newOk) {
            res.status(401).json({ error: "Both current and new email OTPs must be valid" });
            return;
        }
        const conflict = await config.repo.findDriverByGmail(newGmail);
        if (conflict && conflict.id !== driver.id) {
            res.status(409).json({ error: "This Gmail is already linked to another account" });
            return;
        }
        const updated = await config.repo.updateDriverGmail(driver.id, newGmail);
        res.json({ driver: updated });
    });
    // 8. Subscription Plans (₹29/24h, ₹99/7d, ₹299/30d)
    app.get("/v1/subscriptions/plans", async (_req, res) => {
        const plans = await config.repo.getSubscriptionPlans();
        res.json({ plans });
    });
    // 9. Create UPI Order (Cashfree PG / Razorpay PG / Direct Merchant VPA / Sandbox)
    app.post("/v1/payments/create-order", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            tier: z.enum(["PASS_24H", "WEEKLY", "MONTHLY"]),
            upiAppPackage: z.string().trim().optional()
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Select a valid subscription plan" });
            return;
        }
        const driver = await config.repo.findDriverById(req.auth.sub);
        if (!driver) {
            res.status(404).json({ error: "Driver account not found" });
            return;
        }
        const plans = await config.repo.getSubscriptionPlans();
        const selectedPlan = plans.find((p) => p.tier === parsed.data.tier);
        if (!selectedPlan) {
            res.status(404).json({ error: "Subscription plan unavailable" });
            return;
        }
        const orderId = `RP_${Date.now()}_${crypto.randomBytes(3).toString("hex").toUpperCase()}`;
        let gatewayCreation;
        try {
            gatewayCreation = await createUpiOrderWithGateway({
                cfg: paymentCfg,
                orderId,
                tier: selectedPlan.tier,
                planTitle: selectedPlan.title,
                amountRupees: selectedPlan.priceRupees,
                driverId: driver.id,
                driverPhone: driver.phoneNumber,
                driverEmail: driver.linkedGmail
            });
        }
        catch (err) {
            res.status(502).json({ error: err?.message || "Payment gateway error" });
            return;
        }
        const tx = await config.repo.createPaymentOrder(driver.id, orderId, selectedPlan.tier, selectedPlan.priceRupees, parsed.data.upiAppPackage ?? "", gatewayCreation.gatewayProvider, gatewayCreation.gatewayOrderId);
        res.json({
            orderId: tx.orderId,
            tier: tx.tier,
            amountRupees: tx.amountRupees,
            durationHours: selectedPlan.durationHours,
            upiIntentUri: gatewayCreation.upiIntentUri,
            gatewayProvider: gatewayCreation.gatewayProvider,
            isSandboxMode: gatewayCreation.isSandboxMode
        });
    });
    // 10. Payment History for Driver
    app.get("/v1/payments/history", authMiddleware, async (req, res) => {
        const payments = await config.repo.listPaymentsByDriver(req.auth.sub);
        res.json({ payments });
    });
    // 11. Check Order Status (polls Gateway API if still pending)
    app.get("/v1/payments/status/:orderId", authMiddleware, async (req, res) => {
        const orderId = String(req.params.orderId ?? "").trim();
        const tx = await config.repo.findPaymentByOrderId(orderId);
        if (!tx || tx.driverId !== req.auth.sub) {
            res.status(404).json({ error: "Order not found" });
            return;
        }
        if (tx.status === "VERIFIED") {
            const driver = await config.repo.findDriverById(tx.driverId);
            res.json({ verified: true, transaction: tx, driver });
            return;
        }
        const gatewayCheck = await checkGatewayOrderPaid({
            cfg: paymentCfg,
            orderId: tx.orderId,
            gatewayOrderId: tx.gatewayOrderId
        });
        if (gatewayCheck.paid) {
            const plans = await config.repo.getSubscriptionPlans();
            const plan = plans.find((p) => p.tier === tx.tier);
            if (plan) {
                const result = await config.repo.markPaymentVerifiedAndActivateSubscription(tx.orderId, gatewayCheck.referenceId || tx.orderId, plan.durationHours, Date.now());
                res.json({ verified: true, transaction: result.transaction, driver: result.driver });
                return;
            }
        }
        const driver = await config.repo.findDriverById(tx.driverId);
        res.json({ verified: false, transaction: tx, driver });
    });
    // 12. Verify Payment & Activate Subscription Server-Side
    app.post("/v1/payments/verify", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            orderId: z.string().trim().min(4),
            gatewayReferenceId: z.string().trim().optional(),
            upiResponseRaw: z.string().trim().optional(),
            devSimulateSuccess: z.boolean().optional()
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Invalid payment verification request" });
            return;
        }
        const tx = await config.repo.findPaymentByOrderId(parsed.data.orderId);
        if (!tx || tx.driverId !== req.auth.sub) {
            res.status(404).json({ error: "Order not found" });
            return;
        }
        const plans = await config.repo.getSubscriptionPlans();
        const plan = plans.find((p) => p.tier === tx.tier);
        if (!plan) {
            res.status(500).json({ error: "Plan configuration missing" });
            return;
        }
        if (tx.status === "VERIFIED") {
            const driver = await config.repo.findDriverById(tx.driverId);
            res.json({ verified: true, transaction: tx, driver });
            return;
        }
        const parsedIntent = parseUpiIntentResponse(parsed.data.upiResponseRaw);
        if (parsedIntent.status === "FAILURE") {
            await config.repo.markPaymentFailed(tx.orderId, parsedIntent.approvalRefNo || parsedIntent.txnId || parsed.data.gatewayReferenceId || null);
            res.status(402).json({
                verified: false,
                status: "FAILED",
                error: "Payment failed or was cancelled in UPI app."
            });
            return;
        }
        // Check live Payment Gateway API directly when Cashfree/Razorpay is active
        const gatewayCheck = await checkGatewayOrderPaid({
            cfg: paymentCfg,
            orderId: tx.orderId,
            gatewayOrderId: tx.gatewayOrderId
        });
        const candidateRef = (parsedIntent.approvalRefNo ||
            parsedIntent.txnId ||
            parsed.data.gatewayReferenceId ||
            "").trim();
        if (candidateRef) {
            const existingUtr = await config.repo.findPaymentByGatewayReferenceId(candidateRef);
            if (existingUtr && existingUtr.orderId !== tx.orderId) {
                res.status(409).json({
                    verified: false,
                    status: tx.status,
                    error: "This UPI Ref / UTR number has already been used for another order."
                });
                return;
            }
        }
        const utrProofValid = paymentCfg.allowDirectUpiIntentProof &&
            tx.gatewayProvider === "DIRECT_MERCHANT_UPI" &&
            /^\d{12}$/.test(parsed.data.gatewayReferenceId?.trim() ?? "");
        const intentProofValid = paymentCfg.allowDirectUpiIntentProof &&
            tx.gatewayProvider === "DIRECT_MERCHANT_UPI" &&
            parsedIntent.status === "SUCCESS" &&
            (!parsedIntent.txnRef || parsedIntent.txnRef === tx.orderId) &&
            Boolean(parsedIntent.approvalRefNo ||
                parsedIntent.txnId ||
                parsedIntent.responseCode === "00" ||
                parsed.data.gatewayReferenceId);
        const canVerify = gatewayCheck.paid ||
            tx.webhookVerified ||
            intentProofValid ||
            utrProofValid ||
            (paymentCfg.allowDevSimulation && parsed.data.devSimulateSuccess === true);
        if (!canVerify) {
            res.status(402).json({
                verified: false,
                status: tx.status,
                error: "Payment not yet verified by payment gateway"
            });
            return;
        }
        const refId = gatewayCheck.referenceId ||
            parsedIntent.approvalRefNo ||
            parsedIntent.txnId ||
            parsed.data.gatewayReferenceId ||
            `UTR_DEV_${crypto.randomBytes(4).toString("hex").toUpperCase()}`;
        const result = await config.repo.markPaymentVerifiedAndActivateSubscription(tx.orderId, refId, plan.durationHours, Date.now());
        res.json({
            verified: true,
            transaction: result.transaction,
            driver: result.driver
        });
    });
    // 13. Signed Webhooks (Cashfree & Razorpay)
    app.post("/v1/webhooks/cashfree", async (req, res) => {
        const secret = paymentCfg.cashfreeWebhookSecret;
        if (!secret) {
            res.status(503).json({ error: "Cashfree webhook secret not configured" });
            return;
        }
        const timestamp = String(req.header("x-webhook-timestamp") ?? "");
        const signature = String(req.header("x-webhook-signature") ?? "");
        const rawBody = req.rawBody ? req.rawBody.toString("utf8") : JSON.stringify(req.body);
        if (!verifyHmacSignature(`${timestamp}${rawBody}`, signature, secret, "base64")) {
            res.status(401).json({ error: "Invalid webhook signature" });
            return;
        }
        const orderId = String(req.body?.data?.order?.order_id ?? "");
        const paymentStatus = String(req.body?.data?.payment?.payment_status ?? "").toUpperCase();
        const refId = String(req.body?.data?.payment?.bank_reference || req.body?.data?.payment?.cf_payment_id || orderId);
        const tx = orderId ? await config.repo.findPaymentByOrderId(orderId) : null;
        if (!tx) {
            res.json({ received: true });
            return;
        }
        if (paymentStatus === "SUCCESS" && tx.status !== "VERIFIED") {
            const plans = await config.repo.getSubscriptionPlans();
            const plan = plans.find((p) => p.tier === tx.tier);
            if (plan) {
                await config.repo.markPaymentVerifiedAndActivateSubscription(tx.orderId, refId, plan.durationHours, Date.now());
            }
        }
        else if (paymentStatus === "FAILED" || paymentStatus === "USER_DROPPED") {
            await config.repo.markPaymentFailed(tx.orderId, refId);
        }
        res.json({ received: true });
    });
    app.post("/v1/webhooks/razorpay", async (req, res) => {
        const secret = paymentCfg.razorpayWebhookSecret;
        if (!secret) {
            res.status(503).json({ error: "Razorpay webhook secret not configured" });
            return;
        }
        const signature = String(req.header("x-razorpay-signature") ?? "");
        const rawBody = req.rawBody ?? Buffer.from(JSON.stringify(req.body));
        if (!verifyHmacSignature(rawBody, signature, secret, "hex")) {
            res.status(401).json({ error: "Invalid Razorpay signature" });
            return;
        }
        const event = String(req.body?.event ?? "");
        const paymentEntity = req.body?.payload?.payment?.entity ?? {};
        const receipt = String(req.body?.payload?.order?.entity?.receipt || paymentEntity?.notes?.orderId || "");
        const refId = String(paymentEntity?.acquirer_data?.rrn || paymentEntity?.id || receipt);
        const tx = receipt ? await config.repo.findPaymentByOrderId(receipt) : null;
        if (!tx) {
            res.json({ received: true });
            return;
        }
        if ((event === "payment.captured" || event === "order.paid") && tx.status !== "VERIFIED") {
            const plans = await config.repo.getSubscriptionPlans();
            const plan = plans.find((p) => p.tier === tx.tier);
            if (plan) {
                await config.repo.markPaymentVerifiedAndActivateSubscription(tx.orderId, refId, plan.durationHours, Date.now());
            }
        }
        else if (event === "payment.failed") {
            await config.repo.markPaymentFailed(tx.orderId, refId);
        }
        res.json({ received: true });
    });
    // 11. Batch Sync Rides
    app.post("/v1/sync/batch", authMiddleware, async (req, res) => {
        const parsed = z
            .object({
            rides: z
                .array(z.object({
                local_id: z.number(),
                platform: z.string(),
                service_category: z.string(),
                fare_rupees: z.number(),
                distance_km: z.number(),
                pickup_distance_km: z.number().default(0),
                duration_minutes: z.number().default(0),
                status: z.string(),
                pickup_area: z.string().default(""),
                drop_area: z.string().default(""),
                notes: z.string().default(""),
                source: z.string(),
                verified_capture: z.boolean().default(true),
                created_at_millis: z.number()
            }))
                .default([])
        })
            .safeParse(req.body);
        if (!parsed.success) {
            res.status(400).json({ error: "Invalid sync batch payload" });
            return;
        }
        const syncedCount = await config.repo.upsertRides(req.auth.sub, parsed.data.rides.map((r) => ({
            localId: r.local_id,
            platform: r.platform,
            serviceCategory: r.service_category,
            fareRupees: r.fare_rupees,
            distanceKm: r.distance_km,
            pickupDistanceKm: r.pickup_distance_km,
            durationMinutes: r.duration_minutes,
            status: r.status,
            pickupArea: r.pickup_area,
            dropArea: r.drop_area,
            notes: r.notes,
            source: r.source,
            verifiedCapture: r.verified_capture,
            createdAtMillis: r.created_at_millis
        })));
        res.json({ syncedCount });
    });
    return app;
}
