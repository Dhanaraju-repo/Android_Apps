# AdMob read-only connection report

- Generated (UTC): 2026-12-21T06:21:01.354069+00:00
- OAuth authentication succeeded: True
- Requested OAuth scope: `https://www.googleapis.com/auth/admob.readonly`
- Expected Google account (user-provided): sobhadhanaraju1@gmail.com
- Authorized Google account independently verified: No; the requested AdMob read-only scope does not expose the signed-in email address.
- Reauthorization attempted: True
- Reauthorization completed: True
- Replacement token saved: True
- Previous token preserved: False
- AdMob API availability: available
- Publisher account retrieved: True
- Publisher accounts found: 1
- Existing AdMob apps found: 1
- Existing App IDs: ca-app-pub-3955274649048436~5487222121
- APPSC Group 2 app found: True
- APPSC Group 2 remote App IDs: ca-app-pub-3955274649048436~5487222121

## Existing local AdMob configuration

No Android source or AdMob settings were changed. The read-only local scan found these existing IDs:
- `app/src/main/AndroidManifest.xml`: ca-app-pub-3940256099942544~3347511713
- `app/src/main/java/com/example/util/SubscriptionAdManager.kt`: ca-app-pub-3940256099942544/1033173712, ca-app-pub-3940256099942544/2247696110, ca-app-pub-3940256099942544/5224354917, ca-app-pub-3940256099942544/6300978111, ca-app-pub-3940256099942544/9257395921, ca-app-pub-3940256099942544~3347511713

The local values are reported as found; they were not replaced, recreated, or synchronized with the remote account. The observed IDs use Google's sample test publisher ID, not an account-specific publisher ID.

## API/authentication errors

- None.

Only read-only account and app-list endpoints were called. No apps, Ad Units, or monetization settings were created or changed.
