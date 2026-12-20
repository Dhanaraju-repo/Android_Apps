"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createCentralizedConfigFunctions, maskSecretValue } = require("../centralizedConfigs");

class MockHttpsError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function createFakeDb() {
  const store = new Map();

  function docRef(path) {
    return {
      path,
      id: path.split("/").pop(),
      async get() {
        const data = store.get(path);
        return {
          exists: data !== undefined,
          id: path.split("/").pop(),
          data: () => (data ? structuredClone(data) : undefined)
        };
      },
      async set(val, opts) {
        const prev = opts && opts.merge ? (store.get(path) || {}) : {};
        store.set(path, { ...structuredClone(prev), ...structuredClone(val) });
      },
      async delete() {
        store.delete(path);
      }
    };
  }

  function makeQuery(collectionName, filters = [], orderField = null, orderDir = "asc", limitVal = null) {
    return {
      where(field, op, value) {
        return makeQuery(collectionName, [...filters, { field, op, value }], orderField, orderDir, limitVal);
      },
      orderBy(field, dir = "asc") {
        return makeQuery(collectionName, filters, field, dir, limitVal);
      },
      limit(n) {
        return makeQuery(collectionName, filters, orderField, orderDir, n);
      },
      async get() {
        const prefix = `${collectionName}/`;
        let rows = [];
        for (const [k, v] of store.entries()) {
          if (k.startsWith(prefix) && !k.slice(prefix.length).includes("/")) {
            const match = filters.every((f) => f.op === "==" && v[f.field] === f.value);
            if (match) {
              rows.push({
                id: k.split("/").pop(),
                data: () => structuredClone(v)
              });
            }
          }
        }
        if (orderField) {
          rows.sort((a, b) => {
            const av = a.data()[orderField] || 0;
            const bv = b.data()[orderField] || 0;
            return orderDir === "desc" ? bv - av : av - bv;
          });
        }
        if (limitVal !== null) {
          rows = rows.slice(0, limitVal);
        }
        return { docs: rows };
      }
    };
  }

  return {
    store,
    collection(name) {
      return {
        doc(id) {
          const docId = id || `auto_${store.size + 1}_${Math.random().toString(16).slice(2, 8)}`;
          return docRef(`${name}/${docId}`);
        },
        ...makeQuery(name)
      };
    },
    batch() {
      const ops = [];
      return {
        delete(ref) {
          ops.push(() => ref.delete());
        },
        set(ref, data, opts) {
          ops.push(() => ref.set(data, opts));
        },
        async commit() {
          for (const op of ops) await op();
        }
      };
    }
  };
}

function buildHarness() {
  const prevKey = process.env.CONFIG_ENCRYPTION_MASTER_KEY;
  process.env.CONFIG_ENCRYPTION_MASTER_KEY = "unit-test-encryption-master-key-32-chars";
  const db = createFakeDb();
  const fns = createCentralizedConfigFunctions({
    admin: {},
    db,
    onCall: (_opts, handler) => handler,
    HttpsError: MockHttpsError
  });
  return {
    db,
    fns,
    restore() {
      if (prevKey === undefined) delete process.env.CONFIG_ENCRYPTION_MASTER_KEY;
      else process.env.CONFIG_ENCRYPTION_MASTER_KEY = prevKey;
    }
  };
}

const ADMIN_AUTH = {
  uid: "admin_uid_1",
  token: {
    email: "sobhadhanaraju2@gmail.com",
    email_verified: true,
    admin: true,
    superAdmin: true,
    firebase: { tenant: "APPSC-Group-2-ll5o9" }
  }
};

const STUDENT_AUTH = {
  uid: "student_uid_1",
  token: {
    email: "student@example.com",
    email_verified: true,
    firebase: { tenant: "APPSC-Group-2-ll5o9" }
  }
};

