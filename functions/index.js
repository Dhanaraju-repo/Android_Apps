"use strict";

const functions = require("firebase-functions/v1");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getStorage } = require("firebase-admin/storage");
const { onCall, onRequest, HttpsError } = require("firebase-functions/https");
const { defineSecret, defineString } = require("firebase-functions/params");
const { createContentLifecycleFunctions } = require("./contentLifecycle");
const { createTenantPaymentFunctions } = require("./tenantPayments");
const { createSuperAdminAuthFunctions } = require("./superAdminAuth");
const { createCentralizedConfigFunctions } = require("./centralizedConfigs");

const app = initializeApp();
const DEFAULT_FIRESTORE_DB_ID = "(default)";
const configuredDbId = (process.env.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DB_ID).trim();
const db = getFirestore(app, configuredDbId);
const auth = getAuth(app);
const storage = getStorage(app);
const razorpayKeyId = defineSecret("RAZORPAY_KEY_ID");
const razorpayKeySecret = defineSecret("RAZORPAY_KEY_SECRET");
const razorpayTestKeyId = defineSecret("RAZORPAY_TEST_KEY_ID");
const razorpayTestKeySecret = defineSecret("RAZORPAY_TEST_KEY_SECRET");
const razorpayWebhookSecret = defineSecret("RAZORPAY_WEBHOOK_SECRET");
const razorpayTestWebhookSecret = defineSecret("RAZORPAY_TEST_WEBHOOK_SECRET");
const razorpayMode = defineString("RAZORPAY_MODE", { default: "LIVE" });
const cashfreeAppId = defineSecret("CASHFREE_APP_ID");
const cashfreeSecretKey = defineSecret("CASHFREE_SECRET_KEY");
const cashfreeEnv = defineSecret("CASHFREE_ENV");
const cashfreeSandboxAppId = defineSecret("CASHFREE_SANDBOX_APP_ID");
const cashfreeSandboxSecretKey = defineSecret("CASHFREE_SANDBOX_SECRET_KEY");
const cashfreeSandboxEnv = defineSecret("CASHFREE_SANDBOX_ENV");
const cashfreeMode = defineString("CASHFREE_MODE", { default: "PRODUCTION" });
const googlePlayServiceAccountJson = defineSecret("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");
const googlePlayRtdnAudience = defineString("GOOGLE_PLAY_RTDN_AUDIENCE");
const configEncryptionMasterKey = defineSecret("CONFIG_ENCRYPTION_MASTER_KEY");

Object.assign(
  exports,
  createContentLifecycleFunctions({
    functions,
    app,
    storage,
    fieldValue: FieldValue,
    db
  }),
  createTenantPaymentFunctions({
    functions,
    app,
    auth,
    fieldValue: FieldValue,
    db,
    onCall,
    onRequest,
    HttpsError,
    razorpayKeyId,
    razorpayKeySecret,
    razorpayTestKeyId,
    razorpayTestKeySecret,
    razorpayWebhookSecret,
    razorpayTestWebhookSecret,
    razorpayMode,
    cashfreeAppId,
    cashfreeSecretKey,
    cashfreeEnv,
    cashfreeSandboxAppId,
    cashfreeSandboxSecretKey,
    cashfreeSandboxEnv,
    cashfreeMode,
    googlePlayServiceAccountJson,
    googlePlayRtdnAudience
  }),
  createSuperAdminAuthFunctions({
    app,
    auth,
    db,
    onCall,
    HttpsError
  }),
  createCentralizedConfigFunctions({
    db,
    onCall,
    HttpsError,
    encryptionMasterKeySecret: configEncryptionMasterKey
  })
);
