# Android payments demo

This workspace contains a native Kotlin Android demo and a Node.js/Express
backend for Razorpay and Cashfree. The local demo starts in sandbox mode.
Payment orders are created by the backend, and payment results are verified
server-side with the corresponding gateway.

The Android demo currently calls the local Express API; it is not wired to the
production Firebase tenant-authenticated payment functions. Do not use the demo
API as a production entitlement service.

## Backend

Requirements: Node.js 22 or newer.

1. Copy `backend/.env.example` to `backend/.env`.
2. Add sandbox credentials from the Razorpay and Cashfree merchant dashboards.
3. From `backend/`, run `npm install` and then `npm start`.

`PAYMENT_MODE` selects the Razorpay endpoint and `CASHFREE_ENV` independently
selects the Cashfree endpoint. Both default to sandbox for this local demo.

The demo charges a fixed amount configured by `PAYMENT_AMOUNT_PAISE` on the
backend (default: 10000 paise / INR 100). Do not accept client-supplied prices
for real products; load the price from a trusted product/order record instead.

## Android

Open the `android/` directory in Android Studio or VS Code with the Android
and Gradle extensions. The default API URL (`http://10.0.2.2:3000`) works for
the Android emulator when the backend runs on the same computer.

For a physical device, set the backend URL to a reachable HTTPS address (or a
local development address on your LAN) with the Gradle property
`-PpaymentsApiBaseUrl=https://your-backend.example`. Debug builds permit local
HTTP for development; release builds do not.

## Before going live

- Replace sandbox credentials with production credentials only in the backend
  secret store; never put API secrets in the Android app.
- Add authentication, durable order/payment storage, idempotent webhook
  handling, and business-specific fulfillment before accepting live payments.
- Make the backend derive prices and customer/order ownership from trusted
  records. The fixed-price demo does not implement a product catalog or user
  authentication.
- Test failed, cancelled, pending, duplicate, and delayed payment events.

The Android SDKs and server-side API sequence follow the providers' official
guides:
[Razorpay Android Standard Checkout](https://razorpay.com/docs/payments/payment-gateway/android-integration/standard/)
and [Cashfree Android Integration](https://www.cashfree.com/docs/payments/online/mobile/android).
