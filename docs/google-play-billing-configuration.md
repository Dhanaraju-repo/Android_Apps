# Google Play Billing Configuration

The code does not invent Google Play product IDs or base-plan IDs. The following
configuration must be supplied for each published Android app before Google Play
Billing can be enabled.

## Android Build Configuration

Set `GOOGLE_PLAY_BASE_PLAN_IDS_JSON` as a Gradle property, environment variable,
or `.env` value. It is compiled into `BuildConfig` and must contain the exact
base-plan IDs from Play Console.

```json
{
  "app-id:1_month": "<exact-base-plan-id>",
  "app-id:3_months": "<exact-base-plan-id>",
  "app-id:6_months": "<exact-base-plan-id>",
  "app-id:12_months": "<exact-base-plan-id>",
  "app-id:1_day_pass": "<exact-base-plan-id>"
}
```

An app-specific key (`appId:planId`) takes precedence. A plan-only key is also
supported when the same base-plan ID is shared by every app.

The Android product ID is derived from the app tenant ID:

```text
<app-id-with-hyphens-replaced-by-underscores>_<plan-suffix>
```

The exact product IDs and base-plan IDs must be created and activated in Google
Play Console. The code fails closed when a required base-plan ID is missing.

## Firebase Project 001 Configuration

Create the Secret Manager secret `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` with the
complete JSON credentials for a dedicated Google Cloud service account. Never
store this secret in source control or in the Android APK.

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

- Exact subscription product IDs for each app.
- Exact base-plan IDs for each plan.
- Exact offer IDs, if offers are used.
- Android package name for each app.
- Google Play service-account identity and Secret Manager secret version.
- Pub/Sub topic and push-subscription audience.
- Internal-testing account list and testing track.
