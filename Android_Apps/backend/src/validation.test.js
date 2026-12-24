import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import test from "node:test";
import {
  isValidRazorpaySignature,
  normalizeCashfreeEnvironment,
  readCustomer,
  safeHexEqual,
} from "./validation.js";

test("accepts valid customer details and normalizes whitespace", () => {
  assert.deepEqual(
    readCustomer({
      name: "  Alex Doe ",
      email: " alex@example.com ",
      phone: "+919876543210",
    }),
    {
      name: "Alex Doe",
      email: "alex@example.com",
      phone: "+919876543210",
    },
  );
});

test("rejects malformed customer details", () => {
  assert.throws(
    () => readCustomer({ name: "Alex", email: "bad", phone: "123" }),
    /valid email/,
  );
});

test("checks Razorpay payment signatures against the expected order", () => {
  const secret = "test-secret";
  const orderId = "order_123ABC";
  const paymentId = "pay_456DEF";
  const signature = createHmac("sha256", secret)
    .update(`${orderId}|${paymentId}`)
    .digest("hex");

  assert.equal(
    isValidRazorpaySignature(orderId, paymentId, signature, secret),
    true,
  );
  assert.equal(
    isValidRazorpaySignature("order_other", paymentId, signature, secret),
    false,
  );
  assert.equal(
    isValidRazorpaySignature(orderId, paymentId, "not-a-signature", secret),
    false,
  );
});

test("compares only equal-length valid hexadecimal signatures", () => {
  assert.equal(safeHexEqual("deadbeef", "DEADBEEF"), true);
  assert.equal(safeHexEqual("deadbeef", "deadbe"), false);
  assert.equal(safeHexEqual("xyz", "xyz"), false);
});

test("normalizes Cashfree environment independently from Razorpay mode", () => {
  assert.equal(normalizeCashfreeEnvironment("sandbox"), "sandbox");
  assert.equal(normalizeCashfreeEnvironment("test"), "sandbox");
  assert.equal(normalizeCashfreeEnvironment("production"), "production");
  assert.equal(normalizeCashfreeEnvironment("live"), "production");
  assert.throws(() => normalizeCashfreeEnvironment("staging"), /CASHFREE_ENV/);
});
