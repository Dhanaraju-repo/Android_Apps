const fs = require("node:fs");
const path = require("node:path");
const { after, before, beforeEach, test } = require("node:test");
const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-multitenant";
const APP_A = "exam-app-a";
const APP_B = "exam-app-b";
const TENANT_A = "tenant-a";
const UID_A = "user-a";
const CENTRAL_PROJECT_ID = "android-apps-001";
const ADMIN_UID = "g8Ze0zZQ43QluZa7wTwARWcmPV33";
const ADMIN_TENANT = "APPSC-Group-2-ll5o9";
const QUESTION_PATH = `apps/${APP_A}/questions/question-1`;
const FREE_QUESTION_PATH = `apps/${APP_A}/questions/question-free`;
const VIP_FALSE_QUESTION_PATH = `apps/${APP_A}/questions/question-vip-false`;
const DRAFT_FREE_QUESTION_PATH = `apps/${APP_A}/questions/question-draft-free`;
const INACTIVE_FREE_QUESTION_PATH = `apps/${APP_A}/questions/question-inactive-free`;
const ROOT_FREE_QUESTION_PATH = "questions/root-free";
const ROOT_VIP_QUESTION_PATH = "questions/root-vip";
const MEDIA_ASSET_PATH = `apps/${APP_A}/media_assets/asset-1`;
const MISLABELED_MEDIA_ASSET_PATH = `apps/${APP_B}/media_assets/asset-mislabeled`;
const TENANT_B = "tenant-b";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(path.join(__dirname, "firestore.rules"), "utf8"),
    },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

async function seedAppAndQuestion() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("tenant_auth_configs").doc(APP_A).set({
      internalAppTenantId: APP_A,
      firebaseAuthTenantId: TENANT_A,
      firebaseProjectId: PROJECT_ID,
    });
    await db.collection("tenant_auth_configs").doc(APP_B).set({
      internalAppTenantId: APP_B,
      firebaseAuthTenantId: TENANT_A,
      firebaseProjectId: PROJECT_ID,
    });
    await db.doc(QUESTION_PATH).set({
      question: "Premium question",
      answer: "Premium answer",
    });
  });
}

async function seedEntitlement({ appId = APP_A, uid = UID_A, expiryTimestamp = Date.now() + 60_000, status = "ACTIVE", isVerified = true } = {}) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("entitlements").doc(`${appId}__${TENANT_A}__${uid}`).set({
      appId,
      userId: uid,
      firebaseAuthTenantId: TENANT_A,
      firebaseProjectId: PROJECT_ID,
      status,
      isVerified,
      expiryTimestamp,
    });
  });
}

function authenticatedContext(uid = UID_A) {
  return testEnv.authenticatedContext(uid, {
    firebase: { tenant: TENANT_A },
  });
}

test("allows an authenticated user with a verified active entitlement to read premium questions", async () => {
  await seedAppAndQuestion();
  await seedEntitlement();

  await assertSucceeds(authenticatedContext().firestore().doc(QUESTION_PATH).get());
});

test("denies premium question reads without authentication", async () => {
  await seedAppAndQuestion();

  await assertFails(testEnv.unauthenticatedContext().firestore().doc(QUESTION_PATH).get());
});

test("denies premium question reads for expired or unverified entitlements", async () => {
  await seedAppAndQuestion();
  await seedEntitlement({ expiryTimestamp: Date.now() - 1 });

  await assertFails(authenticatedContext().firestore().doc(QUESTION_PATH).get());

  await seedEntitlement({ isVerified: false, expiryTimestamp: Date.now() + 60_000 });
  await assertFails(authenticatedContext().firestore().doc(QUESTION_PATH).get());
});

test("denies premium question reads when the entitlement belongs to another app", async () => {
  await seedAppAndQuestion();
  await seedEntitlement({ appId: APP_B });

  await assertFails(authenticatedContext().firestore().doc(QUESTION_PATH).get());
});

