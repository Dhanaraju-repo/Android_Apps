const DEMO_PUB_DIGITS = '3940256099942544';
const APP_ID_RE = /^ca-app-pub-(\d{16})~(\d{10})$/;
const UNIT_ID_RE = /^ca-app-pub-(\d{16})\/(\d{10})$/;
const PLACEHOLDER_MARKERS = ['test', 'demo', 'example', 'placeholder', 'xxxx', 'sample', 'fake'];

export const REQUIRED_ADMOB_ID_FIELDS = Object.freeze([
  ['admobAppId', true],
  ['interstitialUnitId', false],
  ['rewardedUnitId', false]
]);

export function validateAdMobId(value, isAppId, expectedPubDigits) {
  const trimmed = String(value ?? '').trim();
  if (!trimmed) return null;
  const lower = trimmed.toLowerCase();
  if (PLACEHOLDER_MARKERS.some((marker) => lower.includes(marker))) {
    return 'contains placeholder marker';
  }
  const match = (isAppId ? APP_ID_RE : UNIT_ID_RE).exec(trimmed);
  if (!match) return 'invalid format';
  const [, pubDigits, suffix] = match;
  if (pubDigits === DEMO_PUB_DIGITS) return 'uses Google demo publisher ID';
  if (/^0+$/.test(pubDigits) || /^0+$/.test(suffix) || suffix === '1234567890') {
    return 'uses dummy/zero sequence';
  }
  if (expectedPubDigits && pubDigits !== expectedPubDigits) {
    return `publisher ${pubDigits} does not match central publisher ${expectedPubDigits}`;
  }
  return null;
}

export function classifyAdMobEntry(entry, expectedPubDigits, duplicateIds = new Set()) {
  const missingRequiredIds = [];
  const invalidRequiredIds = [];
  let validRequiredIdsCount = 0;

  for (const [field, isAppId] of REQUIRED_ADMOB_ID_FIELDS) {
    const value = String(entry?.[field] ?? '').trim();
    if (!value) {
      missingRequiredIds.push(field);
      continue;
    }

    const error = validateAdMobId(value, isAppId, expectedPubDigits);
    if (error) {
      invalidRequiredIds.push({ field, reason: error });
    } else if (duplicateIds.has(value)) {
      invalidRequiredIds.push({ field, reason: 'duplicate ID' });
    } else {
      validRequiredIdsCount += 1;
    }
  }

  return {
    registrationStatus: missingRequiredIds.length === 0 && invalidRequiredIds.length === 0
      ? 'CONFIGURED'
      : 'PARTIAL',
    adsStatus: entry?.adsEnabled === true ? 'ADS_ENABLED' : 'ADS_DISABLED',
    validRequiredIdsCount,
    missingRequiredIds,
    invalidRequiredIds
  };
}
