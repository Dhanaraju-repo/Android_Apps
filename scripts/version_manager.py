#!/usr/bin/env python3
"""Independent per-app Android versionCode & versionName manager for all 264 apps.

Prevents Google Play Console "Version code already used" errors by tracking
each app separately in app-versions.json using non-overlapping per-app blocks:
    versionCode = appSlot * BLOCK_SIZE + sequence
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from collections import Counter
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CATALOG = ROOT / "app" / "src" / "main" / "assets" / "apps_config.json"
DEFAULT_REGISTRY = ROOT / "app-versions.json"
DEFAULT_REPORT_MD = ROOT / "docs" / "version-code-report-264.md"
DEFAULT_REPORT_CSV = ROOT / "docs" / "version-code-report-264.csv"

EXPECTED_APP_COUNT = 264
BLOCK_SIZE = 10_000
MAX_PLAY_VERSION_CODE = 2_100_000_000
SEMVER_RE = re.compile(r"^[0-9]+\.[0-9]+(\.[0-9]+)?(-[A-Za-z0-9._-]+)?$")


def load_json(path: Path) -> Any:
    with path.open("r", encoding="utf-8") as f:
        return json.load(f)


def save_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def load_catalog_apps(catalog_path: Path) -> list[dict[str, Any]]:
    apps = load_json(catalog_path)
    if not isinstance(apps, list) or not apps:
        raise SystemExit(f"ERROR: Invalid catalog array in {catalog_path}")
    return apps


def cmd_init(args: argparse.Namespace) -> None:
    catalog = load_catalog_apps(args.catalog)
    if args.registry.exists() and not args.force:
        raise SystemExit(
            f"ERROR: {args.registry} already exists. Refusing to overwrite or reset "
            "existing version codes. Use validate, bump, or sync-uploaded instead."
        )

    sorted_apps = sorted(catalog, key=lambda a: str(a["id"]).strip())
    entries: dict[str, dict[str, Any]] = {}
    for slot, app in enumerate(sorted_apps, start=1):
        app_id = str(app["id"]).strip()
        pkg = str(app["package"]).strip()
        initial_code = slot * BLOCK_SIZE + 1
        entries[app_id] = {
            "package": pkg,
            "appSlot": slot,
            "versionCode": initial_code,
            "versionName": "1.0.0",
            "lastUploadedVersionCode": 1,
            "usedVersionCodes": [1],
        }

    registry = {
        "schemaVersion": 1,
        "notes": (
            "Independent per-app versionCode & versionName registry for all 264 "
            "registered Android apps. Each app owns a dedicated non-overlapping "
            "10,000-code block (appSlot * 10000 + sequence). The repository previously "
            "fell back to shared versionCode=1 because version.properties was missing; "
            "1 is recorded as used/uploaded floor for every app so it can never be reused."
        ),
        "blockSize": BLOCK_SIZE,
        "maxAllowedVersionCode": MAX_PLAY_VERSION_CODE,
        "apps": entries,
    }
    save_json(args.registry, registry)
    print(f"Initialized {len(entries)} independent app version entries in {args.registry}")


def validate_registry(catalog_path: Path, registry_path: Path) -> list[str]:
    errors: list[str] = []
    if not registry_path.is_file():
        return [f"Missing version registry: {registry_path}"]

    catalog = load_catalog_apps(catalog_path)
    reg = load_json(registry_path)

    if not isinstance(reg, dict) or not isinstance(reg.get("apps"), dict):
        return [f"Invalid schema in {registry_path}: expected object with 'apps' map"]

    block_size = int(reg.get("blockSize", BLOCK_SIZE))
    max_allowed = int(reg.get("maxAllowedVersionCode", MAX_PLAY_VERSION_CODE))
    apps_map: dict[str, Any] = reg["apps"]

    catalog_by_id = {str(a["id"]).strip(): a for a in catalog}
    if len(catalog) != EXPECTED_APP_COUNT or len(catalog_by_id) != EXPECTED_APP_COUNT:
        errors.append(
            f"Catalog must contain {EXPECTED_APP_COUNT} unique apps; "
            f"found {len(catalog)} entries / {len(catalog_by_id)} unique IDs"
        )

    missing_ids = sorted(set(catalog_by_id) - set(apps_map))
    extra_ids = sorted(set(apps_map) - set(catalog_by_id))
    if missing_ids:
        errors.append(f"Missing from version registry ({len(missing_ids)}): {missing_ids[:10]}")
    if extra_ids:
        errors.append(f"Extra unregistered IDs in version registry ({len(extra_ids)}): {extra_ids[:10]}")

    seen_packages: Counter[str] = Counter()
    seen_slots: Counter[int] = Counter()
    seen_codes: Counter[int] = Counter()

    for app_id, cat in sorted(catalog_by_id.items()):
        entry = apps_map.get(app_id)
        if not isinstance(entry, dict):
            continue

        expected_pkg = str(cat["package"]).strip()
        pkg = str(entry.get("package", "")).strip()
        if not pkg or pkg != expected_pkg:
            errors.append(f"{app_id}: package mismatch (expected '{expected_pkg}', got '{pkg}')")
        seen_packages[pkg] += 1

        slot = entry.get("appSlot")
        if not isinstance(slot, int) or isinstance(slot, bool) or slot <= 0:
            errors.append(f"{app_id}: invalid appSlot {slot!r}")
        else:
            seen_slots[slot] += 1

        vc = entry.get("versionCode")
        last_uploaded = entry.get("lastUploadedVersionCode")
        used = entry.get("usedVersionCodes")
        vname = entry.get("versionName")

        if not isinstance(vc, int) or isinstance(vc, bool) or not (1 <= vc <= max_allowed):
            errors.append(f"{app_id}: invalid versionCode {vc!r}")
        else:
            seen_codes[vc] += 1
            if isinstance(slot, int) and slot > 0:
                block_min = slot * block_size + 1
                block_max = (slot + 1) * block_size - 1
                if not (block_min <= vc <= block_max):
                    errors.append(
                        f"{app_id}: versionCode {vc} outside dedicated slot block "
                        f"[{block_min}, {block_max}]"
                    )

        if not isinstance(last_uploaded, int) or isinstance(last_uploaded, bool) or last_uploaded < 0:
            errors.append(f"{app_id}: invalid lastUploadedVersionCode {last_uploaded!r}")
        elif isinstance(vc, int) and vc <= last_uploaded:
            errors.append(
                f"{app_id}: versionCode {vc} must be > lastUploadedVersionCode {last_uploaded}"
            )

        if not isinstance(used, list) or not all(isinstance(x, int) and not isinstance(x, bool) for x in used):
            errors.append(f"{app_id}: usedVersionCodes must be a list of integers")
        elif isinstance(vc, int) and vc in used:
            errors.append(f"{app_id}: versionCode {vc} reuses a previously used versionCode")

        if not isinstance(vname, str) or not SEMVER_RE.match(vname.strip()):
            errors.append(f"{app_id}: invalid versionName {vname!r}")

    for label, counter in (
        ("package", seen_packages),
        ("appSlot", seen_slots),
        ("versionCode", seen_codes),
    ):
        dups = [k for k, v in counter.items() if v > 1]
        if dups:
            errors.append(f"Duplicate {label}(s) detected ({len(dups)}): {dups[:10]}")

    return errors


def cmd_validate(args: argparse.Namespace) -> None:
    errors = validate_registry(args.catalog, args.registry)
    if errors:
        print(f"VALIDATION FAILED ({len(errors)} issue(s)):")
        for err in errors:
            print(f"  - {err}")
        sys.exit(1)
    reg = load_json(args.registry)
    apps = reg["apps"]
    codes = [e["versionCode"] for e in apps.values()]
    print(
        f"VALIDATION PASSED: {len(apps)} unique apps, {len(set(codes))} unique versionCodes "
        f"(range {min(codes)}..{max(codes)}, all strictly > lastUploadedVersionCode and "
        "not in usedVersionCodes)."
    )


def bump_entry(
    entry: dict[str, Any],
    block_size: int,
    max_allowed: int,
    version_name: str | None = None,
    min_code: int | None = None,
) -> tuple[int, int]:
    old_vc = int(entry["versionCode"])
    used = sorted(set(int(x) for x in entry.get("usedVersionCodes", [])) | {old_vc})
    last_uploaded = max(int(entry.get("lastUploadedVersionCode", 0)), old_vc)
    next_vc = max(old_vc, last_uploaded, *( [min_code] if min_code is not None else [0] )) + 1

    slot = int(entry["appSlot"])
    block_max = (slot + 1) * block_size - 1
    if next_vc > block_max:
        raise SystemExit(
            f"ERROR: Next versionCode {next_vc} exceeds dedicated block max {block_max} "
            f"for slot {slot}. Allocate a new block before releasing."
        )
    if next_vc > max_allowed:
        raise SystemExit(f"ERROR: Next versionCode {next_vc} exceeds Android max {max_allowed}.")

    entry["usedVersionCodes"] = used
    entry["lastUploadedVersionCode"] = last_uploaded
    entry["versionCode"] = next_vc
    if version_name is not None:
        if not SEMVER_RE.match(version_name.strip()):
            raise SystemExit(f"ERROR: Invalid versionName '{version_name}'.")
        entry["versionName"] = version_name.strip()
    return old_vc, next_vc


def cmd_bump(args: argparse.Namespace) -> None:
    reg = load_json(args.registry)
    apps = reg["apps"]
    if args.app_id not in apps:
        raise SystemExit(f"ERROR: Unknown app ID '{args.app_id}'.")

    entry = apps[args.app_id]
    old_vc, next_vc = bump_entry(
        entry,
        block_size=int(reg.get("blockSize", BLOCK_SIZE)),
        max_allowed=int(reg.get("maxAllowedVersionCode", MAX_PLAY_VERSION_CODE)),
        version_name=args.version_name,
        min_code=args.min_code,
    )
    if args.dry_run:
        print(
            f"[DRY-RUN] {args.app_id}: versionCode {old_vc} -> {next_vc}, "
            f"versionName={entry['versionName']}"
        )
        return

    save_json(args.registry, reg)
    print(
        f"Bumped {args.app_id}: versionCode {old_vc} -> {next_vc} "
        f"(lastUploaded={entry['lastUploadedVersionCode']}, versionName={entry['versionName']})"
    )


def cmd_sync_uploaded(args: argparse.Namespace) -> None:
    """Record the actual highest uploaded versionCode observed in Google Play Console."""
    reg = load_json(args.registry)
    apps = reg["apps"]
    if args.app_id not in apps:
        raise SystemExit(f"ERROR: Unknown app ID '{args.app_id}'.")
    uploaded = int(args.uploaded_code)
    if uploaded < 0 or uploaded >= int(reg.get("maxAllowedVersionCode", MAX_PLAY_VERSION_CODE)):
        raise SystemExit(f"ERROR: Invalid uploaded versionCode: {uploaded}")

    entry = apps[args.app_id]
    used = sorted(set(int(x) for x in entry.get("usedVersionCodes", [])) | {uploaded})
    entry["usedVersionCodes"] = used
    entry["lastUploadedVersionCode"] = max(int(entry.get("lastUploadedVersionCode", 0)), uploaded)
    if int(entry["versionCode"]) <= entry["lastUploadedVersionCode"]:
        entry["versionCode"] = entry["lastUploadedVersionCode"] + 1
    save_json(args.registry, reg)
    print(
        f"Synced {args.app_id}: lastUploadedVersionCode={entry['lastUploadedVersionCode']}, "
        f"next build versionCode={entry['versionCode']}"
    )


def cmd_report(args: argparse.Namespace) -> None:
    errors = validate_registry(args.catalog, args.registry)
    if errors:
        print("WARNING: Validation issues found while generating report:")
        for err in errors:
            print(f"  - {err}")

    reg = load_json(args.registry)
    apps: dict[str, dict[str, Any]] = reg["apps"]
    rows = []
    for app_id in sorted(apps):
        e = apps[app_id]
        current_vc = int(e["versionCode"])
        proposed_next = current_vc + 1
        rows.append(
            {
                "app_id": app_id,
                "package_name": e["package"],
                "previous_repo_version_code": e["lastUploadedVersionCode"],
                "current_version_code": current_vc,
                "proposed_next_version_code": proposed_next,
                "version_name": e["versionName"],
            }
        )

    args.csv_output.parent.mkdir(parents=True, exist_ok=True)
    with args.csv_output.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(
            f,
            fieldnames=[
                "app_id",
                "package_name",
                "previous_repo_version_code",
                "current_version_code",
                "proposed_next_version_code",
                "version_name",
            ],
        )
        writer.writeheader()
        writer.writerows(rows)

    md_lines = [
        "# Android App Version Code Audit & Registry Report (264 Apps)",
        "",
        f"- **Total Registered Apps:** {len(rows)}",
        f"- **Unique Package Names:** {len({r['package_name'] for r in rows})}",
        f"- **Unique Assigned `versionCode` Values:** {len({r['current_version_code'] for r in rows})}",
        f"- **Validation Errors:** {len(errors)}",
        "- **Root Cause Fixed:** `version.properties` was missing and no per-app version registry existed, so all 264 apps fell back to shared `versionCode = 1` and `versionName = \"1.0\"`.",
        "- **Allocation Scheme:** Each app owns a dedicated non-overlapping block of `10,000` version codes (`appSlot * 10000 + sequence`). Floor `1` is marked as already used for every app so it can never be emitted again.",
        "- **Important Play Console Note:** If any individual app in Google Play Console already has a version code higher than its `current_version_code` below, record it with `python3 scripts/version_manager.py sync-uploaded <app_id> <play_console_code>` before building its release AAB.",
        "",
        "| App ID | Package Name | Previous Floor | Current versionCode | Proposed Next versionCode | Version Name |",
        "| --- | --- | ---: | ---: | ---: | --- |",
    ]
    for r in rows:
        md_lines.append(
            f"| `{r['app_id']}` | `{r['package_name']}` | {r['previous_repo_version_code']} | "
            f"{r['current_version_code']} | {r['proposed_next_version_code']} | `{r['version_name']}` |"
        )
    md_lines.append("")

    args.md_output.parent.mkdir(parents=True, exist_ok=True)
    args.md_output.write_text("\n".join(md_lines), encoding="utf-8")
    print(f"Wrote report for {len(rows)} apps to {args.md_output} and {args.csv_output}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Per-app Android versionCode manager")
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--registry", type=Path, default=DEFAULT_REGISTRY)
    sub = parser.add_subparsers(dest="command", required=True)

    p_init = sub.add_parser("init", help="Generate app-versions.json for all 264 apps")
    p_init.add_argument("--force", action="store_true")
    p_init.set_defaults(func=cmd_init)

    p_val = sub.add_parser("validate", help="Validate all 264 version entries")
    p_val.set_defaults(func=cmd_validate)

    p_bump = sub.add_parser("bump", help="Safely increment versionCode for a single app")
    p_bump.add_argument("app_id")
    p_bump.add_argument("--version-name", default=None)
    p_bump.add_argument("--min-code", type=int, default=None)
    p_bump.add_argument("--dry-run", action="store_true")
    p_bump.set_defaults(func=cmd_bump)

    p_sync = sub.add_parser(
        "sync-uploaded",
        help="Record highest Play Console uploaded versionCode for an app",
    )
    p_sync.add_argument("app_id")
    p_sync.add_argument("uploaded_code", type=int)
    p_sync.set_defaults(func=cmd_sync_uploaded)

    p_rep = sub.add_parser("report", help="Generate Markdown and CSV version reports")
    p_rep.add_argument("--md-output", type=Path, default=DEFAULT_REPORT_MD)
    p_rep.add_argument("--csv-output", type=Path, default=DEFAULT_REPORT_CSV)
    p_rep.set_defaults(func=cmd_report)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