async function seedOption1Questions() {
  await seedAppAndQuestion();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(FREE_QUESTION_PATH).set({
      appId: APP_A,
      question: "Free published active question",
      answer: "Free answer",
      status: "published",
      active: true,
      isFree: true,
    });
    await db.doc(VIP_FALSE_QUESTION_PATH).set({
      appId: APP_A,
      question: "VIP question with isFree false",
      answer: "VIP answer",
      status: "published",
      active: true,
      isFree: false,
    });
    await db.doc(DRAFT_FREE_QUESTION_PATH).set({
      appId: APP_A,
      question: "Draft free question",
      answer: "Draft answer",
      status: "draft",
      active: true,
      isFree: true,
    });
    await db.doc(INACTIVE_FREE_QUESTION_PATH).set({
      appId: APP_A,
      question: "Inactive free question",
      answer: "Inactive answer",
      status: "published",
      active: false,
      isFree: true,
    });
    await db.doc(ROOT_FREE_QUESTION_PATH).set({
      appId: APP_A,
      question: "Root free question",
      answer: "Root free answer",
      status: "published",
      active: true,
      isFree: true,
    });
    await db.doc(ROOT_VIP_QUESTION_PATH).set({
      appId: APP_A,
      question: "Root VIP question",
      answer: "Root VIP answer",
      status: "published",
      active: true,
      isFree: false,
    });
  });
}

async function seedCentralSubscription({
  appId = APP_A,
  uid = UID_A,
  firebaseAuthTenantId = TENANT_A,
  firebaseProjectId = PROJECT_ID,
  isProSubscribed = true,
  isSubscriptionCancelled = false,
  subscriptionStatus = "ACTIVE",
  expiresAt = Date.now() + 60_000,
} = {}) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .doc(`examApps/${appId}/users/${uid}/subscription/current`)
      .set({
        appId,
        uid,
        firebaseAuthTenantId,
        firebaseProjectId,
        isProSubscribed,
        isSubscriptionCancelled,
        subscriptionStatus,
        expiresAt,
      });
  });
}

function centralContext(uid = UID_A) {
  return testEnv.authenticatedContext(uid, {
    aud: CENTRAL_PROJECT_ID,
  });
}

function tenantBContext(uid = "user-b") {
  return testEnv.authenticatedContext(uid, {
    firebase: { tenant: TENANT_B },
  });
}

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    firebase: { tenant: ADMIN_TENANT, sign_in_provider: "password" },
  });
}

test("allows signed-in tenant free user to read published active isFree questions and denies VIP questions", async () => {
  await seedOption1Questions();
  const db = authenticatedContext().firestore();

  await assertSucceeds(db.doc(FREE_QUESTION_PATH).get());
  await assertSucceeds(
    db
      .collection(`apps/${APP_A}/questions`)
      .where("status", "==", "published")
      .where("active", "==", true)
      .where("isFree", "==", true)
      .get()
  );
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());
  await assertFails(db.doc(QUESTION_PATH).get());
  await assertFails(db.collection(`apps/${APP_A}/questions`).get());
  await assertSucceeds(db.doc(ROOT_FREE_QUESTION_PATH).get());
  await assertFails(db.doc(ROOT_VIP_QUESTION_PATH).get());
});

test("allows signed-in central-identity free user to read published active isFree questions and denies VIP questions", async () => {
  await seedOption1Questions();
  const db = centralContext().firestore();

  await assertSucceeds(db.doc(FREE_QUESTION_PATH).get());
  await assertSucceeds(
    db
      .collection(`apps/${APP_A}/questions`)
      .where("status", "==", "published")
      .where("active", "==", true)
      .where("isFree", "==", true)
      .get()
  );
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());
  await assertFails(db.doc(QUESTION_PATH).get());
  await assertSucceeds(db.doc(ROOT_FREE_QUESTION_PATH).get());
  await assertFails(db.doc(ROOT_VIP_QUESTION_PATH).get());
});

test("denies unauthenticated users from reading even isFree questions", async () => {
  await seedOption1Questions();
  const db = testEnv.unauthenticatedContext().firestore();

  await assertFails(db.doc(FREE_QUESTION_PATH).get());
  await assertFails(db.doc(ROOT_FREE_QUESTION_PATH).get());
});

test("denies draft or inactive isFree questions for non-admin users", async () => {
  await seedOption1Questions();

  await assertFails(authenticatedContext().firestore().doc(DRAFT_FREE_QUESTION_PATH).get());
  await assertFails(authenticatedContext().firestore().doc(INACTIVE_FREE_QUESTION_PATH).get());
  await assertFails(centralContext().firestore().doc(DRAFT_FREE_QUESTION_PATH).get());
  await assertFails(centralContext().firestore().doc(INACTIVE_FREE_QUESTION_PATH).get());
  await assertSucceeds(adminContext().firestore().doc(DRAFT_FREE_QUESTION_PATH).get());
  await assertSucceeds(adminContext().firestore().doc(INACTIVE_FREE_QUESTION_PATH).get());
});

