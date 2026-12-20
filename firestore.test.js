const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
let unconfiguredEnv;
let productionEnv;
const PROJECT_ID = process.env.GCLOUD_PROJECT || process.env.GCP_PROJECT || "demo-multitenant";
const UNCONFIGURED_PROJECT_ID = `${PROJECT_ID}-unconfigured`;
const PRODUCTION_PROJECT_ID = "test-firebase-project";
const PRODUCTION_ADMIN_UID = "3XhAxWtS5tQcJsST6szBolzWNp42";
const PRODUCTION_ADMIN_TENANT_ID = "APPSC-Group-2-ll5o9";
const SINGLE_ADMIN_UID = "single_admin_uid_001";
const OTHER_UID = "unauthorized_user_999";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const registry = require("./cloudflare-worker/src/app-registry.json");
const APPSC_APP_ID = "andhra-pradesh-appsc-group-2-en";
const DSC_APP_ID = "andhra-pradesh-ap-dsc-en";
const APPSC_FIREBASE_TENANT_ID = "tn-andhra-pradesh-appsc-group-2-en";
const DSC_FIREBASE_TENANT_ID = "tn-andhra-pradesh-ap-dsc-en";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const productionRules = fs.readFileSync("./firestore.rules", "utf8");
  assert.ok(
    productionRules.includes("function authorizedAdminUid()"),
    "Production rules must declare deployment-time authorizedAdminUid()"
  );
  assert.ok(
    productionRules.includes(`return '${PRODUCTION_ADMIN_UID}';`),
    "Production rules must configure the verified Single Admin UID"
  );
  assert.ok(
    !productionRules.includes("token.admin == true") && !productionRules.includes("token.superAdmin == true"),
    "Production rules must not rely on custom claims admin/superAdmin"
  );

  // Verbatim production rules (real deployed Admin UID)
  productionEnv = await initializeTestEnvironment({
    projectId: PRODUCTION_PROJECT_ID,
    firestore: {
      rules: productionRules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });

  // Unconfigured rules (explicitly blank UID '') to verify fail-closed default
  const blankUidRules = productionRules.replace(
    /function authorizedAdminUid\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function authorizedAdminUid() {\n      return '';\n    }`
  ).replace(
    /function authorizedAdminTenantId\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function authorizedAdminTenantId() {\n      return '${APPSC_FIREBASE_TENANT_ID}';\n    }`
  ).replace(
    /function centralIdentityProjectId\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function centralIdentityProjectId() {\n      return '${PROJECT_ID}';\n    }`
  );
  unconfiguredEnv = await initializeTestEnvironment({
    projectId: UNCONFIGURED_PROJECT_ID,
    firestore: {
      rules: blankUidRules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });

  // Configured rules simulating test fixture Admin UID
  const configuredRules = productionRules.replace(
    /function authorizedAdminUid\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function authorizedAdminUid() {\n      return '${SINGLE_ADMIN_UID}';\n    }`
  ).replace(
    /function authorizedAdminTenantId\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function authorizedAdminTenantId() {\n      return '${APPSC_FIREBASE_TENANT_ID}';\n    }`
  ).replace(
    /function centralIdentityProjectId\(\)\s*\{\s*return '[^']*';\s*\}/,
    `function centralIdentityProjectId() {\n      return '${PROJECT_ID}';\n    }`
  );
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: configuredRules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
  if (unconfiguredEnv) {
    await unconfiguredEnv.cleanup();
  }
  if (productionEnv) {
    await productionEnv.cleanup();
  }
});

async function seedTenantConfigs(env, projectId) {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("tenant_auth_configs").doc(APPSC_APP_ID).set({
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: projectId,
    });
    await db.collection("tenant_auth_configs").doc(DSC_APP_ID).set({
      internalAppTenantId: DSC_APP_ID,
      firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID,
      firebaseProjectId: projectId,
    });
  });
}

beforeEach(async () => {
  if (testEnv) {
    await seedTenantConfigs(testEnv, PROJECT_ID);
  }
  if (unconfiguredEnv) {
    await seedTenantConfigs(unconfiguredEnv, UNCONFIGURED_PROJECT_ID);
  }
});

test("Blank deployment-time authorizedAdminUid fails closed even for accounts with spoofed custom claims", async () => {
  const claimedAdminDb = unconfiguredEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    admin: true,
    superAdmin: true,
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  await assertFails(
    claimedAdminDb.collection("apps").doc(APPSC_APP_ID).collection("posters").doc("p_fail").set({
      id: "p_fail",
      appId: APPSC_APP_ID,
      title: "Fail Closed",
    })
  );
  await assertFails(
    claimedAdminDb.collection("app_configurations").doc("google_one_tap_auth_settings").set({
      google_one_tap_enabled: true,
    })
  );
});

test("Central identity profile writes require the same UID and exact app path across all 270 apps", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID, {
    aud: PROJECT_ID,
    firebase: { sign_in_provider: "password" },
  }).firestore();

  assert.equal(registry.apps.length, 270);
  for (const app of registry.apps) {
    const profileRef = db.collection("examApps").doc(app.appId)
      .collection("users").doc(ALICE_UID)
      .collection("profile").doc("main");
    await assertSucceeds(profileRef.set({
      appId: app.appId,
      uid: ALICE_UID,
      name: "Shared Central Student",
    }));
    await assertSucceeds(profileRef.get());
  }

  const wrongUidRef = db.collection("examApps").doc(registry.apps[0].appId)
    .collection("users").doc(BOB_UID)
    .collection("profile").doc("main");
  await assertFails(wrongUidRef.set({
    appId: registry.apps[0].appId,
    uid: ALICE_UID,
    name: "UID spoof",
  }));

  const wrongAppRef = db.collection("examApps").doc(registry.apps[0].appId)
    .collection("users").doc(ALICE_UID)
    .collection("profile").doc("main");
  await assertFails(wrongAppRef.set({
    appId: registry.apps[1].appId,
    uid: ALICE_UID,
    name: "APP_ID spoof",
  }));
});

test("Leaderboard entries are readable and writable only within the mapped tenant", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("leaderboard_entries").doc("alice_appsc").set({
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      xp: 100,
    });
    await db.collection("leaderboard_entries").doc("alice_dsc").set({
      userId: ALICE_UID,
      appId: DSC_APP_ID,
      internalAppTenantId: DSC_APP_ID,
      firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      xp: 200,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("leaderboard_entries").get());
  const appscDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  await assertSucceeds(appscDb.collection("leaderboard_entries").doc("alice_appsc").get());
  await assertFails(appscDb.collection("leaderboard_entries").doc("alice_dsc").get());
  await assertSucceeds(appscDb.collection("leaderboard_entries").doc("alice_entry").set({
    userId: ALICE_UID,
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    displayName: "Alice",
    xp: 150,
  }));
});

test("Security bound: unauthenticated user cannot write leaderboard or read xp_transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("leaderboard_entries").doc("test_entry").set({
    displayName: "Hacker",
    xp: 9999,
  }));
  await assertFails(unauthDb.collection("xp_transactions").get());
});

test("Authenticated tenant user can create scoped XP transactions but cannot impersonate another UID", async () => {
  const authDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const scope = {
    userId: ALICE_UID,
    uid: ALICE_UID,
    firebaseUid: ALICE_UID,
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
  };
  await assertSucceeds(authDb.collection("xp_transactions").doc("tx_001").set({
    ...scope,
    amount: 50,
    reason: "quiz_completed",
  }));
  await assertSucceeds(authDb.collection("xp_transactions").doc("tx_001").get());
  await assertFails(authDb.collection("xp_transactions").doc("tx_bob").set({
    ...scope,
    userId: BOB_UID,
    uid: BOB_UID,
    firebaseUid: BOB_UID,
  }));
});

test("Tenant users can access their own app profile but not another tenant's profile or client entitlement fields", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      email: "alice@example.test",
      targetAppId: APPSC_APP_ID,
      targetExam: "APPSC Group 2",
      displayName: "Alice APPSC",
    });
    await db.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      userId: ALICE_UID,
      appId: DSC_APP_ID,
      internalAppTenantId: DSC_APP_ID,
      firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      email: "alice@example.test",
      targetAppId: DSC_APP_ID,
      targetExam: "AP DSC",
      displayName: "Alice DSC",
    });
  });

  const appscDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.test",
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const dscDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.test",
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();

  const appscProfile = appscDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID);
  const dscProfile = dscDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID);
  const otherTenantProfile = appscDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID);

  await assertSucceeds(appscProfile.get());
  await assertSucceeds(dscProfile.get());
  await assertFails(otherTenantProfile.get());
  await assertSucceeds(appscProfile.update({ displayName: "Alice APPSC Updated" }));
  await assertFails(appscProfile.update({ email: "spoofed@example.test" }));
  await assertFails(appscProfile.update({ targetAppId: DSC_APP_ID }));
  await assertFails(appscProfile.update({ targetExam: "AP DSC" }));
  await assertFails(appscProfile.update({ isProSubscribed: true }));
  await assertFails(appscProfile.update({ firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID }));
});

test("Student profile identity stays bound to Firebase email and registered Exam App", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const [appId, tenantId, uid, email, targetExam] of [
      [APPSC_APP_ID, APPSC_FIREBASE_TENANT_ID, ALICE_UID, "alice@example.test", "APPSC Group 2"],
      [DSC_APP_ID, DSC_FIREBASE_TENANT_ID, BOB_UID, "bob@example.test", "AP DSC"],
    ]) {
      await db.collection("apps").doc(appId).collection("users").doc(uid).set({
        uid,
        firebaseUid: uid,
        appId,
        internalAppTenantId: appId,
        firebaseAuthTenantId: tenantId,
        firebaseProjectId: PROJECT_ID,
        email,
        targetAppId: appId,
        targetExam,
      });
    }
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.test",
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.test",
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();
  const aliceProfile = aliceDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID);
  const bobProfile = bobDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(BOB_UID);

  await assertSucceeds(aliceProfile.update({ displayName: "Alice Updated" }));
  await assertSucceeds(bobProfile.update({ displayName: "Bob Updated" }));
  await assertFails(aliceProfile.update({ email: "bob@example.test" }));
  await assertFails(aliceProfile.update({ targetAppId: DSC_APP_ID }));
  await assertFails(aliceProfile.update({ appId: DSC_APP_ID }));
  await assertFails(aliceProfile.update({ targetExam: "AP DSC" }));

  const mismatchedEmailCreate = aliceDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc("new_student");
  await assertFails(mismatchedEmailCreate.set({
    uid: "new_student",
    firebaseUid: "new_student",
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    email: "spoofed@example.test",
    targetAppId: APPSC_APP_ID,
  }));
  await assertFails(
    aliceDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      appId: DSC_APP_ID,
      internalAppTenantId: DSC_APP_ID,
      firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      email: "alice@example.test",
      targetAppId: DSC_APP_ID,
    })
  );

  const accountProfile = aliceDb.collection("users").doc(`${APPSC_APP_ID}__${ALICE_UID}`);
  await assertSucceeds(accountProfile.set({
    uid: ALICE_UID,
    firebaseUid: ALICE_UID,
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    email: "alice@example.test",
    targetAppId: APPSC_APP_ID,
    targetExam: "APPSC Group 2",
  }));
  await assertFails(accountProfile.update({ email: "spoofed@example.test" }));
  await assertFails(accountProfile.update({ targetExam: "AP DSC" }));
});

test("Tenant auth configuration is public to read and strictly blocked from client/Admin writes", async () => {
  const appscConfig = {
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
  };
  const candidateDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const configRef = candidateDb.collection("tenant_auth_configs").doc(APPSC_APP_ID);

  await assertSucceeds(configRef.get());
  await assertFails(configRef.set(appscConfig));

  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  await assertFails(singleAdminDb.collection("tenant_auth_configs").doc(APPSC_APP_ID).set(appscConfig));
});

test("Entitlements and payment records are account-scoped and client/Admin writes remain blocked on Spark Plan", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const account = {
      userId: ALICE_UID,
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      status: "ACTIVE",
      isVerified: true,
    };
    await db.collection("subscriptions").doc("alice_appsc").set(account);
    await db.collection("entitlements").doc("alice_appsc").set(account);
    await db.collection("payment_transactions").doc("alice_appsc").set(account);
    await db.collection("payment_orders").doc("alice_appsc").set({
      ...account,
      status: "INITIATED",
    });
  });

  const appscDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const dscDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();
  const anotherAccountDb = testEnv.authenticatedContext(BOB_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  await assertSucceeds(appscDb.collection("subscriptions").doc("alice_appsc").get());
  await assertSucceeds(appscDb.collection("entitlements").doc("alice_appsc").get());
  await assertSucceeds(appscDb.collection("payment_transactions").doc("alice_appsc").get());
  await assertSucceeds(appscDb.collection("payment_orders").doc("alice_appsc").get());
  await assertFails(dscDb.collection("subscriptions").doc("alice_appsc").get());
  await assertFails(anotherAccountDb.collection("entitlements").doc("alice_appsc").get());
  await assertFails(appscDb.collection("subscriptions").doc("forged").set({
    userId: ALICE_UID,
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    status: "ACTIVE",
  }));
  await assertFails(singleAdminDb.collection("entitlements").doc("admin_client_write_blocked").set({
    userId: ALICE_UID,
    appId: APPSC_APP_ID,
    internalAppTenantId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    status: "ACTIVE",
  }));
});

test("Google One Tap global settings are writable only by exact Single Admin UID in primary tenant", async () => {
  const config = {
    google_one_tap_enabled: false,
    target_scope: "ALL",
    app_overrides: {},
  };
  const configPath = ["app_configurations", "google_one_tap_auth_settings"];

  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
    email: "sobhadhanaraju1@gmail.com",
  }).firestore();

  // Even a user with fake admin/superAdmin claims & matching email is denied if UID differs
  const spoofedClaimsWrongUidDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    superAdmin: true,
    email: "sobhadhanaraju1@gmail.com",
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  // Same UID in wrong tenant is also denied
  const wrongTenantAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();

  const candidateDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(singleAdminDb.doc(configPath.join("/")).set(config));
  await assertFails(spoofedClaimsWrongUidDb.doc(configPath.join("/")).set(config));
  await assertFails(wrongTenantAdminDb.doc(configPath.join("/")).set(config));
  await assertFails(candidateDb.doc(configPath.join("/")).set(config));
});

test("PDF appearance writes require single Admin UID and matching app scope", async () => {
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const appscAppearance = singleAdminDb.collection("apps").doc(APPSC_APP_ID)
    .collection("configs").doc("pdf_card_appearance");

  await assertSucceeds(appscAppearance.set({
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
    cardStyle: "modern",
  }));
  await assertFails(appscAppearance.set({
    appId: DSC_APP_ID,
    tenantId: DSC_FIREBASE_TENANT_ID,
    cardStyle: "modern",
  }));

  const otherUserDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  await assertFails(otherUserDb.collection("apps").doc(APPSC_APP_ID)
    .collection("configs").doc("pdf_card_appearance").set({
      appId: APPSC_APP_ID,
      tenantId: APPSC_FIREBASE_TENANT_ID,
      cardStyle: "spoofed-admin",
    }));
});

test("Single Admin UID can manage per-app content across registered apps while blocking unregistered apps and non-admin UIDs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      userId: ALICE_UID,
      appId: DSC_APP_ID,
      internalAppTenantId: DSC_APP_ID,
      firebaseAuthTenantId: DSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      displayName: "Alice DSC",
    });
  });

  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const wrongUidDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    superAdmin: true,
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  for (const col of ["posters", "wallpapers", "card_images", "cultural_carousel"]) {
    const appscDoc = singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection(col).doc("item_1");
    await assertSucceeds(appscDoc.set({ id: "item_1", appId: APPSC_APP_ID, title: "Valid Item" }));
    await assertSucceeds(singleAdminDb.collection("apps").doc(DSC_APP_ID).collection(col).doc("item_dsc").set({
      id: "item_dsc",
      appId: DSC_APP_ID,
      title: "Registered Cross-App Write",
    }));
    await assertFails(singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection(col).doc("item_bad_app").set({
      id: "item_bad_app",
      appId: DSC_APP_ID,
      title: "Wrong App Field",
    }));
    await assertFails(wrongUidDb.collection("apps").doc(APPSC_APP_ID).collection(col).doc("item_spoof").set({
      id: "item_spoof",
      appId: APPSC_APP_ID,
      isAdmin: true,
      title: "Client isAdmin=true Spoof",
    }));
  }

  await assertSucceeds(
    singleAdminDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID).get()
  );
  await assertFails(
    wrongUidDb.collection("apps").doc(DSC_APP_ID).collection("users").doc(ALICE_UID).get()
  );
  await assertFails(
    singleAdminDb.collection("apps").doc("unregistered-rogue-app").collection("posters").doc("p_rogue").set({
      id: "p_rogue",
      appId: "unregistered-rogue-app",
      title: "Unregistered Rogue App",
    })
  );
});

test("Study PDF documents allow single Admin UID create/update/delete on Spark Plan while rejecting unauthorized UIDs", async () => {
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const unauthorizedDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    superAdmin: true,
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  const perAppPdf = singleAdminDb.collection("apps").doc(APPSC_APP_ID)
    .collection("pdf_documents").doc("pdf_1");
  await assertSucceeds(perAppPdf.set({
    id: "pdf_1",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
    title: "Indian Polity Notes",
  }));
  await assertSucceeds(perAppPdf.delete());
  await assertFails(singleAdminDb.collection("apps").doc(APPSC_APP_ID)
    .collection("pdf_documents").doc("pdf_missing_tenant").set({
      id: "pdf_missing_tenant",
      appId: APPSC_APP_ID,
    }));

  await assertFails(unauthorizedDb.collection("pdf_documents").doc("pdf_1").set({
    id: "pdf_1",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
  }));
  await assertSucceeds(singleAdminDb.collection("pdf_documents").doc("pdf_1").set({
    id: "pdf_1",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
  }));
  await assertSucceeds(singleAdminDb.collection("pdf_documents").doc("pdf_1").delete());
});

test("Admin auth sessions enforce the existing UID and verified Google allowlist, anti-escalation, immutable createdAt, and no-delete", async () => {
  const nowDate = new Date(Date.now() - 1000);
  const futureExpiry = Date.now() + 12 * 60 * 60 * 1000;

  const validSingleAdminSession = {
    uid: SINGLE_ADMIN_UID,
    appId: APPSC_APP_ID,
    firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
    firebaseProjectId: PROJECT_ID,
    email: "sobhadhanaraju1@gmail.com",
    displayName: "Admin",
    role: "ADMIN",
    status: "ACTIVE",
    authMethod: "GOOGLE_CREDENTIAL_MANAGER",
    sessionExpiresAtMs: futureExpiry,
    tokenExpiryMs: futureExpiry,
    deviceSessionId: "dev_sess_001",
    createdAt: nowDate,
    updatedAt: nowDate,
    lastVerifiedAt: nowDate,
  };

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const wrongUidDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    superAdmin: true,
    email: "sobhadhanaraju1@gmail.com",
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const secondAllowlistedGoogleDb = testEnv.authenticatedContext("google_admin_0", {
    email: "sobhadhanaraju0@gmail.com",
    email_verified: true,
    firebase: {
      tenant: APPSC_FIREBASE_TENANT_ID,
      sign_in_provider: "google.com",
    },
  }).firestore();
  const firstAllowlistedGoogleDb = testEnv.authenticatedContext("google_admin_1", {
    email: "sobhadhanaraju1@gmail.com",
    email_verified: true,
    firebase: {
      tenant: APPSC_FIREBASE_TENANT_ID,
      sign_in_provider: "google.com",
    },
  }).firestore();
  const unverifiedGoogleDb = testEnv.authenticatedContext("unverified_google_admin", {
    email: "sobhadhanaraju0@gmail.com",
    email_verified: false,
    firebase: {
      tenant: APPSC_FIREBASE_TENANT_ID,
      sign_in_provider: "google.com",
    },
  }).firestore();
  const unauthorizedGoogleDb = testEnv.authenticatedContext("unauthorized_google_user", {
    email: "someone.else@gmail.com",
    email_verified: true,
    firebase: {
      tenant: APPSC_FIREBASE_TENANT_ID,
      sign_in_provider: "google.com",
    },
  }).firestore();

  const sessionPath = (db, appId, uid) =>
    db.collection("apps").doc(appId).collection("admin_auth_sessions").doc(uid);

  // Unauthenticated & non-admin UID (even with spoofed claims / isAdmin=true) are strictly denied
  await assertFails(sessionPath(unauthDb, APPSC_APP_ID, SINGLE_ADMIN_UID).set(validSingleAdminSession));
  await assertFails(sessionPath(wrongUidDb, APPSC_APP_ID, OTHER_UID).set({
    ...validSingleAdminSession,
    uid: OTHER_UID,
  }));
  await assertFails(sessionPath(wrongUidDb, APPSC_APP_ID, OTHER_UID).set({
    ...validSingleAdminSession,
    uid: OTHER_UID,
    isAdmin: true,
  }));
  await assertFails(sessionPath(unverifiedGoogleDb, APPSC_APP_ID, "unverified_google_admin").set({
    ...validSingleAdminSession,
    uid: "unverified_google_admin",
    email: "sobhadhanaraju0@gmail.com",
  }));
  await assertFails(sessionPath(unauthorizedGoogleDb, APPSC_APP_ID, "unauthorized_google_user").set({
    ...validSingleAdminSession,
    uid: "unauthorized_google_user",
    email: "someone.else@gmail.com",
  }));

  // The existing UID and both verified Google Admins can create their own sessions.
  await assertSucceeds(sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).set(validSingleAdminSession));
  await assertSucceeds(sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).get());
  await assertSucceeds(sessionPath(firstAllowlistedGoogleDb, APPSC_APP_ID, "google_admin_1").set({
    ...validSingleAdminSession,
    uid: "google_admin_1",
    email: "sobhadhanaraju1@gmail.com",
  }));
  await assertSucceeds(sessionPath(secondAllowlistedGoogleDb, APPSC_APP_ID, "google_admin_0").set({
    ...validSingleAdminSession,
    uid: "google_admin_0",
    email: "sobhadhanaraju0@gmail.com",
  }));
  await assertSucceeds(
    sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).update({
      status: "SIGNED_OUT",
      updatedAt: new Date(Date.now() - 500),
      lastVerifiedAt: new Date(Date.now() - 500),
    })
  );

  // Anti-escalation & immutability
  await assertFails(
    sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).update({
      createdAt: new Date(Date.now() - 50000),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(sessionPath(singleAdminDb, APPSC_APP_ID, SINGLE_ADMIN_UID).delete());
});

test("Trash and JSON upload packages enforce Single Admin UID, app scope, and path integrity", async () => {
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const wrongUidDb = testEnv.authenticatedContext(OTHER_UID, {
    admin: true,
    superAdmin: true,
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const wrongTenantDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();

  const appTrashRef = singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("trash").doc("trash_1");
  await assertSucceeds(appTrashRef.set({
    id: "trash_1",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
    fileType: "PDF",
    fileName: "polity.pdf",
  }));
  await assertSucceeds(appTrashRef.get());
  await assertSucceeds(appTrashRef.delete());

  await assertFails(wrongUidDb.collection("apps").doc(APPSC_APP_ID).collection("trash").doc("trash_bad").set({
    id: "trash_bad",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
  }));
  await assertFails(wrongTenantDb.collection("apps").doc(APPSC_APP_ID).collection("trash").doc("trash_wt").get());
  await assertFails(singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("trash").doc("trash_no_tenant").set({
    id: "trash_no_tenant",
    appId: APPSC_APP_ID,
  }));

  const validPkg = {
    id: "pkg_1",
    packageId: "pkg_1",
    appId: APPSC_APP_ID,
    tenantId: APPSC_FIREBASE_TENANT_ID,
    storagePath: `json_packages/${APPSC_APP_ID}/pkg_1/questions.json`,
    status: "ACTIVE",
  };
  await assertSucceeds(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("json_upload_packages").doc("pkg_1").set(validPkg)
  );
  await assertSucceeds(singleAdminDb.collection("json_upload_packages").doc("pkg_1").set(validPkg));
  await assertFails(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("json_upload_packages").doc("pkg_bad_path").set({
      ...validPkg,
      id: "pkg_bad_path",
      storagePath: `json_packages/${DSC_APP_ID}/pkg_bad_path/questions.json`,
    })
  );
  await assertFails(wrongUidDb.collection("json_upload_packages").doc("pkg_1").set(validPkg));
});

test("Current Affairs External Articles enforce Single Admin UID, tenant isolation, valid URL, source name, and zero copied content", async () => {
  const singleAdminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const wrongUidDb = testEnv.authenticatedContext(OTHER_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const wrongTenantDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();
  const studentDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  const validExternal = {
    id: "ext_001",
    appId: APPSC_APP_ID,
    articleType: "EXTERNAL",
    title: "Mauryan Empire Administration Notes",
    externalUrl: "https://www.clearias.com/mauryan-empire/",
    normalizedExternalUrl: "clearias.com/mauryan-empire",
    sourceWebsiteName: "ClearIAS",
    category: "Ancient History",
    language: "English",
    month: "November",
    year: "2026",
    summary: "Short overview of Mauryan administration.",
    content: "",
    status: "PUBLISHED",
  };

  const extRef = singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_001");
  await assertSucceeds(extRef.set(validExternal));

  // Student can read published external article
  await assertSucceeds(
    studentDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_001").get()
  );

  // Authorized admin can update status (unpublish to DRAFT) and delete
  await assertSucceeds(extRef.update({ status: "DRAFT" }));

  // Unauthorized UID & wrong tenant blocked from writes
  await assertFails(
    wrongUidDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_bad_uid").set(validExternal)
  );
  await assertFails(
    wrongTenantDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_bad_tenant").set(validExternal)
  );

  // Cross-tenant appId mismatch blocked
  await assertFails(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_mismatch").set({
      ...validExternal,
      id: "ext_mismatch",
      appId: DSC_APP_ID,
    })
  );

  // Malformed / unsafe URL rejected
  await assertFails(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_bad_url").set({
      ...validExternal,
      id: "ext_bad_url",
      externalUrl: "javascript:alert(1)",
    })
  );

  // Missing sourceWebsiteName rejected
  await assertFails(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_no_source").set({
      ...validExternal,
      id: "ext_no_source",
      sourceWebsiteName: "",
    })
  );

  // Bounded extracted article content on EXTERNAL articles succeeds; oversized >150KB content is rejected
  await assertSucceeds(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_formatted_body").set({
      ...validExternal,
      id: "ext_formatted_body",
      content: "## Overview\nFormatted in-app article body text.",
    })
  );
  await assertFails(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("ext_oversized_body").set({
      ...validExternal,
      id: "ext_oversized_body",
      content: "x".repeat(150050),
    })
  );

  // Existing native INTERNAL articles remain completely functional
  await assertSucceeds(
    singleAdminDb.collection("apps").doc(APPSC_APP_ID).collection("current_affairs_articles").doc("native_001").set({
      id: "native_001",
      appId: APPSC_APP_ID,
      articleType: "INTERNAL",
      title: "APPSC Native Article",
      content: "Original authored study content for students.",
      status: "PUBLISHED",
    })
  );

  await assertSucceeds(extRef.delete());
});

test("Production rules authorize configured Admin UID even before tenant_auth_configs is seeded, while blocking others", async () => {
  await productionEnv.clearFirestore();

  const realAdminDb = productionEnv.authenticatedContext(PRODUCTION_ADMIN_UID, {
    firebase: { tenant: PRODUCTION_ADMIN_TENANT_ID },
  }).firestore();
  const wrongUidDb = productionEnv.authenticatedContext(OTHER_UID, {
    firebase: { tenant: PRODUCTION_ADMIN_TENANT_ID },
  }).firestore();
  const wrongTenantDb = productionEnv.authenticatedContext(PRODUCTION_ADMIN_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();

  const now = new Date(Date.now() - 1000);
  const validProdSession = {
    uid: PRODUCTION_ADMIN_UID,
    appId: APPSC_APP_ID,
    firebaseAuthTenantId: PRODUCTION_ADMIN_TENANT_ID,
    firebaseProjectId: "android-apps-001",
    email: "sobhadhanaraju1@gmail.com",
    displayName: "Admin",
    role: "ADMIN",
    status: "ACTIVE",
    authMethod: "EMAIL_PASSWORD",
    sessionExpiresAtMs: Date.now() + 86400000,
    tokenExpiryMs: Date.now() + 3600000,
    deviceSessionId: "prod-session-01",
    createdAt: now,
    updatedAt: now,
    lastVerifiedAt: now,
  };

  const sessionRef = realAdminDb
    .collection("apps")
    .doc(APPSC_APP_ID)
    .collection("admin_auth_sessions")
    .doc(PRODUCTION_ADMIN_UID);

  await assertSucceeds(sessionRef.set(validProdSession));
  await assertSucceeds(sessionRef.get());

  // Other UID and wrong tenant must still fail closed
  await assertFails(
    wrongUidDb.collection("apps").doc(APPSC_APP_ID).collection("admin_auth_sessions").doc(OTHER_UID).set({
      ...validProdSession,
      uid: OTHER_UID,
    })
  );
  await assertFails(
    wrongTenantDb.collection("apps").doc(APPSC_APP_ID).collection("admin_auth_sessions").doc(PRODUCTION_ADMIN_UID).set(validProdSession)
  );
});

test("Central CDN config (global_config/storage): apps can read; only authorized admin can create/update with valid HTTPS URL and incrementing config_version", async () => {
  const adminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const googleAdminDb = testEnv.authenticatedContext("google_admin_uid", {
    email: "sobhadhanaraju0@gmail.com",
    email_verified: true,
    firebase: {
      tenant: APPSC_FIREBASE_TENANT_ID,
      sign_in_provider: "google.com",
    },
  }).firestore();
  const regularUserDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const dscUserDb = testEnv.authenticatedContext(BOB_UID, {
    firebase: { tenant: DSC_FIREBASE_TENANT_ID },
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const initialPayload = {
    cdn_base_url: "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev",
    config_version: 1,
    enabled: true,
    updated_at: new Date(Date.now() - 1000),
    updated_by: "sobhadhanaraju0@gmail.com",
  };

  // Unauthenticated and regular tenant users cannot create/write CDN config
  await assertFails(unauthDb.collection("global_config").doc("storage").set(initialPayload));
  await assertFails(regularUserDb.collection("global_config").doc("storage").set(initialPayload));
  await assertFails(dscUserDb.collection("global_config").doc("storage").set(initialPayload));

  // Authorized admin can create initial CDN config
  await assertSucceeds(adminDb.collection("global_config").doc("storage").set(initialPayload));

  // Unauthenticated, regular tenant users across multiple apps, and admins can read CDN config
  await assertSucceeds(unauthDb.collection("global_config").doc("storage").get());
  await assertSucceeds(regularUserDb.collection("global_config").doc("storage").get());
  await assertSucceeds(dscUserDb.collection("global_config").doc("storage").get());
  await assertSucceeds(adminDb.collection("global_config").doc("storage").get());

  // Allowlisted Google Admin can update to a new HTTPS CDN URL when config_version increments
  await assertSucceeds(
    googleAdminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn.appscprep.in",
      config_version: 2,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
      updated_by: "sobhadhanaraju0@gmail.com",
    })
  );

  // Reject non-incrementing config_version
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn2.appscprep.in",
      config_version: 2,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
      updated_by: "sobhadhanaraju0@gmail.com",
    })
  );

  // Reject HTTP URLs, trailing slashes, localhost, query strings, and unexpected fields
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "http://cdn.appscprep.in",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn.appscprep.in/",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://localhost",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn.appscprep.in?token=1",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn.appscprep.in",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() - 1000),
      extra_field: "forbidden",
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    adminDb.collection("global_config").doc("storage").set({
      cdn_base_url: "https://cdn3.appscprep.in",
      config_version: 3,
      enabled: true,
      updated_at: new Date(Date.now() + 60000),
    })
  );

  // Regular users cannot update or delete; even admin cannot delete storage config
  await assertFails(
    regularUserDb.collection("global_config").doc("storage").update({
      cdn_base_url: "https://evil.example.com",
      config_version: 99,
    })
  );
  await assertFails(adminDb.collection("global_config").doc("storage").delete());
  await assertFails(unauthDb.collection("global_config").doc("storage").delete());

  // Unhandled sibling documents in global_config remain default-denied
  await assertFails(adminDb.collection("global_config").doc("other_doc").set({ foo: "bar" }));
  await assertFails(unauthDb.collection("global_config").doc("other_doc").get());
});

test("Security audit regression: entitlement & privilege alias fields are blocked on user profile create and update", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      email: "alice@example.test",
      targetAppId: APPSC_APP_ID,
      displayName: "Alice",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.test",
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const profileRef = aliceDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID);

  // Blocked entitlement & role alias updates (prevents Cloudflare Worker paywall bypass & privilege escalation)
  await assertFails(profileRef.update({ isPremium: true }));
  await assertFails(profileRef.update({ subscriptionExpiresAt: 4102444800000 }));
  await assertFails(profileRef.update({ proExpiresAt: 4102444800000 }));
  await assertFails(profileRef.update({ subscriptionStatus: "ACTIVE" }));
  await assertFails(profileRef.update({ isAdmin: true }));
  await assertFails(profileRef.update({ superAdmin: true }));
  await assertFails(profileRef.update({ role: "ADMIN" }));
  await assertFails(profileRef.update({ allowedApps: ["*"] }));

  // Blocked entitlement alias on fresh profile create
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  await assertFails(
    bobDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      firebaseUid: BOB_UID,
      userId: BOB_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      email: "bob@example.test",
      targetAppId: APPSC_APP_ID,
      isPremium: true,
      subscriptionExpiresAt: 4102444800000,
    })
  );
});

test("Security audit regression: user cannot overwrite another user's leaderboard entry or hijack appId", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("leaderboard_entries").doc("alice_entry_protected").set({
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      xp: 500,
    });
    await db.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      xp: 500,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();

  // Bob attempting to overwrite Alice's leaderboard_entries doc with Bob's own userId MUST fail
  await assertFails(
    bobDb.collection("leaderboard_entries").doc("alice_entry_protected").set({
      userId: BOB_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      xp: 99999,
    })
  );
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({ xp: 0 })
  );

  // Alice can still update her own leaderboard_entries doc
  await assertSucceeds(
    aliceDb.collection("leaderboard_entries").doc("alice_entry_protected").update({ xp: 600 })
  );
});

test("Security audit regression: user subcollections are strictly allowlisted and block privilege fields", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      firebaseUid: ALICE_UID,
      userId: ALICE_UID,
      appId: APPSC_APP_ID,
      internalAppTenantId: APPSC_APP_ID,
      firebaseAuthTenantId: APPSC_FIREBASE_TENANT_ID,
      firebaseProjectId: PROJECT_ID,
      displayName: "Alice",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const userRef = aliceDb.collection("apps").doc(APPSC_APP_ID).collection("users").doc(ALICE_UID);

  // Legitimate allowlisted subcollections succeed (including exam_papers with status field)
  await assertSucceeds(
    userRef.collection("personal_settings").doc("font_studio").set({
      configJson: "{\"font\":\"Inter\"}",
    })
  );
  await assertSucceeds(
    userRef.collection("exam_papers").doc("paper_1").set({
      id: "paper_1",
      title: "Polity Mock 1",
      status: "PUBLISHED",
    })
  );

  // Arbitrary sensitive subcollections and privilege fields are blocked
  await assertFails(
    userRef.collection("subscriptions").doc("fake_sub").set({ active: true })
  );
  await assertFails(
    userRef.collection("entitlements").doc("fake_ent").set({ active: true })
  );
  await assertFails(
    userRef.collection("personal_settings").doc("priv_esc").set({
      isProSubscribed: true,
      isAdmin: true,
    })
  );
});

test("Security audit regression: issue_reports and leaderboard_config/audit_logs enforce least privilege", async () => {
  const adminDb = testEnv.authenticatedContext(SINGLE_ADMIN_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Leaderboard config: admin write, public read; audit logs: admin-only
  await assertSucceeds(
    adminDb.collection("leaderboard_config").doc("default_config").set({ isLeaderboardEnabled: true })
  );
  await assertSucceeds(unauthDb.collection("leaderboard_config").doc("default_config").get());
  await assertFails(
    aliceDb.collection("leaderboard_config").doc("default_config").set({ isLeaderboardEnabled: false })
  );
  await assertSucceeds(
    adminDb.collection("leaderboard_audit_logs").doc("log_1").set({ action: "CONFIG_UPDATE" })
  );
  await assertFails(aliceDb.collection("leaderboard_audit_logs").doc("log_1").get());

  // Issue reports: authenticated tenant user can create PENDING report; only admin can read/update/delete
  const validReport = {
    id: "issue_1",
    category: "Bug",
    title: "Timer visual glitch",
    description: "Timer flickers on rotate.",
    appId: APPSC_APP_ID,
    status: "PENDING",
    timestamp: Date.now(),
  };
  await assertSucceeds(aliceDb.collection("issue_reports").doc("issue_1").set(validReport));
  await assertFails(unauthDb.collection("issue_reports").doc("issue_2").set(validReport));
  await assertFails(aliceDb.collection("issue_reports").doc("issue_1").get());
  await assertFails(aliceDb.collection("issue_reports").doc("issue_1").update({ status: "RESOLVED" }));
  await assertSucceeds(adminDb.collection("issue_reports").doc("issue_1").get());
  await assertSucceeds(adminDb.collection("issue_reports").doc("issue_1").update({ status: "RESOLVED" }));
});

test("Razorpay webhook event ledger is server-only", async () => {
  const tenantDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { tenant: APPSC_FIREBASE_TENANT_ID },
  }).firestore();
  const eventRef = tenantDb.collection("razorpay_webhook_events").doc("event_hash");
  await assertFails(eventRef.get());
  await assertFails(eventRef.set({ status: "PROCESSED" }));
});



