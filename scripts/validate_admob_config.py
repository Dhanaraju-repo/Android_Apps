#!/usr/bin/env python3
"""Validate central Google AdMob configuration across all 270 Learning Academy apps."""

from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from collections import defaultdict
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[1]
APPS_CONFIG = ROOT / "app/src/main/assets/apps_config.json"
ADMOB_REGISTRY = ROOT / "app/admob-configs/admob_registry.json"
DEFAULT_REPORT = ROOT / "app/build/reports/admob-audit-report.csv"

DEMO_PUBLISHER_DIGITS = "3940256099942544"
PUBLISHER_RE = re.compile(r"^pub-(\d{16})$")
APP_ID_RE = re.compile(r"^ca-app-pub-(\d{16})~(\d{10})$")
UNIT_ID_RE = re.compile(r"^ca-app-pub-(\d{16})/(\d{10})$")
PLACEHOLDER_MARKERS = ("test", "demo", "example", "placeholder", "xxxx", "sample", "fake")
UNIT_FIELDS = (
    "bannerUnitId",
    "interstitialUnitId",
    "rewardedUnitId",
    "nativeUnitId",
    "appOpenUnitId",
)
CORE_UNIT_FIELDS = (
    "bannerUnitId",
    "interstitialUnitId",
    "rewardedUnitId",
    "nativeUnitId",
)


def validate_id(
    value: str,
    *,
    is_app_id: bool,
    expected_pub_digits: str | None,
) -> tuple[bool, str]:
    trimmed = value.strip()
    if not trimmed:
        return False, "blank"
    lower = trimmed.lower()
    if any(marker in lower for marker in PLACEHOLDER_MARKERS):
        return False, "contains placeholder marker"
    regex = APP_ID_RE if is_app_id else UNIT_ID_RE
    match = regex.fullmatch(trimmed)
    if not match:
        expected = "ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY" if is_app_id else "ca-app-pub-XXXXXXXXXXXXXXXX/YYYYYYYYYY"
        return False, f"invalid format (expected {expected})"
    pub_digits, suffix = match.group(1), match.group(2)
    if pub_digits == DEMO_PUBLISHER_DIGITS:
        return False, "forbidden Google demo ID"
    if set(pub_digits) == {"0"} or set(suffix) == {"0"} or suffix == "1234567890":
        return False, "dummy/zero sequence"
    if expected_pub_digits and pub_digits != expected_pub_digits:
        return False, f"publisher {pub_digits} != central publisher {expected_pub_digits}"
    return True, ""


