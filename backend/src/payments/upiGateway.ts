import crypto from "node:crypto";
import type { PaidSubscriptionTier } from "../types.js";

export interface UpiGatewayConfig {
  allowDevSimulation: boolean;
  merchantUpiVpa: string;
  merchantDisplayName: string;
  merchantMcc: string;
  allowDirectUpiIntentProof: boolean;
  cashfreeClientId?: string;
  cashfreeClientSecret?: string;
  cashfreeWebhookSecret?: string;
  cashfreeEnv?: "sandbox" | "production";
  razorpayKeyId?: string;
  razorpayKeySecret?: string;
  razorpayWebhookSecret?: string;
}

export interface GatewayOrderCreation {
  gatewayProvider: string;
  gatewayOrderId: string | null;
  upiIntentUri: string;
  isSandboxMode: boolean;
}

export interface ParsedUpiIntentResponse {
  status: "SUCCESS" | "SUBMITTED" | "FAILURE" | "UNKNOWN";
  txnId: string | null;
  txnRef: string | null;
  approvalRefNo: string | null;
  responseCode: string | null;
}

export function activeGatewayProviderName(cfg: UpiGatewayConfig): string {
  if (cfg.cashfreeClientId && cfg.cashfreeClientSecret) return "CASHFREE_PG";
  if (cfg.razorpayKeyId && cfg.razorpayKeySecret) return "RAZORPAY_PG";
  if (cfg.merchantUpiVpa) return "DIRECT_MERCHANT_UPI";
  return "SANDBOX";
}

export function buildNpciUpiUri(params: {
  vpa: string;
  merchantName: string;
  mcc: string;
  orderId: string;
  note: string;
  amountRupees: number;
}): string {
  const parts = [
    `pa=${encodeURIComponent(params.vpa)}`,
    `pn=${encodeURIComponent(params.merchantName)}`,
    ...(params.mcc.trim() ? [`mc=${encodeURIComponent(params.mcc.trim())}`] : []),
    `tr=${encodeURIComponent(params.orderId)}`,
    `tn=${encodeURIComponent(params.note)}`,
    `am=${params.amountRupees}.00`,
    `cu=INR`
  ];
  return `upi://pay?${parts.join("&")}`;
}

export function parseUpiIntentResponse(raw?: string | null): ParsedUpiIntentResponse {
  if (!raw || !raw.trim()) {
    return { status: "UNKNOWN", txnId: null, txnRef: null, approvalRefNo: null, responseCode: null };
  }
  const params = new URLSearchParams(raw.trim());
  const entries = new Map<string, string>();
  for (const [k, v] of params.entries()) {
    entries.set(k.toLowerCase(), v.trim());
  }
  const rawStatus = (entries.get("status") ?? "").toUpperCase();
  const status: ParsedUpiIntentResponse["status"] =
    rawStatus === "SUCCESS"
      ? "SUCCESS"
      : rawStatus === "SUBMITTED" || rawStatus === "PENDING"
        ? "SUBMITTED"
        : rawStatus === "FAILURE" || rawStatus === "FAILED" || rawStatus === "CANCELLED"
          ? "FAILURE"
          : "UNKNOWN";

  return {
    status,
    txnId: entries.get("txnid") || null,
    txnRef: entries.get("txnref") || null,
    approvalRefNo: entries.get("approvalrefno") || null,
    responseCode: entries.get("responsecode") || null
  };
}

