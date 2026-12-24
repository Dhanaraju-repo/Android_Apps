"use strict";

const functions = require("firebase-functions");
const admin = require("firebase-admin");
const { getFirestore } = require("firebase-admin/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { createContentLifecycleFunctions } = require("./contentLifecycle");
const { createTenantPaymentFunctions } = require("./tenantPayments");
const { createSuperAdminAuthFunctions } = require("./superAdminAuth");
const { createCentralizedConfigFunctions } = require("./centralizedConfigs");

const app = admin.initializeApp();
const DEFAULT_FIRESTORE_DB_ID = "(default)";
const configuredDbId = (process.env.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DB_ID).trim();
const db = getFirestore(app, configuredDbId);
const razorpayKeyId = defineSecret("RAZORPAY_KEY_ID");
const razorpayKeySecret = defineSecret("RAZORPAY_KEY_SECRET");
const razorpayWebhookSecret = defineSecret("RAZORPAY_WEBHOOK_SECRET");
const cashfreeAppId = defineSecret("CASHFREE_APP_ID");
const cashfreeSecretKey = defineSecret("CASHFREE_SECRET_KEY");
const cashfreeEnv = defineSecret("CASHFREE_ENV");
const configEncryptionMasterKey = defineSecret("CONFIG_ENCRYPTION_MASTER_KEY");

Object.assign(
  exports,
  createContentLifecycleFunctions({ functions, admin, db }),
  createTenantPaymentFunctions({
    functions,
    admin,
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
    admin,
    db,
    onCall,
    HttpsError
  }),
  createCentralizedConfigFunctions({
    admin,
    db,
    onCall,
    HttpsError,
    encryptionMasterKeySecret: configEncryptionMasterKey
  })
);