test("non-admin callers are denied access to centralized configs", async () => {
  const { fns, restore } = buildHarness();
  try {
    await assert.rejects(
      () => fns.listCentralizedConfigs({ auth: STUDENT_AUTH, data: {} }),
      (err) => err.code === "permission-denied"
    );
    await assert.rejects(
      () => fns.upsertCentralizedConfig({
        auth: null,
        data: { appId: "app_1", serviceCategory: "API_KEYS", environment: "PRODUCTION", providerName: "Gemini" }
      }),
      (err) => err.code === "unauthenticated"
    );
  } finally {
    restore();
  }
});

test("secrets are AES-encrypted, masked in list responses, revealed only to super admin, and audited", async () => {
  const { db, fns, restore } = buildHarness();
  try {
    const upsertRes = await fns.upsertCentralizedConfig({
      auth: ADMIN_AUTH,
      data: {
        appId: "andhra-pradesh-appsc-group-2",
        appDisplayName: "APPSC Group 2",
        serviceCategory: "PAYMENT_GATEWAY",
        environment: "PRODUCTION",
        providerName: "Razorpay",
        keyIdentifier: "rzp_live_1234567890",
        secretValue: "rzp_secret_super_sensitive_9876",
        configSettings: { currency: "INR", merchantMode: "LIVE" }
      }
    });

    assert.equal(upsertRes.success, true);
    assert.equal(upsertRes.config.hasSecret, true);
    assert.equal(upsertRes.config.validationStatus, "VALID");
    assert.ok(!JSON.stringify(upsertRes).includes("rzp_secret_super_sensitive_9876"));
    assert.equal(upsertRes.config.maskedValue, maskSecretValue("rzp_secret_super_sensitive_9876"));

    const secretDoc = db.store.get(`app_service_secrets/${upsertRes.config.configId}`);
    assert.ok(secretDoc);
    assert.equal(secretDoc.algorithm, "aes-256-gcm");
    assert.ok(!secretDoc.ciphertext.includes("rzp_secret_super_sensitive_9876"));

    const listRes = await fns.listCentralizedConfigs({
      auth: ADMIN_AUTH,
      data: { appId: "andhra-pradesh-appsc-group-2" }
    });
    assert.equal(listRes.configs.length, 1);
    assert.ok(!JSON.stringify(listRes).includes("rzp_secret_super_sensitive_9876"));

    const revealRes = await fns.revealCentralizedConfigSecret({
      auth: ADMIN_AUTH,
      data: {
        configId: upsertRes.config.configId,
        reason: "Rotating payment gateway webhook key"
      }
    });
    assert.equal(revealRes.secretValue, "rzp_secret_super_sensitive_9876");

    const toggleRes = await fns.setCentralizedConfigStatus({
      auth: ADMIN_AUTH,
      data: { configId: upsertRes.config.configId, isActive: false }
    });
    assert.equal(toggleRes.isActive, false);

    const logsRes = await fns.getConfigAuditLogs({
      auth: ADMIN_AUTH,
      data: { configId: upsertRes.config.configId }
    });
    const actions = logsRes.logs.map((l) => l.action);
    assert.ok(actions.includes("CREATE"));
    assert.ok(actions.includes("REVEAL_SECRET"));
    assert.ok(actions.includes("DEACTIVATE"));
  } finally {
    restore();
  }
});

test("rejects Android signing keystores and Firebase Admin service-account credentials", async () => {
  const { fns, restore } = buildHarness();
  try {
    await assert.rejects(
      () => fns.upsertCentralizedConfig({
        auth: ADMIN_AUTH,
        data: {
          appId: "appsc",
          serviceCategory: "THIRD_PARTY",
          environment: "PRODUCTION",
          providerName: "Android Release Keystore",
          keyIdentifier: "release.jks",
          secretValue: "keystore_pass_123"
        }
      }),
      (err) => err.code === "permission-denied"
    );

    await assert.rejects(
      () => fns.upsertCentralizedConfig({
        auth: ADMIN_AUTH,
        data: {
          appId: "appsc",
          serviceCategory: "FIREBASE",
          environment: "PRODUCTION",
          providerName: "Firebase Admin SDK",
          secretValue: '{"type":"service_account","private_key":"-----BEGIN PRIVATE KEY-----\\nabc"}'
        }
      }),
      (err) => err.code === "permission-denied"
    );
  } finally {
    restore();
  }
});
