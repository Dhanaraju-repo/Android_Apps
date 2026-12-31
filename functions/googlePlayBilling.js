"use strict";

const crypto = require("crypto");
const { GoogleAuth, OAuth2Client } = require("google-auth-library");

const ANDROID_PUBLISHER_SCOPE =
  "https://www.googleapis.com/auth/androidpublisher";
const ANDROID_PUBLISHER_BASE =
  "https://androidpublisher.googleapis.com/androidpublisher/v3";

function parseServiceAccountJson(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("Google Play service account credentials are not configured.");
  }
  let credentials;
  try {
    credentials = JSON.parse(value);
  } catch {
    throw new Error("Google Play service account credentials are invalid.");
  }
  if (
    !credentials ||
    typeof credentials.client_email !== "string" ||
    !credentials.client_email ||
    typeof credentials.private_key !== "string" ||
    !credentials.private_key
  ) {
    throw new Error("Google Play service account credentials are incomplete.");
  }
  return credentials;
}

function createGooglePlayApiClient(serviceAccountJson) {
  const credentials = parseServiceAccountJson(serviceAccountJson);
  const auth = new GoogleAuth({
    credentials,
    scopes: [ANDROID_PUBLISHER_SCOPE],
  });

  return {
    async getSubscription(packageName, purchaseToken) {
      const client = await auth.getClient();
      const url =
        `${ANDROID_PUBLISHER_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;
      const response = await client.request({ url, method: "GET" });
      return response.data;
    },

    async getSubscriptionProduct(packageName, productId) {
      const client = await auth.getClient();
      const url =
        `${ANDROID_PUBLISHER_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/subscriptions/${encodeURIComponent(productId)}`;
      const response = await client.request({ url, method: "GET" });
      return response.data;
    },

    async getSubscriptionBasePlan(packageName, productId, basePlanId) {
      const client = await auth.getClient();
      const url =
        `${ANDROID_PUBLISHER_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/subscriptions/${encodeURIComponent(productId)}` +
        `/basePlans/${encodeURIComponent(basePlanId)}`;
      const response = await client.request({ url, method: "GET" });
      return response.data;
    },

    async getSubscriptionOffer(packageName, productId, basePlanId, offerId) {
      const client = await auth.getClient();
      const url =
        `${ANDROID_PUBLISHER_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/subscriptions/${encodeURIComponent(productId)}` +
        `/basePlans/${encodeURIComponent(basePlanId)}` +
        `/offers/${encodeURIComponent(offerId)}`;
      const response = await client.request({ url, method: "GET" });
      return response.data;
    },

    async acknowledgeSubscription(packageName, productId, purchaseToken) {
      const client = await auth.getClient();
      const url =
        `${ANDROID_PUBLISHER_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/purchases/subscriptions/${encodeURIComponent(productId)}` +
        `/tokens/${encodeURIComponent(purchaseToken)}:acknowledge`;
      await client.request({ url, method: "POST", data: {} });
    },
  };
}

function getLineItemForProduct(subscription, productId) {
  const items = Array.isArray(subscription && subscription.lineItems)
    ? subscription.lineItems
    : [];
  return items.find((item) => item && item.productId === productId) || null;
}

function getBasePlanId(lineItem) {
  if (!lineItem) return "";
  if (typeof lineItem.basePlanId === "string") {
    return lineItem.basePlanId;
  }
  const offerDetails = lineItem.offerDetails;
  return offerDetails && typeof offerDetails.basePlanId === "string"
    ? offerDetails.basePlanId
    : "";
}

function getOfferId(lineItem) {
  const offerDetails = lineItem && lineItem.offerDetails;
  return offerDetails && typeof offerDetails.offerId === "string"
    ? offerDetails.offerId
    : "";
}

function parseExpiryTimestamp(value) {
  if (typeof value !== "string" || !value.trim()) return 0;
  const parsed = Date.parse(value);
  return Number.isFinite(parsed) ? parsed : 0;
}

function normalizeSubscriptionState(value) {
  const state = typeof value === "string" ? value.trim().toUpperCase() : "";
  if (state === "SUBSCRIPTION_STATE_ACTIVE") return "ACTIVE";
  if (state === "SUBSCRIPTION_STATE_IN_GRACE_PERIOD") return "IN_GRACE_PERIOD";
  if (state === "SUBSCRIPTION_STATE_ON_HOLD") return "ON_HOLD";
  if (state === "SUBSCRIPTION_STATE_CANCELED") return "CANCELED";
  if (state === "SUBSCRIPTION_STATE_EXPIRED") return "EXPIRED";
  if (state === "SUBSCRIPTION_STATE_PAUSED") return "PAUSED";
  if (state === "SUBSCRIPTION_STATE_PENDING") return "PENDING";
  if (state === "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED") return "PENDING_PURCHASE_CANCELED";
  if (state === "SUBSCRIPTION_STATE_REVOKED") return "REVOKED";
  return "";
}

function purchaseTokenHash(purchaseToken) {
  return crypto.createHash("sha256").update(purchaseToken).digest("hex");
}

function parsePubSubMessage(data) {
  if (typeof data !== "string" || !data) {
    throw new Error("Pub/Sub message data is missing.");
  }
  let decoded;
  try {
    decoded = Buffer.from(data, "base64").toString("utf8");
  } catch {
    throw new Error("Pub/Sub message data is invalid.");
  }
  try {
    return JSON.parse(decoded);
  } catch {
    throw new Error("Pub/Sub message data is not valid JSON.");
  }
}

function createGooglePlayRtdnVerifier(audience, expectedEmail = "") {
  const client = new OAuth2Client();
  const normalizedExpectedEmail = typeof expectedEmail === "string" ? expectedEmail.trim().toLowerCase() : "";
  return async (token) => {
    if (typeof token !== "string" || !token.trim()) {
      throw new Error("Pub/Sub authorization token is missing.");
    }
    const ticket = await client.verifyIdToken({
      idToken: token,
      audience,
    });
    const payload = ticket.getPayload();
    if (!payload || payload.email_verified !== true) {
      throw new Error("Pub/Sub authorization token is invalid.");
    }
    if (
      normalizedExpectedEmail &&
      String(payload.email || "").trim().toLowerCase() !== normalizedExpectedEmail
    ) {
      throw new Error("Pub/Sub authorization token service account mismatch.");
    }
    return payload;
  };
}

module.exports = {
  createGooglePlayApiClient,
  createGooglePlayRtdnVerifier,
  getBasePlanId,
  getLineItemForProduct,
  getOfferId,
  normalizeSubscriptionState,
  parseExpiryTimestamp,
  parsePubSubMessage,
  purchaseTokenHash,
};
