<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/817fd8e3-f80a-4220-8151-662774221563

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Run the app on an emulator or physical device. Debug builds use Android Gradle's standard debug signing configuration.
6. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

## Building tenant Android App Bundles

The tenant catalog is `app/src/main/assets/apps_config.json`. Tenant-specific launcher resources live in `app/tenant-icons/<app-config-id>/res`; Gradle selects the matching icon set using the requested catalog ID. Tenants without a dedicated icon set use `app/tenant-icons/default/res`. The manifest label and in-app branding are resolved from that tenant's catalog record.

Build one tenant's **signed release AAB** by passing its exact catalog `id`:

```bash
gradle :app:exportTenantReleaseAab -PappConfigId=andhra-pradesh-ap-tet
```

The AAB is exported to a separate directory under `app/build/outputs/tenant-aab/<app-name>__<application-id>/`. The default build without `appConfigId` remains the legacy APPSC Group 2 app.

Each tenant must have an Android app registration and a package-matching config at `app/src/tenantFirebase/<app-config-id>/google-services.json` (or be included in the legacy `app/google-services.json`). Never copy another package's Firebase options or change a catalog application ID. A tenant config may belong to a separate Firebase project; Firebase Authentication users and Firebase data are not shared across projects.

The existing Firebase project is preserved. To validate the 270-app allocation plan without making Firebase changes, run:

```bash
python3 scripts/register_firebase_tenants.py --dry-run
```

After confirming the authenticated Google account has enough Google Cloud project-creation quota, create the additional Firebase projects, register apps in groups of at most 30, download each app's Google Services config, and update the central CSV:

```bash
python3 scripts/register_firebase_tenants.py
```

The operation is resumable and can be run for one numbered project batch (1-9) with `--batch <number>`. It writes `firebase-project-allocation-plan.csv` after each registration/config export and refuses to exceed 30 Firebase apps per project or alter the original project's registrations. Firebase currently limits a project to 30 Firebase Apps total; see [Firebase's app-limit guidance](https://firebase.google.com/support/faq#how_many_firebase_apps_can_i_have_in_a_firebase_project).

Validate catalog identities and report Firebase readiness:

```bash
gradle :app:verifyTenantCatalog
gradle :app:verifyTenantBuildReadiness
```

Bulk-build all tenants sequentially and write a per-app success/failure report:

```bash
python3 scripts/build_tenant_aabs.py --all
```

Build and report one tenant using the same preflight and export flow:

```bash
python3 scripts/build_tenant_aabs.py --app andhra-pradesh-ap-tet
```

Provide the existing release keystore through `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables (and `KEY_ALIAS`, if it is not `upload`). The build validates the key without creating, changing, or replacing it. Set `ANDROID_HOME` to an installed Android SDK. The bulk report defaults to `app/build/reports/tenant-aab-build-report.csv`.

## Tenant-scoped payment backend

Razorpay order creation and verification run through authenticated Android callable requests and Cloud Functions; the client-supplied price is never authoritative. Configure these Firebase Secret Manager values separately in every Firebase project that serves payments, then deploy the Functions:

```bash
firebase functions:secrets:set RAZORPAY_KEY_ID --project <firebase-project-id>
firebase functions:secrets:set RAZORPAY_KEY_SECRET --project <firebase-project-id>
firebase functions:secrets:set RAZORPAY_WEBHOOK_SECRET --project <firebase-project-id>
firebase deploy --only functions --project <firebase-project-id>
```

Never put `RAZORPAY_KEY_SECRET` or `RAZORPAY_WEBHOOK_SECRET` in Android build properties or client configuration. Each enabled app also needs a server-managed `tenant_auth_configs/{appId}` document whose `internalAppTenantId`, `firebaseProjectId`, and `firebaseAuthTenantId` match the deployed project and Identity Platform tenant. Apps without this mapping fail closed. Trusted plan records belong at `apps/{appId}/subscription_plans/{planId}` and must include `isActive`, integer `amountPaise` (or `priceRupees`), `durationDays` (1-3650), and optionally `name` and `currency` (`INR` by default). Payment amounts are whole rupees because the Android checkout interface accepts integer rupees.

Configure the Razorpay webhook to call `https://us-central1-<firebase-project-id>.cloudfunctions.net/razorpayWebhook` for `payment.captured` and `order.paid`, using the same webhook secret stored in Firebase. The endpoint verifies the webhook HMAC and retrieves the payment from Razorpay before granting access. Temporary unmatched orders return a retryable HTTP error. Verified event outcomes are recorded in the server-only `razorpay_webhook_events` collection; clients cannot read or modify that ledger. Renewal extends the existing active expiry rather than replacing remaining time.

Subscription grants require an authenticated tenant admin custom claim and a target Firebase UID that exists in that same Identity Platform tenant. Email addresses are profile data only and are not used to authorize or merge entitlements.
