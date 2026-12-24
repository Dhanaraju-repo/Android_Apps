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
const QUESTION_PATH = `apps/${APP_A}/questions/question-1`;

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
