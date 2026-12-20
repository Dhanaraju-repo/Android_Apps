import test from "node:test";
import assert from "node:assert/strict";
import registry from "../src/app-registry.json" with { type: "json" };
import { authorizeRequest } from "../src/centralAuthorization.js";

const claims = {
  sub: "shared-central-uid",
  aud: "android-apps-001",
  iss: "https://securetoken.google.com/android-apps-001",
  exp: Math.floor(Date.now() / 1000) + 3600,
  firebase: { sign_in_provider: "password" },
};

test("one central uid is authorized for all 270 registered apps", () => {
  assert.equal(registry.apps.length, 270);
  for (const app of registry.apps) {
    const decision = authorizeRequest({
      claims,
      appId: app.appId,
      action: "GET_USER_PROGRESS",
    });
    assert.equal(decision.ok, true, app.appId);
    assert.equal(decision.uid, claims.sub, app.appId);
    assert.equal(decision.appId, app.appId, app.appId);
    assert.equal(decision.identityMode, "central", app.appId);
  }
});

test("central UID cannot override the verified token subject or another app", () => {
  const spoofedUid = authorizeRequest({
    claims,
    appId: registry.apps[0].appId,
    clientUid: "another-user",
    action: "GET_USER_PROGRESS",
  });
  assert.equal(spoofedUid.ok, false);
  assert.equal(spoofedUid.code, "UID_MISMATCH");

  const unknownApp = authorizeRequest({
    claims,
    appId: "not-registered",
    action: "GET_USER_PROGRESS",
  });
  assert.equal(unknownApp.ok, false);
  assert.equal(unknownApp.code, "UNKNOWN_APP");
});