test("central-identity subscription/current grants VIP read only for matching active non-cancelled app", async () => {
  await seedOption1Questions();
  const db = centralContext().firestore();

  // Active subscription for APP_A unlocks APP_A VIP questions (subcollection + root)
  await seedCentralSubscription({ appId: APP_A, expiresAt: Date.now() + 60_000 });
  await assertSucceeds(db.doc(VIP_FALSE_QUESTION_PATH).get());
  await assertSucceeds(db.doc(ROOT_VIP_QUESTION_PATH).get());
});

test("denies central-identity VIP reads for expired, cancelled, or cross-app subscription/current docs", async () => {
  await seedOption1Questions();
  const db = centralContext().firestore();

  // Expired subscription denies VIP read
  await seedCentralSubscription({ appId: APP_A, expiresAt: Date.now() - 60_000 });
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());
  await assertFails(db.doc(ROOT_VIP_QUESTION_PATH).get());

  // Cancelled subscription denies VIP read
  await seedCentralSubscription({
    appId: APP_A,
    isSubscriptionCancelled: true,
    expiresAt: Date.now() + 60_000,
  });
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());

  // Non-active status denies VIP read
  await seedCentralSubscription({
    appId: APP_A,
    subscriptionStatus: "EXPIRED",
    expiresAt: Date.now() + 60_000,
  });
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());

  // Cross-app subscription for APP_B denies reading APP_A VIP question
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`examApps/${APP_A}/users/${UID_A}/subscription/current`).delete();
  });
  await seedCentralSubscription({ appId: APP_B, expiresAt: Date.now() + 60_000 });
  await assertFails(db.doc(VIP_FALSE_QUESTION_PATH).get());
  await assertFails(db.doc(ROOT_VIP_QUESTION_PATH).get());
});

test("media_assets enforces tenant-isolated reads and admin tenant-matched writes", async () => {
  await seedAppAndQuestion();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(MEDIA_ASSET_PATH).set({
      appId: APP_A,
      tenantId: TENANT_A,
      storagePath: `apps/${APP_A}/media_assets/asset-1.jpg`,
    });
    // Mislabeled asset under APP_B (configured with TENANT_A) carrying TENANT_B
    await db.doc(MISLABELED_MEDIA_ASSET_PATH).set({
      appId: APP_B,
      tenantId: TENANT_B,
      storagePath: `apps/${APP_B}/media_assets/asset-mislabeled.jpg`,
    });
  });

  // Authorized tenant user can read matching asset
  await assertSucceeds(authenticatedContext().firestore().doc(MEDIA_ASSET_PATH).get());

  // Wrong-tenant user denied reading even a mislabeled asset carrying its own tenantId
  await assertFails(tenantBContext().firestore().doc(MISLABELED_MEDIA_ASSET_PATH).get());

  // Central-identity user and unauthenticated user denied reading apps/{appId}/media_assets
  await assertFails(centralContext().firestore().doc(MEDIA_ASSET_PATH).get());
  await assertFails(testEnv.unauthenticatedContext().firestore().doc(MEDIA_ASSET_PATH).get());

  // Non-admin denied writing media_assets
  await assertFails(
    authenticatedContext().firestore().doc(`apps/${APP_A}/media_assets/asset-2`).set({
      appId: APP_A,
      tenantId: TENANT_A,
      storagePath: `apps/${APP_A}/media_assets/asset-2.jpg`,
    })
  );

  // Admin allowed with matching configured tenantId and denied with mismatched tenantId
  await assertSucceeds(
    adminContext().firestore().doc(`apps/${APP_A}/media_assets/asset-admin-ok`).set({
      appId: APP_A,
      tenantId: TENANT_A,
      storagePath: `apps/${APP_A}/media_assets/asset-admin-ok.jpg`,
    })
  );
  await assertFails(
    adminContext().firestore().doc(`apps/${APP_A}/media_assets/asset-admin-bad-tenant`).set({
      appId: APP_A,
      tenantId: TENANT_B,
      storagePath: `apps/${APP_A}/media_assets/asset-admin-bad-tenant.jpg`,
    })
  );
});
