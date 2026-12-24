"use strict";

const crypto = require("node:crypto");

const CASHFREE_API_VERSION = "2026-01-01";

function normalizeCashfreeEnvironment(value) {
  const environment = typeof value === "string" ? value.trim().toLowerCase() : "";
  if (environment === "sandbox" || environment === "test") return "sandbox";
  if (["production", "prod", "live"].includes(environment)) return "production";
  throw new Error("CASHFREE_ENV must identify sandbox or production.");
}

function cashfreeApiBaseUrl(environment) {
  return normalizeCashfreeEnvironment(environment) === "sandbox"
    ? "https://sandbox.cashfree.com/pg"
    : "https://api.cashfree.com/pg";
}

function toPaise(value) {
  const amount = typeof value === "number" ? value : Number(value);
  if (!Number.isFinite(amount) || amount <= 0) return null;
  const paise = Math.round(amount * 100);
  if (!Number.isSafeInteger(paise) || Math.abs(amount * 100 - paise) > 1e-7) {
    return null;
  }
  return paise;
}

function calculateSubscriptionPeriod(now, existingExpiry, durationDays) {
  if (
    !Number.isSafeInteger(now) ||
    !Number.isFinite(existingExpiry) ||
    !Number.isInteger(durationDays) ||
    durationDays < 1 ||
    durationDays > 3650
  ) {
    throw new Error("Subscription duration is invalid.");
  }
  const startDate = Math.max(now, existingExpiry);
  return {
    startDate,
    expiryTimestamp: startDate + durationDays * 24 * 60 * 60 * 1000,
  };
}

function verifyCashfreeWebhookSignature(secret, rawBody, timestamp, signature) {
  if (
    typeof secret !== "string" ||
    !secret ||
    !(Buffer.isBuffer(rawBody) || typeof rawBody === "string") ||
    !/^\d{10,16}$/.test(timestamp || "") ||
    !/^[A-Za-z0-9+/]{43}=$/.test(signature || "")
  ) {
    return false;
  }

  const expected = crypto
    .createHmac("sha256", secret)
    .update(timestamp)
    .update(rawBody)
    .digest();
  const supplied = Buffer.from(signature, "base64");
  return supplied.length === expected.length && crypto.timingSafeEqual(supplied, expected);
}

async function cashfreeRequest({
  appId,
  secret,
  environment,
  method = "GET",
  path,
  body,
  idempotencyKey,
  fetchImpl = globalThis.fetch,
}) {
  if (
    typeof appId !== "string" ||
    !appId.trim() ||
    typeof secret !== "string" ||
    !secret ||
    typeof path !== "string" ||
    !path.startsWith("/") ||
    path.includes("..") ||
    typeof fetchImpl !== "function" ||
    !["GET", "POST"].includes(method)
  ) {
    throw new Error("Cashfree request configuration is invalid.");
  }

  const headers = {
    "x-client-id": appId,
    "x-client-secret": secret,
    "x-api-version": CASHFREE_API_VERSION,
    accept: "application/json",
  };
  if (body !== undefined) headers["content-type"] = "application/json";
  if (idempotencyKey) headers["x-idempotency-key"] = idempotencyKey;

  const response = await fetchImpl(`${cashfreeApiBaseUrl(environment)}${path}`, {
    method,
    headers,
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
  let responseBody;
  try {
    responseBody = await response.json();
  } catch {
    throw new Error("Cashfree returned an invalid response.");
  }
  if (!response.ok) {
    throw new Error(`Cashfree API request failed with HTTP ${response.status}.`);
  }
  if (!responseBody || typeof responseBody !== "object") {
    throw new Error("Cashfree returned an invalid response.");
  }
  return responseBody;
}

function readCashfreeCustomer(value) {
  const name = typeof value?.name === "string" ? value.name.trim() : "";
  const email = typeof value?.email === "string" ? value.email.trim() : "";
  const phone = typeof value?.phone === "string" ? value.phone.trim() : "";
  if (!name || name.length > 100) {
    throw new Error("Enter a name of 1 to 100 characters.");
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 254) {
    throw new Error("Enter a valid email address.");
  }
  if (!/^\+?[1-9]\d{9,14}$/.test(phone)) {
    throw new Error("Enter a valid phone number, including the country code.");
  }
  return { name, email, phone };
}

module.exports = {
  CASHFREE_API_VERSION,
  calculateSubscriptionPeriod,
  cashfreeApiBaseUrl,
  cashfreeRequest,
  normalizeCashfreeEnvironment,
  readCashfreeCustomer,
  toPaise,
  verifyCashfreeWebhookSignature,
};