export async function createUpiOrderWithGateway(params: {
  cfg: UpiGatewayConfig;
  orderId: string;
  tier: PaidSubscriptionTier;
  planTitle: string;
  amountRupees: number;
  driverId: string;
  driverPhone: string;
  driverEmail: string | null;
}): Promise<GatewayOrderCreation> {
  const { cfg, orderId, planTitle, amountRupees, driverId, driverPhone, driverEmail } = params;

  if (cfg.cashfreeClientId && cfg.cashfreeClientSecret) {
    const baseUrl =
      cfg.cashfreeEnv === "production" ? "https://api.cashfree.com" : "https://sandbox.cashfree.com";
    const orderRes = await fetch(`${baseUrl}/pg/orders`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-api-version": "2023-08-01",
        "x-client-id": cfg.cashfreeClientId,
        "x-client-secret": cfg.cashfreeClientSecret
      },
      body: JSON.stringify({
        order_id: orderId,
        order_amount: amountRupees,
        order_currency: "INR",
        order_note: `RidePilot ${planTitle}`,
        customer_details: {
          customer_id: driverId,
          customer_phone: driverPhone,
          customer_email: driverEmail || `${driverPhone}@ridepilot.local`
        }
      })
    });
    const orderJson = (await orderRes.json()) as Record<string, any>;
    if (!orderRes.ok || !orderJson.payment_session_id) {
      throw new Error(orderJson.message || "Cashfree order creation failed");
    }

    const sessionRes = await fetch(`${baseUrl}/pg/orders/sessions`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-api-version": "2023-08-01"
      },
      body: JSON.stringify({
        payment_session_id: orderJson.payment_session_id,
        payment_method: { upi: { channel: "link" } }
      })
    });
    const sessionJson = (await sessionRes.json()) as Record<string, any>;
    const link = sessionJson?.data?.payload?.default || sessionJson?.data?.payload?.upi;
    if (!sessionRes.ok || !link) {
      throw new Error(sessionJson.message || "Cashfree UPI intent generation failed");
    }

    return {
      gatewayProvider: "CASHFREE_PG",
      gatewayOrderId: String(orderJson.cf_order_id ?? orderId),
      upiIntentUri: String(link),
      isSandboxMode: cfg.cashfreeEnv !== "production"
    };
  }

  if (cfg.razorpayKeyId && cfg.razorpayKeySecret) {
    const basicAuth = Buffer.from(`${cfg.razorpayKeyId}:${cfg.razorpayKeySecret}`).toString("base64");
    const rpRes = await fetch("https://api.razorpay.com/v1/orders", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Basic ${basicAuth}`
      },
      body: JSON.stringify({
        amount: amountRupees * 100,
        currency: "INR",
        receipt: orderId,
        notes: { driverId, planTitle }
      })
    });
    const rpJson = (await rpRes.json()) as Record<string, any>;
    if (!rpRes.ok || !rpJson.id) {
      throw new Error(rpJson?.error?.description || "Razorpay order creation failed");
    }
    const vpa = cfg.merchantUpiVpa || "ridepilot@razorpay";
    return {
      gatewayProvider: "RAZORPAY_PG",
      gatewayOrderId: String(rpJson.id),
      upiIntentUri: buildNpciUpiUri({
        vpa,
        merchantName: cfg.merchantDisplayName,
        mcc: cfg.merchantMcc,
        orderId,
        note: `RidePilot ${planTitle}`,
        amountRupees
      }),
      isSandboxMode: false
    };
  }

  if (cfg.merchantUpiVpa) {
    return {
      gatewayProvider: "DIRECT_MERCHANT_UPI",
      gatewayOrderId: orderId,
      upiIntentUri: buildNpciUpiUri({
        vpa: cfg.merchantUpiVpa,
        merchantName: cfg.merchantDisplayName,
        mcc: cfg.merchantMcc,
        orderId,
        note: `RidePilot ${planTitle}`,
        amountRupees
      }),
      isSandboxMode: false
    };
  }

  return {
    gatewayProvider: "SANDBOX",
    gatewayOrderId: orderId,
    upiIntentUri: buildNpciUpiUri({
      vpa: "ridepilot.sandbox@upi",
      merchantName: cfg.merchantDisplayName,
      mcc: cfg.merchantMcc,
      orderId,
      note: `RidePilot ${planTitle}`,
      amountRupees
    }),
    isSandboxMode: cfg.allowDevSimulation
  };
}

export async function checkGatewayOrderPaid(params: {
  cfg: UpiGatewayConfig;
  orderId: string;
  gatewayOrderId: string | null;
}): Promise<{ paid: boolean; referenceId: string | null }> {
  const { cfg, orderId, gatewayOrderId } = params;

  if (cfg.cashfreeClientId && cfg.cashfreeClientSecret) {
    const baseUrl =
      cfg.cashfreeEnv === "production" ? "https://api.cashfree.com" : "https://sandbox.cashfree.com";
    const res = await fetch(`${baseUrl}/pg/orders/${encodeURIComponent(orderId)}/payments`, {
      headers: {
        "x-api-version": "2023-08-01",
        "x-client-id": cfg.cashfreeClientId,
        "x-client-secret": cfg.cashfreeClientSecret
      }
    });
    if (!res.ok) return { paid: false, referenceId: null };
    const payments = (await res.json()) as Array<Record<string, any>>;
    const success = Array.isArray(payments)
      ? payments.find((p) => String(p.payment_status).toUpperCase() === "SUCCESS")
      : null;
    if (success) {
      return {
        paid: true,
        referenceId: String(success.bank_reference || success.cf_payment_id || orderId)
      };
    }
    return { paid: false, referenceId: null };
  }

  if (cfg.razorpayKeyId && cfg.razorpayKeySecret && gatewayOrderId) {
    const basicAuth = Buffer.from(`${cfg.razorpayKeyId}:${cfg.razorpayKeySecret}`).toString("base64");
    const res = await fetch(
      `https://api.razorpay.com/v1/orders/${encodeURIComponent(gatewayOrderId)}/payments`,
      { headers: { Authorization: `Basic ${basicAuth}` } }
    );
    if (!res.ok) return { paid: false, referenceId: null };
    const json = (await res.json()) as { items?: Array<Record<string, any>> };
    const captured = json.items?.find((p) => String(p.status).toLowerCase() === "captured");
    if (captured) {
      return {
        paid: true,
        referenceId: String(captured.acquirer_data?.rrn || captured.id || orderId)
      };
    }
    return { paid: false, referenceId: null };
  }

  return { paid: false, referenceId: null };
}

export function verifyHmacSignature(
  payload: string | Buffer,
  expectedSignature: string,
  secret: string,
  encoding: "hex" | "base64"
): boolean {
  if (!expectedSignature || !secret) return false;
  const computed = crypto.createHmac("sha256", secret).update(payload).digest(encoding);
  const a = Buffer.from(computed);
  const b = Buffer.from(expectedSignature.trim());
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}
