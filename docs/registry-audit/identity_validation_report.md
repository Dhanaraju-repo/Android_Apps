# Learning Academy — Identity Validation Report

**Generated:** 2026-12-23 07:09 UTC

## Consistency Checks

| Check | Expected | Actual | Status |
|---|---|---|---|
| Active app count (`apps_config.json`) | 268 | 268 | PASS |
| Active app count (`tenant_auth_mapping.json`) | 268 | 268 | PASS |
| Active app count (`admob_registry.json`) | 268 | 268 | PASS |
| Active app count (`ExamAppsData.kt`) | 268 | 268 | PASS |
| Unique IDs across all 4 files | 268 | 268/268/268/268 | PASS |
| Unique package names across 3 JSON registries | 268 | 268/268/268 | PASS |
| Cross-file ID set differences | 0 | 0 | PASS |
| Active apps missing from assigned Firebase JSON | 0 | 0 | PASS |
| Preserved Firebase shards | 9 | 9 | PASS |
| Total preserved Firebase package registrations | 270 | 270 | PASS |
| GitHub Actions workflow compatibility (`.github/workflows/build-flavors.yml`) | Dynamic lookup in `apps_config.json` | Verified dynamic lookup | PASS |

## Firebase Project Shard Distribution

| Firebase Project ID | Active Apps | Preserved Firebase Registrations |
|---|---:|---:|
| `android-apps-001` | 30 | 30 |
| `android-apps-002` | 29 | 30 |
| `android-apps-003` | 30 | 30 |
| `android-apps-004` | 29 | 30 |
| `android-apps-005` | 30 | 30 |
| `android-apps-006` | 30 | 30 |
| `android-apps-007` | 30 | 30 |
| `android-apps-008` | 30 | 30 |
| `android-apps-009` | 30 | 30 |

## Preserved Non-Active Firebase Registrations

- `android-apps-002`: `com.independent.examapps.tamilnadu.tnpscgroup2a`
- `android-apps-004`: `com.independent.examapps.bihar.btet`
