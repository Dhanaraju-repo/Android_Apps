import { createHmac, timingSafeEqual } from "node:crypto";

export function readCustomer(value) {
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

export function safeHexEqual(expected, actual) {
  if (
    typeof expected !== "string" ||
    typeof actual !== "string" ||
    !/^[a-f\d]+$/i.test(expected) ||
    !/^[a-f\d]+$/i.test(actual)
  ) {
    return false;
  }

  const expectedBuffer = Buffer.from(expected, "hex");
  const actualBuffer = Buffer.from(actual, "hex");
  return (
    expectedBuffer.length === actualBuffer.length &&
    timingSafeEqual(expectedBuffer, actualBuffer)
  );
}

export function isValidRazorpaySignature(orderId, paymentId, signature, secret) {
  if (
    typeof orderId !== "string" ||
    typeof paymentId !== "string" ||
    typeof signature !== "string" ||
    !/^order_[A-Za-z0-9]+$/.test(orderId) ||
    !/^pay_[A-Za-z0-9]+$/.test(paymentId)
  ) {
    return false;
  }

  const expected = createHmac("sha256", secret)
    .update(`${orderId}|${paymentId}`)
    .digest("hex");
  return safeHexEqual(expected, signature);
}

export function normalizeCashfreeEnvironment(value) {
  const environment = typeof value === "string" ? value.trim().toLowerCase() : "";
  if (environment === "sandbox" || environment === "test") return "sandbox";
  if (["production", "prod", "live"].includes(environment)) return "production";
  throw new Error("CASHFREE_ENV must identify sandbox or production.");
}
