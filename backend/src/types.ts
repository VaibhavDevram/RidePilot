export type SubscriptionTier = "NONE" | "PASS_24H" | "WEEKLY" | "MONTHLY";

export type PaidSubscriptionTier = "PASS_24H" | "WEEKLY" | "MONTHLY";

export type PaymentStatus = "INITIATED" | "PENDING" | "VERIFIED" | "FAILED";

export interface DriverRecord {
  id: string;
  phoneNumber: string;
  linkedGmail: string | null;
  fullName: string;
  stateName: string;
  cityName: string;
  workingCategories: string[];
  preferredLanguage: "en" | "hi" | "mr";
  subscriptionTier: SubscriptionTier;
  subscriptionValidUntilMillis: number | null;
  createdAtMillis: number;
  updatedAtMillis: number;
}

export interface SubscriptionPlan {
  tier: PaidSubscriptionTier;
  title: string;
  durationHours: number;
  priceRupees: number;
}

export interface PaymentTransaction {
  orderId: string;
  driverId: string;
  tier: PaidSubscriptionTier;
  amountRupees: number;
  upiAppPackage: string;
  gatewayProvider: string;
  gatewayOrderId: string | null;
  gatewayReferenceId: string | null;
  status: PaymentStatus;
  webhookVerified: boolean;
  createdAtMillis: number;
  updatedAtMillis: number;
}

export interface RideSyncItem {
  localId: number;
  platform: string;
  serviceCategory: string;
  fareRupees: number;
  distanceKm: number;
  pickupDistanceKm: number;
  durationMinutes: number;
  status: string;
  pickupArea: string;
  dropArea: string;
  notes: string;
  source: string;
  verifiedCapture: boolean;
  createdAtMillis: number;
}

export type OtpChannel = "PHONE" | "EMAIL";
export type OtpPurpose = "LOGIN" | "CHANGE_OLD" | "CHANGE_NEW";

export interface BackendRepository {
  readonly backendEngineName: string;
  init(): Promise<void>;
  close?(): Promise<void>;
  saveOtpChallenge(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    expiresAtMillis: number
  ): Promise<void>;
  verifyAndConsumeOtp(
    target: string,
    channel: OtpChannel,
    purpose: OtpPurpose,
    codeHash: string,
    nowMillis: number
  ): Promise<boolean>;

  findDriverByPhone(phoneNumber: string): Promise<DriverRecord | null>;
  findDriverByGmail(gmail: string): Promise<DriverRecord | null>;
  findDriverById(driverId: string): Promise<DriverRecord | null>;
  createDriverWithPhone(phoneNumber: string, language: "en" | "hi" | "mr"): Promise<DriverRecord>;
  linkGmailToDriver(driverId: string, gmail: string): Promise<DriverRecord>;
  updateDriverProfile(
    driverId: string,
    fullName: string,
    stateName: string,
    cityName: string,
    workingCategories: string[],
    preferredLanguage: "en" | "hi" | "mr"
  ): Promise<DriverRecord>;
  updateDriverPhone(driverId: string, newPhone: string): Promise<DriverRecord>;
  updateDriverGmail(driverId: string, newGmail: string): Promise<DriverRecord>;
  upsertAdminDriver(params: {
    phoneNumber: string;
    preferredLanguage: "en" | "hi" | "mr";
    validUntilMillis: number;
  }): Promise<DriverRecord>;

  getSubscriptionPlans(): Promise<SubscriptionPlan[]>;
  createPaymentOrder(
    driverId: string,
    orderId: string,
    tier: PaidSubscriptionTier,
    amountRupees: number,
    upiAppPackage: string,
    gatewayProvider?: string,
    gatewayOrderId?: string | null
  ): Promise<PaymentTransaction>;
  findPaymentByOrderId(orderId: string): Promise<PaymentTransaction | null>;
  findPaymentByGatewayReferenceId(refId: string): Promise<PaymentTransaction | null>;
  listPaymentsByDriver(driverId: string): Promise<PaymentTransaction[]>;
  markPaymentFailed(orderId: string, gatewayReferenceId?: string | null): Promise<PaymentTransaction | null>;
  markPaymentVerifiedAndActivateSubscription(
    orderId: string,
    gatewayReferenceId: string,
    durationHours: number,
    nowMillis: number
  ): Promise<{ transaction: PaymentTransaction; driver: DriverRecord }>;

  upsertRides(driverId: string, rides: RideSyncItem[]): Promise<number>;
}
