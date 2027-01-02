"use strict";

const functions = require("firebase-functions/v1");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/https");
const { defineSecret, defineString } = require("firebase-functions/params");
const { createContentLifecycleFunctions } = require("./contentLifecycle");
const { createTenantPaymentFunctions } = require("./tenantPayments");
const { createSuperAdminAuthFunctions } = require("./superAdminAuth");
const { createCentralizedConfigFunctions } = require("./centralizedConfigs");
const { createAdminAnalyticsFunctions } = require("./adminAnalytics");
const { createPrivacyPolicyOverrideHandler } = require("./privacyPolicyOverrides");

const app = initializeApp();
const DEFAULT_FIRESTORE_DB_ID = "(default)";
const configuredDbId = (process.env.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DB_ID).trim();
const db = getFirestore(app, configuredDbId);
const auth = getAuth(app);
const googlePlayServiceAccountJson = defineSecret("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");
const googlePlayRtdnAudience = defineString("GOOGLE_PLAY_RTDN_AUDIENCE");
const configEncryptionMasterKey = defineSecret("CONFIG_ENCRYPTION_MASTER_KEY");

Object.assign(
  exports,
  createContentLifecycleFunctions({
    functions,
    app,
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
    app,
    db,
    onCall,
    HttpsError,
    encryptionMasterKeySecret: configEncryptionMasterKey
  }),
  createAdminAnalyticsFunctions({
    db,
    onCall,
    HttpsError
  })
);

exports.getPrivacyPolicyOverride = onRequest(
  createPrivacyPolicyOverrideHandler({ db })
);
