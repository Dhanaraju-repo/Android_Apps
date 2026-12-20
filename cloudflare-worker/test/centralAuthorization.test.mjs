import assert from "node:assert/strict";
import test from "node:test";
import {
  authorizeRequest,
  evaluateEntitlement,
  listRegisteredAppIds,
  paymentMayActivate,
} from "../src/centralAuthorization.js";

const DSC = "andhra-pradesh-ap-dsc";
const TET = "andhra-pradesh-ap-tet";
const NOW = 1_800_000_000;

function centralClaims(overrides = {}) {
  return {
    aud: "android-apps-001",
    iss: "https://securetoken.google.com/android-apps-001",
    sub: "uid-central",
    exp: NOW + 3600,
    firebase: { sign_in_provider: "password" },
    ...overrides,
  };
}

function activeEntitlement(appId, uid = "uid-central") {
  return {
    appId,
    uid,
    status: "ACTIVE",
    isProSubscribed: true,
    expiresAt: (NOW + 3600) * 1000,
  };
}

test("registry has 270 unique app ids across 9 projects", () => {
  const ids = listRegisteredAppIds();
  assert.equal(ids.length, 270);
  assert.equal(new Set(ids).size, 270);
});

test("one central uid is authorized per app and does not unlock another app", () => {
  const dsc = authorizeRequest({
    claims: centralClaims(),
    appId: DSC,
    action: "GET_STUDY_PDF",
    nowSec: NOW,
    entitlement: activeEntitlement(DSC),
  });
  const tet = authorizeRequest({
    claims: centralClaims(),
    appId: TET,
    action: "GET_STUDY_PDF",
    nowSec: NOW,
    entitlement: activeEntitlement(DSC),
  });
  assert.equal(dsc.ok, true);
  assert.equal(dsc.uid, "uid-central");
  assert.equal(tet.ok, false);
  assert.equal(tet.code, "APP_SCOPE_MISMATCH");
});

test("client uid and unknown app are rejected", () => {
  const spoofed = authorizeRequest({
    claims: centralClaims(),
    appId: DSC,
    clientUid: "someone-else",
    action: "GET_USER_PROGRESS",
    nowSec: NOW,
    entitlement: null,
  });
  const unknown = authorizeRequest({
    claims: centralClaims(),
    appId: "AP DSC",
    action: "GET_USER_PROGRESS",
    nowSec: NOW,
  });
  const expired = authorizeRequest({
    claims: centralClaims({ exp: NOW - 1 }),
    appId: DSC,
    action: "GET_USER_PROGRESS",
    nowSec: NOW,
  });
  assert.equal(spoofed.code, "UID_MISMATCH");
  assert.equal(unknown.code, "UNKNOWN_APP");
  assert.equal(expired.code, "TOKEN_EXPIRED");
});

test("legacy tenant token cannot cross into another app", () => {
  const decision = authorizeRequest({
    claims: centralClaims({
      aud: "android-apps-001",
      iss: "https://securetoken.google.com/android-apps-001",
      firebase: { tenant: "tn-andhra-pradesh-ap-dsc", sign_in_provider: "password" },
    }),
    appId: TET,
    action: "GET_USER_PROGRESS",
    nowSec: NOW,
  });
  assert.equal(decision.ok, false);
  assert.equal(decision.code, "APP_MISMATCH");
});

test("repeated payment ids cannot activate another entitlement", () => {
  const first = paymentMayActivate({
    orderAppId: DSC,
    requestedAppId: DSC,
    orderUid: "uid-central",
    tokenUid: "uid-central",
    paymentId: "pay_1",
    processedPaymentIds: new Set(),
    paymentStatus: "captured",
  });
  const replay = paymentMayActivate({
    orderAppId: DSC,
    requestedAppId: DSC,
    orderUid: "uid-central",
    tokenUid: "uid-central",
    paymentId: "pay_1",
    processedPaymentIds: new Set(["pay_1"]),
    paymentStatus: "captured",
  });
  const crossApp = paymentMayActivate({
    orderAppId: DSC,
    requestedAppId: TET,
    orderUid: "uid-central",
    tokenUid: "uid-central",
    paymentId: "pay_2",
    processedPaymentIds: new Set(),
    paymentStatus: "captured",
  });
  assert.equal(first.ok, true);
  assert.equal(replay.code, "DUPLICATE_PAYMENT");
  assert.equal(crossApp.code, "APP_MISMATCH");
});

test("entitlement evaluation honors expiryTimestamp fallback, blocks suspended users, and isolates per app", () => {
  const onlyExpiryTimestamp = evaluateEntitlement(
    {
      appId: DSC,
      userId: "uid-central",
      status: "ACTIVE",
      isProSubscribed: true,
      expiryTimestamp: (NOW + 1200) * 1000,
    },
    DSC,
    "uid-central",
    NOW * 1000
  );
  assert.equal(onlyExpiryTimestamp.active, true);
  assert.equal(onlyExpiryTimestamp.code, "ACTIVE");
  assert.equal(onlyExpiryTimestamp.expiresAt, (NOW + 1200) * 1000);

  const suspended = authorizeRequest({
    claims: centralClaims(),
    appId: DSC,
    action: "ACCESS_PREMIUM",
    nowSec: NOW,
    entitlement: {
      ...activeEntitlement(DSC),
      isSuspended: true,
    },
  });
  assert.equal(suspended.ok, false);
  assert.equal(suspended.code, "SUSPENDED");

  const expired = authorizeRequest({
    claims: centralClaims(),
    appId: DSC,
    action: "ACCESS_PREMIUM",
    nowSec: NOW,
    entitlement: {
      ...activeEntitlement(DSC),
      expiresAt: (NOW - 10) * 1000,
    },
  });
  assert.equal(expired.ok, false);
  assert.equal(expired.code, "SUBSCRIPTION_EXPIRED");

  // Same central UID holds AP DSC active entitlement while AP TET remains unpurchased
  const dscAuthorized = authorizeRequest({
    claims: centralClaims(),
    appId: DSC,
    action: "ACCESS_PREMIUM",
    nowSec: NOW,
    entitlement: activeEntitlement(DSC),
  });
  const tetDenied = authorizeRequest({
    claims: centralClaims(),
    appId: TET,
    action: "ACCESS_PREMIUM",
    nowSec: NOW,
    entitlement: null,
  });
  assert.equal(dscAuthorized.ok, true);
  assert.equal(tetDenied.ok, false);
  assert.equal(tetDenied.code, "NOT_PURCHASED");
});

