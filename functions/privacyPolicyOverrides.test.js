"use strict";

const assert = require("node:assert/strict");
const test = require("node:test");
const { createPrivacyPolicyOverrideHandler } = require("./privacyPolicyOverrides");

function createResponse() {
  return {
    headers: {},
    statusCode: 200,
    body: undefined,
    set(name, value) {
      this.headers[name] = value;
      return this;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(body) {
      this.body = body;
      return this;
    }
  };
}

function createDatabase(document) {
  return {
    collection(name) {
      assert.equal(name, "global_admin_configs");
      return {
        doc(id) {
          assert.equal(id, "privacy_policy_override__andhra-pradesh-ap-dsc");
          return {
            async get() {
              return document;
            }
          };
        }
      };
    }
  };
}

test("returns only published, app-specific policy override fields without caching", async () => {
  const handler = createPrivacyPolicyOverrideHandler({
    db: createDatabase({
      exists: true,
      data: () => ({
        isPublished: true,
        updatedAtMs: 1_800_000_000_000,
        customIntro: "  Published notice  ",
        customRetentionNote: "Retention detail",
        privacyEmail: "privacy@example.test",
        grievanceEmail: "grievance@example.test",
        supportPhone: "+91 94935 12768",
        updatedBy: "private-admin@example.test",
        internalNote: "must not be exposed"
      })
    })
  });
  const response = createResponse();

  await handler({
    method: "GET",
    path: "/api/privacy-policy-overrides/andhra-pradesh-ap-dsc"
  }, response);

  assert.equal(response.statusCode, 200);
  assert.equal(response.headers["Cache-Control"], "no-store, max-age=0");
  assert.deepEqual(response.body, {
    appId: "andhra-pradesh-ap-dsc",
    isPublished: true,
    updatedAtMs: 1_800_000_000_000,
    customIntro: "Published notice",
    customRetentionNote: "Retention detail",
    privacyEmail: "privacy@example.test",
    grievanceEmail: "grievance@example.test",
    supportPhone: "+91 94935 12768"
  });
});

test("does not return unpublished customizations", async () => {
  const handler = createPrivacyPolicyOverrideHandler({
    db: createDatabase({
      exists: true,
      data: () => ({ isPublished: false, customIntro: "Draft only" })
    })
  });
  const response = createResponse();

  await handler({
    method: "GET",
    path: "/api/privacy-policy-overrides/andhra-pradesh-ap-dsc"
  }, response);

  assert.equal(response.statusCode, 200);
  assert.equal(response.body.isPublished, false);
  assert.equal(response.body.customIntro, "");
});

test("returns the generated app policy when no Admin Panel override exists", async () => {
  const handler = createPrivacyPolicyOverrideHandler({
    db: createDatabase({ exists: false })
  });
  const response = createResponse();

  await handler({
    method: "GET",
    path: "/api/privacy-policy-overrides/andhra-pradesh-ap-dsc"
  }, response);

  assert.equal(response.statusCode, 200);
  assert.equal(response.body.isPublished, true);
  assert.equal(response.body.customIntro, "");
  assert.equal(response.body.privacyEmail, "");
});

test("rejects non-GET requests and malformed app identifiers", async () => {
  const handler = createPrivacyPolicyOverrideHandler({ db: createDatabase({ exists: false }) });
  const methodResponse = createResponse();
  await handler({ method: "POST", path: "/api/privacy-policy-overrides/andhra-pradesh-ap-dsc" }, methodResponse);
  assert.equal(methodResponse.statusCode, 405);

  const pathResponse = createResponse();
  await handler({ method: "GET", path: "/api/privacy-policy-overrides/invalid_app_id" }, pathResponse);
  assert.equal(pathResponse.statusCode, 400);
});

test("returns a service error when Firestore cannot be read", async () => {
  const handler = createPrivacyPolicyOverrideHandler({
    db: {
      collection() {
        return { doc: () => ({ get: async () => { throw new Error("offline"); } }) };
      }
    }
  });
  const response = createResponse();
  const originalError = console.error;
  console.error = () => {};
  try {
    await handler({
      method: "GET",
      path: "/api/privacy-policy-overrides/andhra-pradesh-ap-dsc"
    }, response);
  } finally {
    console.error = originalError;
  }

  assert.equal(response.statusCode, 503);
  assert.equal(response.body.error, "The latest policy update is temporarily unavailable.");
});
