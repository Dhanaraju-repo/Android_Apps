"use strict";

const functions = require("firebase-functions/v1");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getStorage } = require("firebase-admin/storage");
const { onCall, onRequest, HttpsError } = require("firebase-functions/https");
const { defineSecret } = require("firebase-functions/params");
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
const razorpayWebhookSecret = defineSecret("RAZORPAY_WEBHOOK_SECRET");
const cashfreeAppId = defineSecret("CASHFREE_APP_ID");
const cashfreeSecretKey = defineSecret("CASHFREE_SECRET_KEY");
const cashfreeEnv = defineSecret("CASHFREE_ENV");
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
    razorpayWebhookSecret,
    cashfreeAppId,
    cashfreeSecretKey,
    cashfreeEnv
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
