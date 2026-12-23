# Learning Academy — App Registry Migration Report

**Generated:** 2026-12-23 07:09 UTC

## Summary Calculation

| Metric | Count |
|---|---:|
| Original active apps | 270 |
| Bihar BTET removed (`bihar-btet`) | -1 |
| HPSSC replaced with HPRCA (`himachal-pradesh-hpssc`) | 0 |
| TNPSC Group 2A merged into Group 2 (`tamil-nadu-tnpsc-group-2`) | -1 |
| CG Vyapam replaced with CGSSB (`chhattisgarh-cg-vyapam`) | 0 |
| AP Panchayat Secretary replaced with AP PDO (`andhra-pradesh-ap-panchayat-secretary`) | 0 |
| **Final active unique apps** | **268** |

## Before-and-After Identity Comparison

| Action | App ID | Previous Name | New Active Display Name | Android Package Name (Preserved) | Firebase Project (Preserved) |
|---|---|---|---|---|---|
| REMOVE | `bihar-btet` | BTET | *(Removed from active registry)* | `com.independent.examapps.bihar.btet` | `android-apps-004` |
| MERGE (Primary) | `tamil-nadu-tnpsc-group-2` | TNPSC Group 2 | TNPSC Group II & IIA – Combined Civil Services Examination | `com.independent.examapps.tamilnadu.tnpscgroup2` | `android-apps-002` |
| MERGE (Source) | `tamil-nadu-tnpsc-group-2a` | TNPSC Group 2A | *(Merged into `tamil-nadu-tnpsc-group-2`; legacy IDs retained)* | `com.independent.examapps.tamilnadu.tnpscgroup2a` | `android-apps-002` |
| REPLACE | `himachal-pradesh-hpssc` | HPSSC | HPRCA – Himachal Pradesh Rajya Chayan Aayog | `com.independent.examapps.himachalpradesh.hpssc` | `android-apps-006` |
| REPLACE | `chhattisgarh-cg-vyapam` | CG Vyapam | CGSSB – Chhattisgarh Staff Selection Board | `com.independent.examapps.chhattisgarh.cgvyapam` | `android-apps-005` |
| REPLACE | `andhra-pradesh-ap-panchayat-secretary` | AP Panchayat Secretary | AP Panchayat Development Officer (PDO) | `com.independent.examapps.andhrapradesh.appanchayatsecretary` | `android-apps-001` |

## Synchronized Registry Files

- `app/src/main/java/com/example/data/ExamAppsData.kt` (268 entries)
- `app/src/main/assets/apps_config.json` (268 entries)
- `app/src/main/assets/tenant_auth_mapping.json` (268 entries)
- `app/admob-configs/admob_registry.json` (268 entries)
- `app/admob-configs/README.md` (updated count to 268)
- Admin UI labels updated from 270 to 268 in `AdminSubscriptionScreen.kt`, `AdminFirebaseProjectManagerTab.kt`, `AdminAppIconManagementModals.kt`, and `AdminSettingsRegistry.kt`

## Legacy ID Preservation for TNPSC Merge

`tamil-nadu-tnpsc-group-2` now carries `legacyAppIds`: `tamil-nadu-tnpsc-group-2-en, tamil-nadu-tnpsc-group-2-ta, tamil-nadu-tnpsc-group-2a-en, tamil-nadu-tnpsc-group-2a-ta`.

## Scope Note

- All 9 Firebase project configurations under `app/firebase-configs/` (270 total registered packages) were left untouched.
- Remote Firestore content migration (Group 2A syllabus/MCQs/subscriptions in live cloud projects) and Cloudflare R2 / external backend repo files are not directly present in this Android workspace and should be verified in your cloud backend/console if applicable.
