"use strict";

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

module.exports = {
  calculateSubscriptionPeriod,
  toPaise,
};
