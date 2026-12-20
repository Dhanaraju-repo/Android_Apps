"use strict";

process.env.ADMIN_TENANT_ID = "tn-andhra-pradesh-appsc-group-2-en";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  FUNCTIONS_REGION,
  createSuperAdminAuthFunctions
} = require("../superAdminAuth");

class CallableError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function buildTestSetup({
  tenantConfig = null,
  userRecord = null,
  projectId = "test-firebase-project"
} = {}) {
  const claimWrites = [];
  let capturedOptions = null;
  const callable = (optionsOrHandler, maybeHandler) => {
    if (typeof optionsOrHandler === "function") {
      return optionsOrHandler;
    }
    capturedOptions = optionsOrHandler;
    return maybeHandler;
  };
  const admin = {
    app: () => ({ options: { projectId } })
  };
  const db = {
    collection(name) {
      assert.equal(name, "tenant_auth_configs");
      return {
        doc() {
          return {
            get: async () => ({
              exists: Boolean(tenantConfig),
              data: () => tenantConfig
            })
          };
        }
      };
    }
  };
  const tenantAuthProvider = (tenantId) => ({
    async getUser(uid) {
      if (!userRecord || userRecord.uid !== uid) {
        throw new Error("auth/user-not-found");
      }
      return userRecord;
    },
    async setCustomUserClaims(uid, claims) {
      claimWrites.push({ tenantId, uid, claims });
    }
  });

  const fns = createSuperAdminAuthFunctions({
    admin,
    db,
    onCall: callable,
    HttpsError: CallableError,
    tenantAuthProvider
  });

  return { fns, claimWrites, getCapturedOptions: () => capturedOptions };
}

test("syncSuperAdminClaims configures explicit us-central1 region and public Cloud Run callable invoker", () => {
  const { getCapturedOptions } = buildTestSetup();
  const opts = getCapturedOptions();
  assert.ok(opts);
  assert.equal(opts.region, FUNCTIONS_REGION);
  assert.equal(opts.region, "us-central1");
  assert.equal(opts.invoker, "public");
});

test("syncSuperAdminClaims rejects unauthenticated requests", async () => {
  const { fns } = buildTestSetup();
  await assert.rejects(
    fns.syncSuperAdminClaims({ data: {} }),
    (err) => err.code === "unauthenticated"
  );
});

test("syncSuperAdminClaims rejects sessions without an Identity Platform tenant claim", async () => {
  const { fns } = buildTestSetup();
  await assert.rejects(
    fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_1",
        token: { email: "sobhadhanaraju1@gmail.com", email_verified: true }
      }
    }),
    (err) => err.code === "permission-denied"
  );
});

test("syncSuperAdminClaims rejects client-supplied role, claim, or identity override parameters", async () => {
  const { fns, claimWrites } = buildTestSetup({
    userRecord: {
      uid: "uid_sobha_1",
      email: "sobhadhanaraju1@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {}
    }
  });

  const maliciousPayloads = [
    { appId: "andhra-pradesh-appsc-group-2-en", superAdmin: true },
    { appId: "andhra-pradesh-appsc-group-2-en", admin: true },
    { role: "SUPER_ADMIN" },
    { uid: "other_uid" },
    { allowedApps: ["*"] }
  ];

  for (const data of maliciousPayloads) {
    await assert.rejects(
      fns.syncSuperAdminClaims({
        data,
        auth: {
          uid: "uid_sobha_1",
          token: {
            aud: "test-firebase-project",
            email: "sobhadhanaraju1@gmail.com",
            email_verified: true,
            firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
          }
        }
      }),
      (err) => err.code === "permission-denied"
    );
  }
  assert.equal(claimWrites.length, 0);
});

