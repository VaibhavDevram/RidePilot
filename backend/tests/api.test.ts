import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs";
import http from "node:http";
import os from "node:os";
import path from "node:path";
import { createRidePilotApp } from "../src/app.js";
import { DevMemoryRepository } from "../src/db/memoryRepository.js";
import { PostgresRepository } from "../src/db/postgresRepository.js";
import { createPgliteExecutor } from "../src/db/sqlExecutor.js";

async function startTestServer() {
  const repo = new DevMemoryRepository();
  await repo.init();
  const app = createRidePilotApp({
    repo,
    jwtSecret: "test-jwt-secret",
    allowDevSimulation: true,
    merchantUpiVpa: "",
    merchantDisplayName: "RidePilot Test"
  });

  const server = http.createServer(app);
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address() as { port: number };
  const baseUrl = `http://127.0.0.1:${addr.port}`;
  return { server, baseUrl };
}

async function api(baseUrl: string, path: string, method: string, body?: unknown, token?: string) {
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: body !== undefined ? JSON.stringify(body) : undefined
  });
  const json = await res.json();
  return { status: res.status, json };
}

test("Full lifecycle: Phone OTP login, 1-to-1 Gmail uniqueness, profile, subscription UPI checkout, and dual-OTP contact change", async () => {
  const { server, baseUrl } = await startTestServer();
  try {
    // 1. User A logs in with phone OTP
    const otpRes = await api(baseUrl, "/v1/auth/request-otp", "POST", { phoneNumber: "9876543210" });
    assert.equal(otpRes.status, 200);
    assert.ok(otpRes.json.devOtp);

    const verifyRes = await api(baseUrl, "/v1/auth/verify-otp", "POST", {
      phoneNumber: "9876543210",
      otp: otpRes.json.devOtp
    });
    assert.equal(verifyRes.status, 200);
    const tokenA = verifyRes.json.token as string;
    assert.equal(verifyRes.json.driver.subscriptionTier, "NONE");

    // 2. Link Gmail to User A
    const linkRes = await api(
      baseUrl,
      "/v1/auth/link-gmail",
      "POST",
      { gmail: "vaibhav.driver@gmail.com" },
      tokenA
    );
    assert.equal(linkRes.status, 200);
    assert.equal(linkRes.json.driver.linkedGmail, "vaibhav.driver@gmail.com");

    // 3. User B tries to link the SAME Gmail -> must be rejected (409 Conflict)
    const otpB = await api(baseUrl, "/v1/auth/request-otp", "POST", { phoneNumber: "9123456789" });
    const verifyB = await api(baseUrl, "/v1/auth/verify-otp", "POST", {
      phoneNumber: "9123456789",
      otp: otpB.json.devOtp
    });
    const tokenB = verifyB.json.token as string;
    const conflictLink = await api(
      baseUrl,
      "/v1/auth/link-gmail",
      "POST",
      { gmail: "vaibhav.driver@gmail.com" },
      tokenB
    );
    assert.equal(conflictLink.status, 409);

    // 4. User A saves compulsory profile (Name, State, City, Working Category)
    const profileRes = await api(
      baseUrl,
      "/v1/driver/profile",
      "PUT",
      {
        fullName: "Vaibhav Devram",
        stateName: "Maharashtra",
        cityName: "Kalyan-Dombivli",
        workingCategories: ["AUTO", "CAB"],
        preferredLanguage: "mr"
      },
      tokenA
    );
    assert.equal(profileRes.status, 200);
    assert.equal(profileRes.json.driver.stateName, "Maharashtra");
    assert.equal(profileRes.json.driver.cityName, "Kalyan-Dombivli");

    // 5. Subscription Plans check (29 / 99 / 299)
    const plansRes = await api(baseUrl, "/v1/subscriptions/plans", "GET");
    assert.equal(plansRes.status, 200);
    assert.deepEqual(
      plansRes.json.plans.map((p: any) => p.priceRupees),
      [29, 99, 299]
    );

    // 6. Create UPI Order & Verify Payment -> Unlocks Subscription
    const orderRes = await api(
      baseUrl,
      "/v1/payments/create-order",
      "POST",
      { tier: "WEEKLY", upiAppPackage: "com.google.android.apps.nbu.paisa.user" },
      tokenA
    );
    assert.equal(orderRes.status, 200);
    assert.equal(orderRes.json.amountRupees, 99);
    assert.ok(orderRes.json.upiIntentUri.startsWith("upi://pay?"));

    const verifyPay = await api(
      baseUrl,
      "/v1/payments/verify",
      "POST",
      { orderId: orderRes.json.orderId, devSimulateSuccess: true },
      tokenA
    );
    assert.equal(verifyPay.status, 200);
    assert.equal(verifyPay.json.verified, true);
    assert.equal(verifyPay.json.driver.subscriptionTier, "WEEKLY");
    assert.ok(verifyPay.json.driver.subscriptionValidUntilMillis > Date.now());

    // 7. Re-login on a new device with phoneNumber fetches existing profile + subscription
    const reloginOtp = await api(baseUrl, "/v1/auth/request-otp", "POST", { phoneNumber: "9876543210" });
    const reloginVerify = await api(baseUrl, "/v1/auth/verify-otp", "POST", {
      phoneNumber: "9876543210",
      otp: reloginOtp.json.devOtp
    });
    assert.equal(reloginVerify.json.isExistingUser, true);
    assert.equal(reloginVerify.json.driver.fullName, "Vaibhav Devram");
    assert.equal(reloginVerify.json.driver.subscriptionTier, "WEEKLY");

    // 8. Dual-OTP Phone Number Change
    const reqPhoneChange = await api(
      baseUrl,
      "/v1/account/request-phone-change",
      "POST",
      { newPhoneNumber: "9988776655" },
      tokenA
    );
    assert.equal(reqPhoneChange.status, 200);
    const confirmPhoneChange = await api(
      baseUrl,
      "/v1/account/confirm-phone-change",
      "POST",
      {
        newPhoneNumber: "9988776655",
        oldOtp: reqPhoneChange.json.devOldOtp,
        newOtp: reqPhoneChange.json.devNewOtp
      },
      tokenA
    );
    assert.equal(confirmPhoneChange.status, 200);
    assert.equal(confirmPhoneChange.json.driver.phoneNumber, "9988776655");
    const updatedTokenA = confirmPhoneChange.json.token as string;

    // 9. Dual-OTP Email Change
    const reqEmailChange = await api(
      baseUrl,
      "/v1/account/request-email-change",
      "POST",
      { newGmail: "vaibhav.new@gmail.com" },
      updatedTokenA
    );
    assert.equal(reqEmailChange.status, 200);
    const confirmEmailChange = await api(
      baseUrl,
      "/v1/account/confirm-email-change",
      "POST",
      {
        newGmail: "vaibhav.new@gmail.com",
        oldOtp: reqEmailChange.json.devOldOtp,
        newOtp: reqEmailChange.json.devNewOtp
      },
      updatedTokenA
    );
    assert.equal(confirmEmailChange.status, 200);
    assert.equal(confirmEmailChange.json.driver.linkedGmail, "vaibhav.new@gmail.com");
  } finally {
    server.close();
  }
});

