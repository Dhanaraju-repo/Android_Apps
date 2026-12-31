# Google Play Billing Configuration Audit

Generated from `config/google-play-billing.json`,
`app/src/main/assets/apps_config.json`,
`app/src/main/assets/subscription_pricing_catalog.json`, and (when present)
`Learning_Academy_264_Apps_Play_Subscription_Catalog.csv`.
This is a source-manifest audit, **not** a live Google Play Console query.

## Summary

- Registered apps: **264**
- App/plan mappings audited: **1056** (4 prepaid plans/app; legacy `1_day_pass` excluded)
- Source CSV rows cross-checked: **skipped**
- Configuration status breakdown:
  - `CONFIGURED`: **0** (APPSC Group 2 existing 1M, 3M, 6M preserved)
  - `NOT_CONFIGURED`: **1052** (proposed IDs stored in `*Reference` fields only; purchases disabled)
  - `VERIFIED AGAINST PLAY CONSOLE`: **4** (persisted API verification metadata; this audit does not query Play)
- Active Product IDs configured: **4** | missing: **1052** | Console-verified: **4**
- Active Base Plan IDs configured: **4** | missing: **1052** | Console-verified: **4**
- Offer IDs configured (optional): **0**

## Policy Verification

- App distribution: **FREE**
- Country availability: **IN** (India only)
- Currency: **INR**
- Plan type: **PREPAID**
- Auto-renewal: **Disabled (`false`)**
- Prepaid extension / top-up: **Disabled (`false`)**
- Must repurchase after expiry: **Yes (`true`)**
- Billing periods: `1_month=P1M`, `3_months=P3M`, `6_months=P6M`, `12_months=P1Y`

## Pricing Tier Distribution

- **High Demand**: 92 apps (368 plans)
- **Premium**: 1 apps (4 plans)
- **Specialist**: 93 apps (372 plans)
- **Standard**: 78 apps (312 plans)

## APPSC Group 2 Verification

| Plan | Active Product ID | Active Base Plan ID | Reference IDs | Price (INR) | Status | Console Action |
|---|---|---|---|---:|---|---|
| `1_month` | `appsc_g2_sub_1m` | `monthly-plan` | `appsc_g2_sub_1m` / `monthly-plan` | ₹299 | `VERIFIED AGAINST PLAY CONSOLE` | `EXISTING – PRESERVE` |
| `3_months` | `appsc_g2_sub_3m` | `quarterly-plan` | `appsc_g2_sub_3m` / `quarterly-plan` | ₹799 | `VERIFIED AGAINST PLAY CONSOLE` | `EXISTING – PRESERVE` |
| `6_months` | `appsc_g2_sub_6m` | `half-yearly-plan` | `appsc_g2_sub_6m` / `half-yearly-plan` | ₹1,499 | `VERIFIED AGAINST PLAY CONSOLE` | `EXISTING – PRESERVE` |
| `12_months` | `appsc_g2_sub_12m` | `appsc-g2-annual-plan` | `appsc_g2_sub_12m` / `appsc-g2-annual-plan` | ₹2,499 | `VERIFIED AGAINST PLAY CONSOLE` | `REGISTERED – PENDING SERVER VERIFICATION` |

Only explicit `productIdVerified` and `basePlanIdVerified` flags are counted as
Console-verified. This audit validates persisted metadata; it does not query
Google Play.
No real purchase is enabled for any `NOT_CONFIGURED` plan.

## Warnings

- Source CSV not found at C:\Users\Admin\Documents\android apps key secrets\Learning_Academy_264_Apps_Play_Subscription_Catalog.csv; skipped CSV cross-check.
