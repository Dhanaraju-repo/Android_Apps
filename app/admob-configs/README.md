# Learning Academy — Central AdMob Registry (264 Apps)

This folder manages production Google AdMob configuration for all 264 Android applications under one central AdMob publisher account (`sobhadhanaraju1@gmail.com`), while keeping the existing Firebase account (`sobhadhanaraju2@gmail.com`), package names, subscriptions, and Google Play Billing integrations unchanged.

## File Structure

- `admob_registry.json` — Single source of truth for all 264 applications.
- `scripts/validate_admob_config.mjs` — Validates uniqueness, publisher ownership, format, demo/placeholder rejection, 264-app catalog alignment, and generates `app/build/reports/admob-audit-report.csv`.
- `docs/app-ads.txt` — Authorized Digital Sellers record ready to host on the developer website root.

## Build Behavior

- **Debug builds (`assembleDebug`)**: Always use Google's official test App ID and test Ad Unit IDs (`ca-app-pub-3940256099942544`) with registered test devices (`AdRequest.DEVICE_ID_EMULATOR` plus optional `testDeviceIds` / `ADMOB_TEST_DEVICE_IDS`). Live production ads are never requested in Debug builds.
- **Release builds (`assembleRelease` / `bundleRelease`)**:
  - When an app has `adsEnabled: true` and a valid, unique, non-demo `admobAppId` matching the central `publisherId`, Gradle injects that exact App ID into `AndroidManifest.xml` and exposes each format's own validated Ad Unit ID via `BuildConfig`.
  - When an app is awaiting registration (`admobAppId` blank or `adsEnabled: false`), Gradle omits `com.google.android.gms.ads.APPLICATION_ID`, keeps `MobileAdsInitProvider` removed, and sets `BuildConfig.ADMOB_ADS_CONFIGURED = false` so the app launches safely with ads disabled.
  - Format isolation: blank/invalid unit IDs disable only that specific format — another format's or another app's ID is never substituted.

## How to Onboard an App

1. Register the Android app in AdMob (`sobhadhanaraju1@gmail.com`) using the exact `package` name from `admob_registry.json`.
2. Create separate Ad Units for each format you want to serve (Banner, Interstitial, Rewarded, Native, and optionally App Open).
3. Update `publisherId` once at the top of `admob_registry.json` (`pub-XXXXXXXXXXXXXXXX`).
4. For that app entry, set:
   - `"status": "REGISTERED"`
   - `"adsEnabled": true`
   - `"admobAppId": "ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY"`
   - Format unit IDs you created (`bannerUnitId`, `interstitialUnitId`, `rewardedUnitId`, `nativeUnitId`, `appOpenUnitId`). Leave unused formats blank.
5. Run:
   ```bash
   node scripts/validate_admob_config.mjs
   ./gradlew :app:verifyAdMobConfiguration -PappId=<app-id> -PstrictAdMobValidation=true
   ```
6. Verify the generated `app-ads.txt` line on your developer website domain:
   ```text
   google.com, pub-XXXXXXXXXXXXXXXX, DIRECT, f08c47fec0942fa0
   ```