test("Persistent PostgreSQL (PGlite): data survives restarts, UPI webhooks verify HMAC, and direct UPI intent proof works", async () => {
  const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), "ridepilot-pg-test-"));
  const cashfreeSecret = "cf-webhook-test-secret";
  const razorpaySecret = "rp-webhook-test-secret";

  const paymentConfig = {
    allowDevSimulation: true,
    merchantUpiVpa: "ridepilot.merchant@icici",
    merchantDisplayName: "RidePilot India",
    merchantMcc: "4121",
    allowDirectUpiIntentProof: true,
    cashfreeWebhookSecret: cashfreeSecret,
    razorpayWebhookSecret: razorpaySecret
  };

  // Boot #1: register driver, link Gmail, save profile, pay via Direct UPI Intent proof, sync rides
  const repo1 = new PostgresRepository(createPgliteExecutor(tempDir));
  await repo1.init();
  const app1 = createRidePilotApp({
    repo: repo1,
    jwtSecret: "pg-test-secret",
    paymentConfig
  });
  const server1 = http.createServer(app1);
  await new Promise<void>((resolve) => server1.listen(0, "127.0.0.1", resolve));
  const baseUrl1 = `http://127.0.0.1:${(server1.address() as { port: number }).port}`;

  let driverPhone = "9820012345";
  let cashfreeOrderId = "";
  let razorpayOrderId = "";
  try {
    const health = await api(baseUrl1, "/health", "GET");
    assert.equal(health.json.database, "pglite-persistent");
    assert.equal(health.json.paymentProvider, "DIRECT_MERCHANT_UPI");

    const otp = await api(baseUrl1, "/v1/auth/request-otp", "POST", { phoneNumber: driverPhone });
    const verify = await api(baseUrl1, "/v1/auth/verify-otp", "POST", {
      phoneNumber: driverPhone,
      otp: otp.json.devOtp
    });
    const token = verify.json.token as string;

    await api(baseUrl1, "/v1/auth/link-gmail", "POST", { gmail: "pgdriver@gmail.com" }, token);
    await api(
      baseUrl1,
      "/v1/driver/profile",
      "PUT",
      {
        fullName: "Ramesh Patil",
        stateName: "Maharashtra",
        cityName: "Ambernath",
        workingCategories: ["AUTO"]
      },
      token
    );

    // Order 1: test failed UPI intent response -> marked FAILED
    const orderFail = await api(
      baseUrl1,
      "/v1/payments/create-order",
      "POST",
      { tier: "PASS_24H", upiAppPackage: "com.phonepe.app" },
      token
    );
    assert.ok(orderFail.json.upiIntentUri.includes("mc=4121"));
    const failRes = await api(
      baseUrl1,
      "/v1/payments/verify",
      "POST",
      {
        orderId: orderFail.json.orderId,
        upiResponseRaw: `txnId=TXNFAIL&responseCode=ZA&Status=FAILURE&txnRef=${orderFail.json.orderId}`
      },
      token
    );
    assert.equal(failRes.status, 402);

    // Order 2: test valid Direct Merchant UPI Intent SUCCESS response -> PASS_24H active
    const orderPass = await api(
      baseUrl1,
      "/v1/payments/create-order",
      "POST",
      { tier: "PASS_24H", upiAppPackage: "com.phonepe.app" },
      token
    );
    const passRes = await api(
      baseUrl1,
      "/v1/payments/verify",
      "POST",
      {
        orderId: orderPass.json.orderId,
        upiResponseRaw: `txnId=TXN9988&responseCode=00&Status=SUCCESS&txnRef=${orderPass.json.orderId}&ApprovalRefNo=412345678901`
      },
      token
    );
    assert.equal(passRes.status, 200);
    assert.equal(passRes.json.driver.subscriptionTier, "PASS_24H");

    // Order 2b: test QR 12-digit UTR verification + duplicate UTR rejection
    const qrOrder = await api(
      baseUrl1,
      "/v1/payments/create-order",
      "POST",
      { tier: "PASS_24H", upiAppPackage: "QR_CODE" },
      token
    );
    const qrDup = await api(
      baseUrl1,
      "/v1/payments/verify",
      "POST",
      { orderId: qrOrder.json.orderId, gatewayReferenceId: "412345678901" },
      token
    );
    assert.equal(qrDup.status, 409);

    const qrValid = await api(
      baseUrl1,
      "/v1/payments/verify",
      "POST",
      { orderId: qrOrder.json.orderId, gatewayReferenceId: "512345678902" },
      token
    );
    assert.equal(qrValid.status, 200);
    assert.equal(qrValid.json.verified, true);

    // Order 3: Cashfree webhook HMAC verification
    const cfOrder = await api(
      baseUrl1,
      "/v1/payments/create-order",
      "POST",
      { tier: "MONTHLY", upiAppPackage: "net.one97.paytm" },
      token
    );
    cashfreeOrderId = cfOrder.json.orderId;
    const cfPayload = JSON.stringify({
      data: {
        order: { order_id: cashfreeOrderId },
        payment: { payment_status: "SUCCESS", bank_reference: "CF_UTR_777" }
      }
    });
    const ts = String(Date.now());
    const badCf = await fetch(`${baseUrl1}/v1/webhooks/cashfree`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-webhook-timestamp": ts,
        "x-webhook-signature": "invalid"
      },
      body: cfPayload
    });
    assert.equal(badCf.status, 401);

    const validSig = crypto
      .createHmac("sha256", cashfreeSecret)
      .update(`${ts}${cfPayload}`)
      .digest("base64");
    const goodCf = await fetch(`${baseUrl1}/v1/webhooks/cashfree`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-webhook-timestamp": ts,
        "x-webhook-signature": validSig
      },
      body: cfPayload
    });
    assert.equal(goodCf.status, 200);

    // Order 4: Razorpay webhook HMAC verification
    const rpOrder = await api(
      baseUrl1,
      "/v1/payments/create-order",
      "POST",
      { tier: "WEEKLY", upiAppPackage: "in.org.npci.upiapp" },
      token
    );
    razorpayOrderId = rpOrder.json.orderId;
    const rpPayload = JSON.stringify({
      event: "order.paid",
      payload: {
        order: { entity: { receipt: razorpayOrderId } },
        payment: { entity: { id: "pay_123", acquirer_data: { rrn: "RP_RRN_888" } } }
      }
    });
    const rpSig = crypto.createHmac("sha256", razorpaySecret).update(rpPayload).digest("hex");
    const goodRp = await fetch(`${baseUrl1}/v1/webhooks/razorpay`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-razorpay-signature": rpSig },
      body: rpPayload
    });
    assert.equal(goodRp.status, 200);

    // Ride sync into PostgreSQL
    const syncRes = await api(
      baseUrl1,
      "/v1/sync/batch",
      "POST",
      {
        rides: [
          {
            local_id: 1,
            platform: "OLA",
            service_category: "AUTO",
            fare_rupees: 145,
            distance_km: 6.2,
            pickup_distance_km: 0.9,
            duration_minutes: 18,
            status: "COMPLETED",
            pickup_area: "Ambernath",
            drop_area: "Kalyan",
            notes: "Auto-accepted",
            source: "ACCESSIBILITY",
            verified_capture: true,
            created_at_millis: Date.now()
          }
        ]
      },
      token
    );
    assert.equal(syncRes.status, 200);
    assert.equal(syncRes.json.syncedCount, 1);
  } finally {
    server1.close();
    await repo1.close();
  }

  // Boot #2: Reopen PostgreSQL from the SAME disk directory — verify full persistence!
  const repo2 = new PostgresRepository(createPgliteExecutor(tempDir));
  await repo2.init();
  const app2 = createRidePilotApp({
    repo: repo2,
    jwtSecret: "pg-test-secret",
    paymentConfig
  });
  const server2 = http.createServer(app2);
  await new Promise<void>((resolve) => server2.listen(0, "127.0.0.1", resolve));
  const baseUrl2 = `http://127.0.0.1:${(server2.address() as { port: number }).port}`;

  try {
    const otp2 = await api(baseUrl2, "/v1/auth/request-otp", "POST", { phoneNumber: driverPhone });
    const verify2 = await api(baseUrl2, "/v1/auth/verify-otp", "POST", {
      phoneNumber: driverPhone,
      otp: otp2.json.devOtp
    });
    assert.equal(verify2.status, 200);
    assert.equal(verify2.json.isExistingUser, true);
    assert.equal(verify2.json.driver.fullName, "Ramesh Patil");
    assert.equal(verify2.json.driver.cityName, "Ambernath");
    assert.equal(verify2.json.driver.subscriptionTier, "WEEKLY");

    const historyRes = await api(
      baseUrl2,
      "/v1/payments/history",
      "GET",
      undefined,
      verify2.json.token
    );
    assert.equal(historyRes.status, 200);
    assert.equal(historyRes.json.payments.length, 5);
    assert.equal(
      historyRes.json.payments.filter((p: any) => p.status === "VERIFIED").length,
      4
    );
    assert.equal(
      historyRes.json.payments.filter((p: any) => p.status === "FAILED").length,
      1
    );
    const cfStatus = await api(
      baseUrl2,
      `/v1/payments/status/${cashfreeOrderId}`,
      "GET",
      undefined,
      verify2.json.token
    );
    assert.equal(cfStatus.json.verified, true);
  } finally {
    server2.close();
    await repo2.close();
    fs.rmSync(tempDir, { recursive: true, force: true });
  }
});
