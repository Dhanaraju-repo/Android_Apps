# Learning Academy AdMob configuration audit

- Generated (UTC): 2026-12-21T06:32:08.326054+00:00
- Authoritative registry: `app/src/main/assets/apps_config.json`
- Registry identities: 270 (required: 270)
- Remote AdMob apps retrieved: 1
- Remote Ad Units retrieved: 3
- API app listing complete: True
- API Ad Unit listing complete: True
- Classification totals: REGISTERED=1, NOT_REGISTERED=269, NEEDS_MANUAL_VERIFICATION=0

## APPSC Group 2

- Classification: REGISTERED
- Existing AdMob App ID: ca-app-pub-3955274649048436~5487222121
- Remote app approval state: ACTION_REQUIRED
- Linked package ID from AdMob: Not exposed for this manually added app
- Existing Ad Units returned by AdMob API: 3
- App and Ad Unit IDs were only read; none were created, deleted, or changed.

Existing APPSC Group 2 Ad Units:
- `ca-app-pub-3955274649048436/1376586720` — APPSC_Group2_Rewarded interstitial (REWARDED_INTERSTITIAL)
- `ca-app-pub-3955274649048436/2846773035` — APPSC_Group2_Banner (BANNER)
- `ca-app-pub-3955274649048436/3365647784` — APPSC_Group2_Interstitial (INTERSTITIAL)

## Android source configuration

- Source files scanned: 497
- Distinct AdMob IDs found: 6
- Google sample test IDs found: 6
- Source mismatch groups against APPSC Group 2 production IDs: 2

The source scan is read-only. Google sample IDs are reported as configured values and were not replaced.

## Duplicate and mismatch checks

- Duplicate remote App IDs: 0
- Duplicate remote Ad Unit IDs: 0
- Distinct source ID values repeated in code: 6
- Unmatched remote AdMob apps: 0

## API/authentication errors

- None.

## Source/production ID mismatches

- app_id: remote ID(s) `ca-app-pub-3955274649048436~5487222121`; source ID(s) `ca-app-pub-3940256099942544~3347511713`. The APPSC Group 2 production App ID is not present in the scanned Android source.
- ad_unit_id: remote ID(s) `ca-app-pub-3955274649048436/1376586720, ca-app-pub-3955274649048436/2846773035, ca-app-pub-3955274649048436/3365647784`; source ID(s) `ca-app-pub-3940256099942544/1033173712, ca-app-pub-3940256099942544/2247696110, ca-app-pub-3940256099942544/5224354917, ca-app-pub-3940256099942544/6300978111, ca-app-pub-3940256099942544/9257395921`. Existing APPSC Group 2 Ad Unit IDs are not present in the scanned Android source.

No AdMob write endpoint was called. Firebase configuration and Android source files were not modified.
