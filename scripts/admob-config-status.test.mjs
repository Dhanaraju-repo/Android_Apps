import assert from 'node:assert/strict';
import test from 'node:test';
import { classifyAdMobEntry } from './admob-config-status.mjs';

const publisherDigits = '3955274649048436';
const configuredEntry = {
  adsEnabled: false,
  admobAppId: `ca-app-pub-${publisherDigits}~1234567891`,
  interstitialUnitId: `ca-app-pub-${publisherDigits}/1234567892`,
  rewardedUnitId: `ca-app-pub-${publisherDigits}/1234567893`,
  bannerUnitId: '',
  nativeUnitId: '',
  appOpenUnitId: ''
};

test('complete required IDs are CONFIGURED independently of adsEnabled and optional formats', () => {
  assert.deepEqual(classifyAdMobEntry(configuredEntry, publisherDigits), {
    registrationStatus: 'CONFIGURED',
    adsStatus: 'ADS_DISABLED',
    validRequiredIdsCount: 3,
    missingRequiredIds: [],
    invalidRequiredIds: []
  });
});

test('ads status reflects the flag without changing ID registration status', () => {
  const result = classifyAdMobEntry({ ...configuredEntry, adsEnabled: true }, publisherDigits);
  assert.equal(result.registrationStatus, 'CONFIGURED');
  assert.equal(result.adsStatus, 'ADS_ENABLED');
});

test('missing, invalid, and duplicate required IDs are PARTIAL', () => {
  const missing = classifyAdMobEntry(
    { ...configuredEntry, rewardedUnitId: '' },
    publisherDigits
  );
  assert.equal(missing.registrationStatus, 'PARTIAL');
  assert.deepEqual(missing.missingRequiredIds, ['rewardedUnitId']);

  const invalid = classifyAdMobEntry(
    { ...configuredEntry, interstitialUnitId: 'not-an-ad-unit-id' },
    publisherDigits
  );
  assert.equal(invalid.registrationStatus, 'PARTIAL');
  assert.deepEqual(invalid.invalidRequiredIds, [
    { field: 'interstitialUnitId', reason: 'invalid format' }
  ]);

  const duplicate = classifyAdMobEntry(
    configuredEntry,
    publisherDigits,
    new Set([configuredEntry.rewardedUnitId])
  );
  assert.equal(duplicate.registrationStatus, 'PARTIAL');
  assert.deepEqual(duplicate.invalidRequiredIds, [
    { field: 'rewardedUnitId', reason: 'duplicate ID' }
  ]);
});
