"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { resolveCentralScope, canonicalAppId } = require("../centralIdentity");
const registry = require("../app-registry.json");

test("central scope accepts one uid and rejects spoofed or unknown apps", () => {
  const context = {
    auth: {
      uid: "uid-central",
      token: {
        aud: "android-apps-001",
        firebase: { sign_in_provider: "password" },
      },
    },
  };
  const scope = resolveCentralScope(context, "andhra-pradesh-ap-dsc", "android-apps-001");
  assert.equal(scope.ok, true);
  assert.equal(scope.uid, "uid-central");
  assert.equal(scope.identityMode, "central");
  assert.equal(scope.tenantId, "central-identity");
  assert.notEqual(scope.appId, "andhra-pradesh-ap-tet");

  const unknown = resolveCentralScope(context, "AP DSC", "android-apps-001");
  assert.equal(unknown.ok, false);

  const legacy = resolveCentralScope(
    {
      auth: {
        uid: "uid-legacy",
        token: { aud: "project-a", firebase: { tenant: "tenant-a" } },
      },
    },
    "app-a",
    "project-a"
  );
  assert.equal(legacy.code, "not-central");
  assert.equal(canonicalAppId("andhra-pradesh-ap-dsc"), "andhra-pradesh-ap-dsc");
});

test("one central uid resolves across every registered app", () => {
  const context = {
    auth: {
      uid: "shared-central-uid",
      token: {
        aud: "android-apps-001",
        firebase: { sign_in_provider: "google.com" },
      },
    },
  };

  assert.equal(registry.apps.length, 270);
  for (const app of registry.apps) {
    const scope = resolveCentralScope(context, app.appId, "android-apps-001");
    assert.equal(scope.ok, true, app.appId);
    assert.equal(scope.uid, "shared-central-uid", app.appId);
    assert.equal(scope.appId, app.appId, app.appId);
    assert.equal(scope.identityMode, "central", app.appId);
  }
});

test("data-project token cannot become central merely because the function project is central", () => {
  const context = {
    auth: {
      uid: "data-project-user",
      token: {
        aud: "android-apps-002",
        firebase: { sign_in_provider: "password" },
      },
    },
  };
  const scope = resolveCentralScope(context, "andhra-pradesh-ap-dsc", "android-apps-001");
  assert.equal(scope.ok, false);
  assert.equal(scope.code, "not-central");
});
