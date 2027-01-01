# Google Play Billing Configuration

## App-scoped manifest

`config/google-play-billing.json` is the checked-in registry and bootstrap
configuration for Play product and base-plan IDs. It contains a separate entry for every app in
`app/src/main/assets/apps_config.json`, keyed by canonical app ID. Each entry
binds the app to its package name and maps each plan ID to both Console IDs:

```json
{
  "schemaVersion": 1,
  "apps": {
    "app-id": {
      "packageName": "com.example.app",
      "plans": {
        "1_month": {
          "productId": "<VERIFY_FROM_PLAY_CONSOLE>",
          "basePlanId": "<VERIFY_FROM_PLAY_CONSOLE>"
        }
      }
    }
  }
}
```

The checked-in manifest lists all 264 registered apps. APPSC Group 2 has four
preserved Product ID/Base Plan ID pairs. The checked-in manifest records all
four as verified, based on persisted Android Publisher API verification
metadata; this documentation and the local audit do not make a fresh API query.
Product IDs and Base Plan IDs for other apps remain references until verified.
Do not replace a reference with a guessed value.

Subscription prices and exam/job-level tiers are maintained per app in this
manifest and the compact Android pricing asset. The reviewed tier schedule and
Console-ready reference files can be regenerated with:

```text
node scripts/generate-learning-academy-subscription-pricing.mjs
node scripts/google-play-billing-audit.mjs
```

The generated CSV/Markdown/JSON files are local preparation artifacts only.
They do not change Google Play Console. Product ID/Base Plan ID reference values
must be checked against the exact app in Play Console before use; existing
configured IDs are preserved.

The Gradle build validates registry coverage, app IDs, package names and
required plan mappings. By default, it embeds only the selected app's entry in
`BuildConfig.GOOGLE_PLAY_BILLING_CONFIG_JSON`. Debug and Release use the same
selected entry; Release packaging is blocked until the selected app's Product
IDs and Base Plan IDs are configured. Debug builds can be produced with
placeholders, but checkout fails with an app/plan/field-specific configuration
error until a server-verified app configuration is published.

APPSC Group 2's local verification metadata can be checked without an Admin
Panel action:

```text
node scripts/verify-appsc-group-2-google-play-billing.mjs
node scripts/verify-appsc-group-2-google-play-billing.mjs --apply
```

The script uses the read-only Android Publisher `subscriptions.get` endpoint
for only APPSC Group 2, then matches the configured Base Plan ID and checks its
state in that response's `basePlans` array. Supply
`GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` or Application Default Credentials whose
authenticated principal has access to this package and whose token includes
the Android Publisher OAuth scope. A Play Console role does not add that OAuth
scope to an unrelated local ADC identity. `--apply` updates only that app's
verification flags/status in the source manifest and compact pricing asset, and
only for values returned by the API; missing access or transient errors leave
metadata unchanged. This check does not publish Firebase billing configuration
or change any Play Console plan. Runtime checkout still requires the existing
verified, app-scoped server configuration and server-side purchase verification.

## Super Admin workflow

The APPSC Group 2 Admin Panel reads the local 264-app manifest for its audit
list, and reads app-scoped published/draft records from
`global_admin_configs/google_play_billing__{appId}`. A Super Admin can save a
draft, then publish only after the backend checks every Product ID, Base Plan
ID and non-empty Offer ID against the Android Publisher API for that app's
exact package. Checkout and restore use only that app's published record;
unpublishing disables new purchases without revoking existing subscriptions.
No configuration is shared by plan name across apps.

After publish, use **Copy verified build config** in that app's editor. Supply
the copied JSON as the `GOOGLE_PLAY_BILLING_CONFIG_JSON` Gradle property or
environment variable when building that same app. The JSON must include the
exact app ID, package name and all four supported plan mappings. Gradle rejects another
app's ID/package, incomplete mappings, malformed IDs and placeholders. Debug
and Release consume the same app-scoped override; without an override, Gradle
uses the checked-in manifest. Keep the override out of unrelated apps and
confirm it is from the matching published configuration.

Runtime purchases remain disabled unless the matching app's server-side
configuration is published and verified. Build-time identifiers alone do not
enable checkout.

## Diagnosing Android price lookup

The subscription screen loads prices from Google Play `ProductDetails`; prices
in the app catalog are used only to confirm the configured amount. A missing or
mismatched Play price keeps checkout disabled. A failed lookup can be retried
from the selected plan's purchase area; a failure for one published plan does
not prevent other valid plans from loading.

