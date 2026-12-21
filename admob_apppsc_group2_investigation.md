# APPSC Group 2 AdMob read-only investigation

- Generated: 2026-12-21 (UTC)
- AdMob publisher account: `pub-3955274649048436`
- OAuth scope used: `https://www.googleapis.com/auth/admob.readonly`
- API operations: `accounts.list`, `accounts.apps.list`, and `accounts.adUnits.list`
- API errors: None
- No AdMob, Android source, or Firebase configuration was changed.

## App identity and approval state

| Field | Verified value |
|---|---|
| AdMob App ID | `ca-app-pub-3955274649048436~5487222121` |
| AdMob display name | APPSC GROUP 2 |
| Platform | ANDROID |
| Registry package ID | `com.independent.examapps.andhrapradesh.appscgroup2` |
| API approval state | `ACTION_REQUIRED` |
| API `linkedAppInfo` / `appStoreId` | Not returned |
| API manual app info | Display name only |

The official AdMob API discovery schema defines `ACTION_REQUIRED` as: “The app
requires additional user action to be approved,” and points to Google's app
readiness guidance. This status **does not by itself mean the AdMob account is
suspended**. The API does not include the specific action or a policy issue
description. The published `accounts.apps` resource exposes `list`, not a
separate `get` method; the status above came from the live apps list response.

Google's readiness guidance says a published app must be available in a
supported store and linked to that store in AdMob for readiness review. The API
response did not include `linkedAppInfo` or an app store ID, which is consistent
with an app created as manual/unpublished rather than a linked store listing.
That makes supported-store linking and confirming the listing/package the first
dashboard checks to make, but the API alone cannot prove this is the only
required action.

## Existing Ad Units

All three Ad Units are associated by API with the verified APPSC Group 2 App ID.

| Ad Unit ID | Display name | API format | API ad types |
|---|---|---|---|
| `ca-app-pub-3955274649048436/1376586720` | APPSC_Group2_Rewarded interstitial | `REWARDED_INTERSTITIAL` | RICH_MEDIA, VIDEO |
| `ca-app-pub-3955274649048436/2846773035` | APPSC_Group2_Banner | `BANNER` | RICH_MEDIA, VIDEO |
| `ca-app-pub-3955274649048436/3365647784` | APPSC_Group2_Interstitial | `INTERSTITIAL` | RICH_MEDIA, VIDEO |

The read-only AdMob API does not provide a separate per-unit approval or serving
readiness state in these list results. No native, app-open, or standard
`REWARDED` Ad Unit was returned for this app. The published `accounts.adUnits`
resource likewise exposes `list`, not an individual `get` method; the three
units above came from the live list response.

## Store listing and app-ads.txt checks

- **Store listing/link verification:** The app API result has `manualAppInfo`
  with a display name but no `linkedAppInfo` / `appStoreId`. The authoritative
  app registry supplies the Android package above, but the AdMob API result does
  not verify it against a store listing. Confirm in AdMob's Apps / App settings
  that the app is linked to the correct publicly available supported-store
  listing and that its package name matches.
- **app-ads.txt:** Its crawl, verification, and status are not exposed by the
  AdMob API fields available here. Google says app-ads.txt discovery depends on
  a developer website in the supported store listing and a correctly published
  file at the site's root. Check the AdMob app-ads.txt page/status and the
  store listing's developer website. This audit did not fetch or change any
  website or app-ads.txt file.
- **Exact ACTION_REQUIRED action:** Not available through the API. Check the
  AdMob dashboard's app readiness details and Policy center for the actionable
  explanation; do not infer account suspension from this state.

## Existing Android integration comparison

The production IDs returned by AdMob are **not currently present** in the
scanned Android source:

- The manifest `com.google.android.gms.ads.APPLICATION_ID` is set to Google's
  sample App ID.
- The runtime `AdManagementConfig` default and deserialization fallbacks also
  use Google's sample App ID.
- All five runtime Ad Unit defaults and fallbacks are Google's sample test Ad
  Unit IDs.
- `isTestMode` defaults to `true`. `AdMobConsentManager` configures the emulator
  as a test device when test mode is enabled and initializes Mobile Ads when
  ads are eligible.
