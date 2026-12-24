import "dotenv/config";
import { randomUUID } from "node:crypto";
import express from "express";
import {
  isValidRazorpaySignature,
  normalizeCashfreeEnvironment,
  readCustomer,
} from "./validation.js";

const app = express();
const port = Number(process.env.PORT ?? 3000);
const paymentMode = process.env.PAYMENT_MODE ?? "sandbox";
const cashfreeEnvironment = normalizeCashfreeEnvironment(
  process.env.CASHFREE_ENV ?? "sandbox",
);
const amountPaise = Number(process.env.PAYMENT_AMOUNT_PAISE ?? 10000);
const cashfreeApiVersion = "2026-01-01";

if (!Number.isSafeInteger(port) || port < 1 || port > 65535) {
  throw new Error("PORT must be a valid TCP port.");
}
if (!Number.isSafeInteger(amountPaise) || amountPaise < 100) {
  throw new Error("PAYMENT_AMOUNT_PAISE must be an integer of at least 100.");
}
if (!["sandbox", "production"].includes(paymentMode)) {
  throw new Error("PAYMENT_MODE must be sandbox or production.");
}

app.disable("x-powered-by");
app.use(express.json({ limit: "16kb" }));

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

function requiredEnv(name) {
  const value = process.env[name]?.trim();
  if (!value || value.includes("replace_me")) {
    throw new HttpError(503, `${name} is not configured on the backend.`);
  }
  return value;
}

function checkRazorpayKeyMode(keyId) {
  const expectedPrefix = paymentMode === "sandbox" ? "rzp_test_" : "rzp_live_";
  if (!keyId.startsWith(expectedPrefix)) {
    throw new HttpError(
      503,
      `RAZORPAY_KEY_ID must use the ${paymentMode} key for PAYMENT_MODE=${paymentMode}.`,
    );
  }
}

function cashfreeBaseUrl() {
  return cashfreeEnvironment === "sandbox"
    ? "https://sandbox.cashfree.com/pg"
    : "https://api.cashfree.com/pg";
}

async function providerJson(url, options) {
  const response = await fetch(url, options);
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    const error = new Error(`Payment provider returned HTTP ${response.status}.`);
    error.status = 502;
    throw error;
  }
  if (!body || typeof body !== "object") {
    throw new HttpError(502, "Payment provider returned an invalid response.");
  }
  return body;
}

function razorpayAuth(keyId, keySecret) {
  return `Basic ${Buffer.from(`${keyId}:${keySecret}`).toString("base64")}`;
}

function cashfreeHeaders() {
  return {
    "x-client-id": requiredEnv("CASHFREE_APP_ID"),
    "x-client-secret": requiredEnv("CASHFREE_SECRET_KEY"),
    "x-api-version": cashfreeApiVersion,
    "content-type": "application/json",
    accept: "application/json",
  };
}

app.get("/health", (_request, response) => {
  response.json({ status: "ok", mode: paymentMode });
});

app.post("/api/payments/razorpay/orders", async (_request, response, next) => {
  try {
    const keyId = requiredEnv("RAZORPAY_KEY_ID");
    const keySecret = requiredEnv("RAZORPAY_KEY_SECRET");
    checkRazorpayKeyMode(keyId);

    const order = await providerJson("https://api.razorpay.com/v1/orders", {
      method: "POST",
      headers: {
        authorization: razorpayAuth(keyId, keySecret),
        "content-type": "application/json",
      },
      body: JSON.stringify({
        amount: amountPaise,
        currency: "INR",
        receipt: randomUUID().replaceAll("-", ""),
      }),
    });

    if (
      typeof order.id !== "string" ||
      order.amount !== amountPaise ||
      order.currency !== "INR"
    ) {
      throw new HttpError(502, "Razorpay returned an unexpected order.");
    }

    response.status(201).json({
      orderId: order.id,
      keyId,
      amount: order.amount,
      currency: order.currency,
    });
  } catch (error) {
    next(error);
  }
});

app.post("/api/payments/razorpay/verify", async (request, response, next) => {
  try {
    const keyId = requiredEnv("RAZORPAY_KEY_ID");
    const keySecret = requiredEnv("RAZORPAY_KEY_SECRET");
    checkRazorpayKeyMode(keyId);

    const { orderId, paymentId, signature } = request.body ?? {};
    if (
      !isValidRazorpaySignature(orderId, paymentId, signature, keySecret)
    ) {
      throw new HttpError(400, "Razorpay payment signature is invalid.");
    }

    const payment = await providerJson(
      `https://api.razorpay.com/v1/payments/${encodeURIComponent(paymentId)}`,
      {
        headers: { authorization: razorpayAuth(keyId, keySecret) },
      },
    );

    const paid =
      payment.order_id === orderId &&
      payment.amount === amountPaise &&
      payment.currency === "INR" &&
      payment.status === "captured";
    response.json({
      verified: paid,
      status: typeof payment.status === "string" ? payment.status : "unknown",
    });
  } catch (error) {
    next(error);
  }
});

app.post("/api/payments/cashfree/orders", async (request, response, next) => {
  try {
    const customer = readCustomer(request.body?.customer);
    const orderId = `order_${randomUUID().replaceAll("-", "")}`;
    const order = await providerJson(`${cashfreeBaseUrl()}/orders`, {
      method: "POST",
      headers: cashfreeHeaders(),
      body: JSON.stringify({
        order_id: orderId,
        order_amount: amountPaise / 100,
        order_currency: "INR",
        customer_details: {
          customer_id: `customer_${randomUUID().replaceAll("-", "")}`,
          customer_name: customer.name,
          customer_email: customer.email,
          customer_phone: customer.phone,
        },
      }),
    });

    if (
      order.order_id !== orderId ||
      typeof order.payment_session_id !== "string" ||
      order.order_amount !== amountPaise / 100 ||
      order.order_currency !== "INR"
    ) {
      throw new HttpError(502, "Cashfree returned an unexpected order.");
    }

    response.status(201).json({
      orderId,
      paymentSessionId: order.payment_session_id,
      environment: cashfreeEnvironment === "sandbox" ? "SANDBOX" : "PRODUCTION",
    });
  } catch (error) {
    next(error);
  }
});

app.post("/api/payments/cashfree/verify", async (request, response, next) => {
  try {
    const { orderId } = request.body ?? {};
    if (
      typeof orderId !== "string" ||
      !/^order_[A-Za-z0-9]+$/.test(orderId)
    ) {
      throw new HttpError(400, "A valid Cashfree orderId is required.");
    }

    const order = await providerJson(
      `${cashfreeBaseUrl()}/orders/${encodeURIComponent(orderId)}`,
      { headers: cashfreeHeaders() },
    );

    const paid =
      order.order_id === orderId &&
      order.order_amount === amountPaise / 100 &&
      order.order_currency === "INR" &&
      order.order_status === "PAID";
    response.json({
      verified: paid,
      status: typeof order.order_status === "string" ? order.order_status : "unknown",
    });
  } catch (error) {
    next(error);
  }
});

app.use((error, _request, response, _next) => {
  const status = Number.isInteger(error.status) ? error.status : 500;
  if (status >= 500) {
    console.error(error.message);
  }
  response.status(status).json({
    error: status === 500 ? "Payment request failed." : error.message,
  });
});

app.listen(port, () => {
  console.log(`Payments API listening on port ${port} (${paymentMode}).`);
});
