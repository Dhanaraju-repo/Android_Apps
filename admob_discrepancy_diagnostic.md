# AdMob API discrepancy diagnostic

- Generated (UTC): 2026-12-21T06:21:01.354069+00:00
- Confirmed API method: `GET https://admob.googleapis.com/v1/accounts`.
- Confirmed accounts response collection: `account` (singular).
- Confirmed apps response collection: `apps`.
- Pagination uses `nextPageToken`; every page is requested.
- The previous client parsed `accounts` (plural) instead of the API's `account` field. A successful response therefore appeared to contain zero publisher accounts. This is the confirmed cause of the earlier zero-account report.
- Granted OAuth scope: `https://www.googleapis.com/auth/admob.readonly` only.
- Account email cannot be read with this scope. Reauthorization uses `select_account` with the supplied email as a login hint; Google displays the account chooser for the user to confirm.
- Reauthorization attempted: True
- Reauthorization completed: True
- Publisher accounts returned after authorization: 1
- Apps returned: 1
- APPSC Group 2 identified: True
- APPSC Group 2 App IDs: ca-app-pub-3955274649048436~5487222121
- Replacement token saved: True
- Previous token preserved: False

No write endpoint was called. Existing apps, Ad Units, and Android configuration were not changed.