def audit_registry(
    apps_config_path: Path = APPS_CONFIG,
    registry_path: Path = ADMOB_REGISTRY,
) -> tuple[list[dict[str, str]], dict[str, int], list[str]]:
    catalog: list[dict[str, Any]] = json.loads(apps_config_path.read_text(encoding="utf-8"))
    registry: dict[str, Any] = json.loads(registry_path.read_text(encoding="utf-8"))

    global_issues: list[str] = []
    publisher_id = str(registry.get("publisherId", "")).strip()
    expected_pub_digits: str | None = None
    if publisher_id:
        m = PUBLISHER_RE.fullmatch(publisher_id)
        if not m:
            global_issues.append(f"Invalid central publisherId format: {publisher_id!r}")
        elif m.group(1) == DEMO_PUBLISHER_DIGITS:
            global_issues.append("Central publisherId cannot be Google demo ID 3940256099942544")
        else:
            expected_pub_digits = m.group(1)

    reg_apps: list[dict[str, Any]] = registry.get("apps", [])
    by_id = {str(a.get("id", "")).strip(): a for a in reg_apps}
    catalog_ids = {str(c["id"]).strip() for c in catalog}

    if len(reg_apps) != len(catalog):
        global_issues.append(f"App count mismatch: registry={len(reg_apps)}, apps_config={len(catalog)}")
    extra_ids = sorted(set(by_id) - catalog_ids)
    if extra_ids:
        global_issues.append(f"Extra IDs in registry not in apps_config.json: {extra_ids[:5]}")

    app_id_owners: dict[str, list[str]] = defaultdict(list)
    unit_id_owners: dict[str, list[str]] = defaultdict(list)
    for a in reg_apps:
        aid = str(a.get("id", "")).strip()
        admob_app_id = str(a.get("admobAppId", "")).strip()
        if admob_app_id:
            app_id_owners[admob_app_id].append(aid)
        for field in UNIT_FIELDS:
            u = str(a.get(field, "")).strip()
            if u:
                unit_id_owners[u].append(f"{aid}:{field}")

    rows: list[dict[str, str]] = []
    counts: dict[str, int] = {"VERIFIED": 0, "PARTIAL": 0, "AWAITING_REGISTRATION": 0, "INVALID": 0}

    for cat in catalog:
        cid = str(cat["id"]).strip()
        cname = str(cat["name"]).strip()
        cpkg = str(cat["package"]).strip()
        cproj = str(cat["firebaseProjectId"]).strip()
        entry = by_id.get(cid)

        issues: list[str] = []
        if entry is None:
            issues.append("missing entry in admob_registry.json")
            status = "INVALID"
            counts[status] += 1
            rows.append({
                "app_id": cid,
                "app_name": cname,
                "package": cpkg,
                "firebase_project_id": cproj,
                "publisher_id": publisher_id,
                "admob_app_id": "",
                "banner_unit_id": "",
                "interstitial_unit_id": "",
                "rewarded_unit_id": "",
                "native_unit_id": "",
                "app_open_unit_id": "",
                "ads_enabled_release": "false",
                "status": status,
                "issues": "; ".join(issues),
            })
            continue

        reg_pkg = str(entry.get("package", "")).strip()
        if reg_pkg != cpkg:
            issues.append(f"package mismatch ({reg_pkg!r} != {cpkg!r})")

        ads_enabled = bool(entry.get("adsEnabled", False))
        admob_app_id = str(entry.get("admobAppId", "")).strip()
        unit_vals = {field: str(entry.get(field, "")).strip() for field in UNIT_FIELDS}
        any_unit_set = any(unit_vals.values())

        if not ads_enabled and not admob_app_id and not any_unit_set:
            status = "INVALID" if issues else "AWAITING_REGISTRATION"
            counts[status] += 1
            rows.append({
                "app_id": cid,
                "app_name": cname,
                "package": cpkg,
                "firebase_project_id": cproj,
                "publisher_id": publisher_id,
                "admob_app_id": "",
                "banner_unit_id": "",
                "interstitial_unit_id": "",
                "rewarded_unit_id": "",
                "native_unit_id": "",
                "app_open_unit_id": "",
                "ads_enabled_release": "false",
                "status": status,
                "issues": "; ".join(issues) if issues else "awaiting AdMob registration (ads safely disabled)",
            })
            continue

        if global_issues:
            issues.extend(global_issues)

        app_ok, app_err = validate_id(admob_app_id, is_app_id=True, expected_pub_digits=expected_pub_digits)
        if not app_ok:
            issues.append(f"admobAppId: {app_err}")
        elif len(app_id_owners[admob_app_id]) > 1:
            issues.append(f"admobAppId duplicated across apps: {app_id_owners[admob_app_id]}")

        app_pub_digits = None
        app_match = APP_ID_RE.fullmatch(admob_app_id)
        if app_match:
            app_pub_digits = app_match.group(1)

        valid_core_count = 0
        for field in UNIT_FIELDS:
            val = unit_vals[field]
            if not val:
                continue
            ok, err = validate_id(val, is_app_id=False, expected_pub_digits=app_pub_digits or expected_pub_digits)
            if not ok:
                issues.append(f"{field}: {err}")
            elif len(unit_id_owners[val]) > 1:
                issues.append(f"{field} duplicated: {unit_id_owners[val]}")
            elif field in CORE_UNIT_FIELDS:
                valid_core_count += 1

        if issues:
            status = "INVALID"
        elif not ads_enabled:
            status = "AWAITING_REGISTRATION"
        elif valid_core_count == len(CORE_UNIT_FIELDS):
            status = "VERIFIED"
        else:
            status = "PARTIAL"

        counts[status] += 1
        rows.append({
            "app_id": cid,
            "app_name": cname,
            "package": cpkg,
            "firebase_project_id": cproj,
            "publisher_id": publisher_id,
            "admob_app_id": admob_app_id,
            "banner_unit_id": unit_vals["bannerUnitId"],
            "interstitial_unit_id": unit_vals["interstitialUnitId"],
            "rewarded_unit_id": unit_vals["rewardedUnitId"],
            "native_unit_id": unit_vals["nativeUnitId"],
            "app_open_unit_id": unit_vals["appOpenUnitId"],
            "ads_enabled_release": "true" if (ads_enabled and status in ("VERIFIED", "PARTIAL")) else "false",
            "status": status,
            "issues": "; ".join(issues),
        })

    return rows, counts, global_issues


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path, default=DEFAULT_REPORT, help="CSV output report path")
    parser.add_argument("--strict", action="store_true", help="Exit non-zero if any app is not VERIFIED or PARTIAL")
    args = parser.parse_args()

    rows, counts, global_issues = audit_registry()

    report_path = args.report if args.report.is_absolute() else ROOT / args.report
    report_path.parent.mkdir(parents=True, exist_ok=True)
    with report_path.open("w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)

    print(f"AdMob Audit Complete ({len(rows)} apps):")
    print(f"  VERIFIED:              {counts['VERIFIED']}")
    print(f"  PARTIAL:               {counts['PARTIAL']}")
    print(f"  AWAITING_REGISTRATION: {counts['AWAITING_REGISTRATION']}")
    print(f"  INVALID:               {counts['INVALID']}")
    if global_issues:
        print("Global Issues:")
        for issue in global_issues:
            print(f"  - {issue}")
    print(f"CSV Report: {report_path}")

    if counts["INVALID"] > 0 or global_issues:
        return 1
    if args.strict and counts["AWAITING_REGISTRATION"] > 0:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
