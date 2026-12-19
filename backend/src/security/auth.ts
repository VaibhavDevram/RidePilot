import crypto from "node:crypto";
import type { Request, Response, NextFunction } from "express";

export interface AuthTokenPayload {
  sub: string;
  phone: string;
  exp: number;
}

export function hashOtp(target: string, code: string): string {
  return crypto
    .createHash("sha256")
    .update(`${target.trim().toLowerCase()}:${code.trim()}`)
    .digest("hex");
}

export function generateSixDigitOtp(): string {
  return crypto.randomInt(100_000, 1_000_000).toString();
}

export function signSessionToken(
  payload: Omit<AuthTokenPayload, "exp">,
  secret: string,
  ttlSeconds = 30 * 24 * 60 * 60
): string {
  const fullPayload: AuthTokenPayload = {
    ...payload,
    exp: Math.floor(Date.now() / 1000) + ttlSeconds
  };
  const headerB64 = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url");
  const bodyB64 = Buffer.from(JSON.stringify(fullPayload)).toString("base64url");
  const signature = crypto
    .createHmac("sha256", secret)
    .update(`${headerB64}.${bodyB64}`)
    .digest("base64url");
  return `${headerB64}.${bodyB64}.${signature}`;
}

export function verifySessionToken(token: string, secret: string): AuthTokenPayload | null {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [headerB64, bodyB64, sigB64] = parts;
  const expectedSig = crypto
    .createHmac("sha256", secret)
    .update(`${headerB64}.${bodyB64}`)
    .digest("base64url");

  const sigBuf = Buffer.from(sigB64);
  const expBuf = Buffer.from(expectedSig);
  if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
    return null;
  }

  try {
    const parsed = JSON.parse(Buffer.from(bodyB64, "base64url").toString("utf8")) as AuthTokenPayload;
    if (!parsed.sub || !parsed.exp || parsed.exp < Math.floor(Date.now() / 1000)) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export interface AuthenticatedRequest extends Request {
  auth?: AuthTokenPayload;
}

export function requireAuth(jwtSecret: string) {
  return (req: AuthenticatedRequest, res: Response, next: NextFunction): void => {
    const authHeader = req.headers.authorization;
    if (!authHeader || !authHeader.startsWith("Bearer ")) {
      res.status(401).json({ error: "Missing Bearer authorization token" });
      return;
    }
    const token = authHeader.slice("Bearer ".length).trim();
    const verified = verifySessionToken(token, jwtSecret);
    if (!verified) {
      res.status(401).json({ error: "Invalid or expired session token" });
      return;
    }
    req.auth = verified;
    next();
  };
}