- The current source's Ad Unit loading paths use Banner, Interstitial,
  Rewarded, Native, and App Open formats. There is a `RewardedAd` load call, but
  the remote Ad Unit is specifically `REWARDED_INTERSTITIAL`, a distinct format.
- The working-tree [app build file](./app/build.gradle.kts) is already modified
  and ends partway through `resolveTenantIdentity`; it currently has no visible
  dependencies block. The version catalog declares AdMob SDK `23.6.0` and UMP
  `3.1.0`, but those aliases alone do not prove that the app module includes
  them. Build-level SDK dependency and manifest-placeholder configuration could
  not be verified from the current file. This existing change was not altered.

The API-returned APPSC Group 2 production App ID and all three production Ad
Unit IDs differ from the source values. As a result, the current static/runtime
defaults are test configuration, not the verified APPSC Group 2 production
configuration.

## Google sample test IDs found in Android source

All six distinct IDs below use Google's sample publisher ID
`3940256099942544`; they are test IDs, not APPSC Group 2 production IDs.

| Sample ID | Type | Source locations |
|---|---|---|
| `ca-app-pub-3940256099942544~3347511713` | App ID | [AndroidManifest.xml](./app/src/main/AndroidManifest.xml#L63); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L65); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L676) |
| `ca-app-pub-3940256099942544/6300978111` | Banner | [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L95); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L696) |
| `ca-app-pub-3940256099942544/1033173712` | Interstitial | [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L96); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L697) |
| `ca-app-pub-3940256099942544/5224354917` | Rewarded | [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L97); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L698) |
| `ca-app-pub-3940256099942544/2247696110` | Native | [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L98); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L699) |
| `ca-app-pub-3940256099942544/9257395921` | App open | [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L99); [SubscriptionAdManager.kt](./app/src/main/java/com/example/util/SubscriptionAdManager.kt#L700) |

## Production integration recommendation

1. In AdMob, first resolve the dashboard's specific `ACTION_REQUIRED` item.
   Verify/link the publicly available supported-store listing and matching
   package where applicable; separately inspect the app-ads.txt status and
   Policy center. Neither store verification nor app-ads.txt status can be
   conclusively diagnosed by the API response alone.
2. Keep the existing App ID
   `ca-app-pub-3955274649048436~5487222121` and existing Ad Unit IDs unchanged.
   For an APPSC Group 2 production build, configure the manifest with that
   exact App ID and only use existing IDs in code paths with matching formats:
   Banner -> `.../2846773035`; Interstitial -> `.../3365647784`.
3. Do not pass the existing `REWARDED_INTERSTITIAL` ID to the source's standard
   `RewardedAd` loader. Either add an explicitly compatible rewarded-interstitial
   implementation in a separately approved code change, or leave that format
   disabled until then.
4. Do not assign these three IDs to Native or App Open placements. No such
   production units were returned. Do not use the test Rewarded ID as a
   production substitute. If those formats are desired, decide their
   configuration separately; this audit did not create any units.
5. Keep Google's sample IDs only for test builds/test requests. Make production
   activation an explicit per-app/build configuration so the APPSC Group 2 IDs
   are not accidentally shared with the other 269 app identities.
6. Before any production build change, restore/repair the existing incomplete
   app build configuration through a separately approved task, and confirm the
   Google Mobile Ads and UMP dependencies are actually declared for the app
   module. This investigation did not modify that file.

These are recommendations only; this investigation made no configuration
changes.

## Sources

- [AdMob API REST resource: accounts.apps](https://developers.google.com/admob/api/reference/rest/v1/accounts.apps)
- [AdMob API REST resource: accounts.adUnits](https://developers.google.com/admob/api/reference/rest/v1/accounts.adUnits)
- [Google app readiness guidance](https://support.google.com/admob/answer/10564477)
- [Google app setup and store linking guidance](https://support.google.com/admob/answer/9989980)
- [Google app-ads.txt setup guidance](https://support.google.com/admob/answer/9363762)
- [Google Mobile Ads Android quick start](https://developers.google.com/admob/android/quick-start)
