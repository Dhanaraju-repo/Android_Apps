"use strict";

const assert = require("node:assert/strict");
const test = require("node:test");
const {
  calculateSubscriptionPeriod,
  toPaise,
} = require("./paymentProviders");

test("converts only positive INR amounts with at most two decimal places", () => {
  assert.equal(toPaise(100), 10000);
  assert.equal(toPaise("12.34"), 1234);
  assert.equal(toPaise(0), null);
  assert.equal(toPaise(-1), null);
  assert.equal(toPaise(1.001), null);
  assert.equal(toPaise(Number.MAX_VALUE), null);
});

test("extends a paid renewal from the current expiry and starts expired subscriptions now", () => {
  const day = 24 * 60 * 60 * 1000;
  assert.deepEqual(calculateSubscriptionPeriod(1000, 5000, 30), {
    startDate: 5000,
    expiryTimestamp: 5000 + 30 * day,
  });
  assert.deepEqual(calculateSubscriptionPeriod(5000, 1000, 30), {
    startDate: 5000,
    expiryTimestamp: 5000 + 30 * day,
  });
  assert.throws(() => calculateSubscriptionPeriod(1, 0, 0), /invalid/);
});