test("syncSuperAdminClaims rejects non-allowlisted Google accounts and ordinary Tenant Admins attempting self-escalation", async () => {
  const studentSetup = buildTestSetup({
    userRecord: {
      uid: "uid_student",
      email: "student@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {}
    }
  });

  await assert.rejects(
    studentSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_student",
        token: {
          aud: "test-firebase-project",
          email: "student@gmail.com",
          email_verified: true,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );
  assert.equal(studentSetup.claimWrites.length, 0);

  const ordinaryAdminSetup = buildTestSetup({
    userRecord: {
      uid: "uid_ordinary_admin",
      email: "tenant.admin@example.com",
      emailVerified: true,
      disabled: false,
      customClaims: {
        admin: true,
        allowedApps: ["andhra-pradesh-appsc-group-2-en"]
      }
    }
  });

  await assert.rejects(
    ordinaryAdminSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_ordinary_admin",
        token: {
          aud: "test-firebase-project",
          email: "tenant.admin@example.com",
          email_verified: true,
          admin: true,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );
  assert.equal(ordinaryAdminSetup.claimWrites.length, 0);
});

test("syncSuperAdminClaims rejects unverified super admin emails, disabled accounts, and cross-project token audiences", async () => {
  const unverifiedSetup = buildTestSetup({
    userRecord: {
      uid: "uid_super",
      email: "sobhadhanaraju1@gmail.com",
      emailVerified: false,
      disabled: false,
      customClaims: {}
    }
  });

  await assert.rejects(
    unverifiedSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_super",
        token: {
          aud: "test-firebase-project",
          email: "sobhadhanaraju1@gmail.com",
          email_verified: false,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );
  assert.equal(unverifiedSetup.claimWrites.length, 0);

  const disabledSetup = buildTestSetup({
    userRecord: {
      uid: "uid_super_disabled",
      email: "sobhadhanaraju1@gmail.com",
      emailVerified: true,
      disabled: true,
      customClaims: {}
    }
  });

  await assert.rejects(
    disabledSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_super_disabled",
        token: {
          aud: "test-firebase-project",
          email: "sobhadhanaraju1@gmail.com",
          email_verified: true,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );
  assert.equal(disabledSetup.claimWrites.length, 0);

  const wrongProjectSetup = buildTestSetup({
    userRecord: {
      uid: "uid_super",
      email: "sobhadhanaraju1@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {}
    }
  });

  await assert.rejects(
    wrongProjectSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_super",
        token: {
          aud: "test-tenant-project-01",
          email: "sobhadhanaraju1@gmail.com",
          email_verified: true,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );
  assert.equal(wrongProjectSetup.claimWrites.length, 0);
});

test("syncSuperAdminClaims assigns admin and superAdmin claims for verified sobhadhanaraju1@gmail.com while preserving existing claims", async () => {
  const { fns, claimWrites } = buildTestSetup({
    tenantConfig: {
      internalAppTenantId: "andhra-pradesh-appsc-group-2-en",
      firebaseProjectId: "test-firebase-project",
      firebaseAuthTenantId: "tn-andhra-pradesh-appsc-group-2-en",
      isTenantAuthEnabled: true,
      isIdentityPlatformEnabled: true
    },
    userRecord: {
      uid: "uid_sobha_1",
      tenantId: "tn-andhra-pradesh-appsc-group-2-en",
      email: "SobhaDhanaraju1@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: { customTag: "preserve_me", department: "APPSC" }
    }
  });

  const res = await fns.syncSuperAdminClaims({
    data: { appId: "andhra-pradesh-appsc-group-2-en" },
    auth: {
      uid: "uid_sobha_1",
      token: {
        aud: "test-firebase-project",
        email: "sobhadhanaraju1@gmail.com",
        email_verified: true,
        firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
      }
    }
  });

  assert.equal(res.success, true);
  assert.equal(res.admin, true);
  assert.equal(res.superAdmin, true);
  assert.equal(res.region, "us-central1");
  assert.equal(res.projectId, "test-firebase-project");
  assert.equal(res.claimsUpdated, true);
  assert.equal(claimWrites.length, 1);
  assert.deepEqual(claimWrites[0], {
    tenantId: "tn-andhra-pradesh-appsc-group-2-en",
    uid: "uid_sobha_1",
    claims: {
      customTag: "preserve_me",
      department: "APPSC",
      admin: true,
      superAdmin: true,
      allowedApps: ["*"],
      allowedTenants: ["*"]
    }
  });
});

test("syncSuperAdminClaims resolves projectId from token.aud when Gen2 admin.app().options.projectId is undefined", async () => {
  const { fns, claimWrites } = buildTestSetup({
    projectId: undefined,
    tenantConfig: {
      internalAppTenantId: "andhra-pradesh-appsc-group-2-en",
      firebaseProjectId: "test-firebase-project",
      firebaseAuthTenantId: "tn-andhra-pradesh-appsc-group-2-en",
      isTenantAuthEnabled: true,
      isIdentityPlatformEnabled: true
    },
    userRecord: {
      uid: "uid_sobha_0",
      tenantId: "tn-andhra-pradesh-appsc-group-2-en",
      email: "sobhadhanaraju0@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {}
    }
  });

  const res = await fns.syncSuperAdminClaims({
    data: { appId: "andhra-pradesh-appsc-group-2-en" },
    auth: {
      uid: "uid_sobha_0",
      token: {
        aud: "test-firebase-project",
        email: "sobhadhanaraju0@gmail.com",
        email_verified: true,
        firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
      }
    }
  });

  assert.equal(res.success, true);
  assert.equal(res.projectId, "test-firebase-project");
  assert.equal(claimWrites.length, 1);
});

test("syncSuperAdminClaims rejects tenant config mismatch and skips redundant writes when claims already exist", async () => {
  const mismatchSetup = buildTestSetup({
    tenantConfig: {
      internalAppTenantId: "andhra-pradesh-appsc-group-2-en",
      firebaseProjectId: "test-firebase-project",
      firebaseAuthTenantId: "DIFFERENT-TENANT",
      isTenantAuthEnabled: true,
      isIdentityPlatformEnabled: true
    },
    userRecord: {
      uid: "uid_sobha_1",
      email: "sobhadhanaraju1@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {}
    }
  });

  await assert.rejects(
    mismatchSetup.fns.syncSuperAdminClaims({
      data: { appId: "andhra-pradesh-appsc-group-2-en" },
      auth: {
        uid: "uid_sobha_1",
        token: {
          aud: "test-firebase-project",
          email: "sobhadhanaraju1@gmail.com",
          email_verified: true,
          firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
        }
      }
    }),
    (err) => err.code === "permission-denied"
  );

  const alreadyProvisionedSetup = buildTestSetup({
    tenantConfig: null,
    userRecord: {
      uid: "uid_sobha_0",
      email: "sobhadhanaraju0@gmail.com",
      emailVerified: true,
      disabled: false,
      customClaims: {
        admin: true,
        superAdmin: true,
        allowedApps: ["*"],
        allowedTenants: ["*"]
      }
    }
  });

  const res = await alreadyProvisionedSetup.fns.syncSuperAdminClaims({
    data: { appId: "andhra-pradesh-appsc-group-2-en" },
    auth: {
      uid: "uid_sobha_0",
      token: {
        aud: "test-firebase-project",
        email: "sobhadhanaraju0@gmail.com",
        email_verified: true,
        firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
      }
    }
  });
  assert.equal(res.success, true);
  assert.equal(res.claimsUpdated, false);
  assert.equal(alreadyProvisionedSetup.claimWrites.length, 0);
});

test("syncSuperAdminClaims succeeds when Firestore tenant_auth_configs lookup fails transiently", async () => {
  const claimWrites = [];
  const fns = createSuperAdminAuthFunctions({
    admin: {
      app: () => ({ options: { projectId: "test-firebase-project" } })
    },
    db: {
      collection() {
        return {
          doc() {
            return {
              get: async () => {
                throw new Error("5 NOT_FOUND: database does not exist");
              }
            };
          }
        };
      }
    },
    onCall: (optionsOrHandler, maybeHandler) =>
      typeof optionsOrHandler === "function" ? optionsOrHandler : maybeHandler,
    HttpsError: CallableError,
    tenantAuthProvider: (tenantId) => ({
      async getUser() {
        return {
          uid: "uid_sobha_1",
          email: "sobhadhanaraju1@gmail.com",
          emailVerified: true,
          disabled: false,
          customClaims: {}
        };
      },
      async setCustomUserClaims(uid, claims) {
        claimWrites.push({ tenantId, uid, claims });
      }
    })
  });

  const res = await fns.syncSuperAdminClaims({
    data: { appId: "andhra-pradesh-appsc-group-2-en" },
    auth: {
      uid: "uid_sobha_1",
      token: {
        aud: "test-firebase-project",
        email: "sobhadhanaraju1@gmail.com",
        email_verified: true,
        firebase: { tenant: "tn-andhra-pradesh-appsc-group-2-en" }
      }
    }
  });

  assert.equal(res.success, true);
  assert.equal(res.admin, true);
  assert.equal(res.superAdmin, true);
  assert.equal(claimWrites.length, 1);
});