For device diagnostics, capture the billing tags while opening the subscription
screen, changing plans, retrying, and launching checkout:

```text
adb logcat -s BillingPaymentManager:D GooglePlayBillingConfig:E
```

Check the logged billing response code/debug message, ProductDetails
unfetched-product status, returned base plan/offer IDs, and selected app package.
Then confirm the `global_admin_configs/google_play_billing__{appId}` document
is published for that exact app and package, and that each enabled plan's
Product ID/Base Plan ID is verified. In Play Console, separately confirm the
subscription and prepaid base plan are active and available in the tester's
country. Install the signed Release build from the eligible Google Play
Internal Testing track and use an opted-in tester account with Play Store
access; sideloaded builds and unrelated Play accounts do not verify this
distribution path.

On Android, Google Play Billing is enabled by default while Razorpay and
Cashfree are disabled by default. Their integrations and Admin Panel controls
remain available. Existing global or app-specific gateway settings override
these defaults; disable both gateways for the relevant scope in the Admin Panel
to ensure only Google Play is displayed.

Run these checks from the repository root:

```text
gradlew.bat :app:verifySelectedGooglePlayBillingConfiguration -PappId=<app-id>
gradlew.bat :app:verifyGooglePlayBillingConfiguration
```

The selected-app task checks the app being built, including a supplied
app-scoped override. The all-app task reports every unverified field across the
checked-in registry. A plan not present in the selected
app's manifest fails closed; there is no global plan-only lookup or synthetic
`custom` product fallback.

The previous `GOOGLE_PLAY_BASE_PLAN_IDS_JSON` Gradle property, environment
variable and `.env` setting are deprecated and rejected when non-empty. Remove
it and configure IDs only in the app-scoped manifest or the matching
app-scoped build override. Product/Base Plan mappings are compiled into an APK,
so changing them requires rebuilding that app.

## Firebase Project 001 Configuration

Create the Secret Manager secret `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` with the
complete JSON credentials for a dedicated Google Cloud service account. Never
store this secret in source control or in the Android APK.

Configure the Functions runtime with the exact Super Admin `ADMIN_UID` and
authorized `ADMIN_TENANT_ID`. Google Play billing Admin operations fail closed
when `ADMIN_UID` is missing and verify the UID, Firebase token audience, and
Admin tenant before accepting changes. The selected app must also exist in the
central `tenant_auth_configs` registry with a package name, Firebase project,
and Firebase Auth tenant mapping; those app-specific mappings may differ from
the Super Admin's project and tenant.

Set the Firebase Functions parameter `GOOGLE_PLAY_RTDN_AUDIENCE` to the HTTPS
audience configured for the Pub/Sub push endpoint. The Pub/Sub push request must
carry a valid Google-signed bearer token for that audience.

The service account must have the minimum Android Publisher API permissions
required to read and acknowledge subscriptions. The Android Publisher API must
be enabled for the linked Google Cloud project.

## Tenant Configuration

Each `tenant_auth_configs/{appId}` document must contain the exact Android
package name in `packageName`. The callable verification endpoint rejects a
package name that does not match this document.

The app package name, Firebase project, Firebase Auth tenant, app ID and UID
must all match before a Google Play purchase can activate a subscription.

## Real-time Developer Notifications

Configure Google Play Real-time Developer Notifications to publish to a Pub/Sub
topic whose push endpoint is the deployed `googlePlayRtdn` HTTPS Function.

The Pub/Sub push subscription must:

- Use the configured `GOOGLE_PLAY_RTDN_AUDIENCE`.
- Send `Authorization: Bearer <Google-signed JWT>`.
- Retry failed deliveries.

The RTDN function synchronizes existing Google Play purchases. It does not create
a new entitlement for an unknown purchase token because no authenticated UID is
present in the Pub/Sub message.

## Console Requirements Still Needed

The following values cannot be inferred from source and must be supplied by the
operator:

- Exact Google Play Product IDs and Base Plan IDs for each app and plan.
- Exact offer IDs, if offers are used.
- Android package name for each app.
- Google Play service-account identity and Secret Manager secret version.
- Pub/Sub topic and push-subscription audience.
- Internal-testing account list and testing track.

Verify each ID against the matching app/package in Play Console before replacing
its placeholder. The build-time app/package binding and runtime app identity
check prevent one app from falling back to another app's billing configuration.
