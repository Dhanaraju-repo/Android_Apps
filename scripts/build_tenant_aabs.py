#!/usr/bin/env python3
"""Build one, a Firebase project shard (30 apps), or all 270 tenant APKs/AABs locally."""

from __future__ import annotations

import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
APP_DIR = ROOT / "app"
CATALOG = APP_DIR / "src/main/assets/apps_config.json"
FIREBASE_CONFIGS_DIR = APP_DIR / "firebase-configs"
LEGACY_TENANT_FIREBASE_DIR = APP_DIR / "src/tenantFirebase"
BASE_FIREBASE_CONFIG = APP_DIR / "google-services.json"
DEFAULT_OUTPUT_DIR = ROOT / "dist_builds"
DEFAULT_REPORT = APP_DIR / "build/reports/tenant-aab-build-report.csv"


def load_admob_status_map() -> dict[str, str]:
    registry_path = APP_DIR / "admob-configs/admob_registry.json"
    if not registry_path.is_file():
        return {}
    try:
        from validate_admob_config import audit_registry
        rows, _, _ = audit_registry(CATALOG, registry_path)
        return {row["app_id"]: row["status"] for row in rows}
    except Exception:
        return {}


def load_catalog() -> list[dict[str, str]]:
    entries: Any = json.loads(CATALOG.read_text(encoding="utf-8"))
    if not isinstance(entries, list):
        raise ValueError(f"{CATALOG} must contain a JSON array")

    required_fields = ("id", "name", "package", "firebaseProjectId", "firebaseAuthTenantId")
    result: list[dict[str, str]] = []
    for index, value in enumerate(entries):
        if not isinstance(value, dict):
            raise ValueError(f"Catalog entry {index} must be an object")
        entry = {field: str(value.get(field, "")).strip() for field in required_fields}
        if any(not entry[field] for field in required_fields):
            raise ValueError(
                f"Catalog entry {index} must define non-empty {', '.join(required_fields)}"
            )
        if not re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+", entry["package"]):
            raise ValueError(f"Catalog entry {index} has invalid package ID {entry['package']!r}")
        result.append(entry)

    for unique_field in ("id", "package", "firebaseAuthTenantId"):
        values = [entry[unique_field].casefold() for entry in result]
        if len(values) != len(set(values)):
            raise ValueError(f"Catalog contains duplicate {unique_field} values")
    return result


def read_properties_file(path: Path) -> dict[str, str]:
    properties: dict[str, str] = {}
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            stripped = line.strip()
            if not stripped or stripped.startswith(("#", "!")) or "=" not in stripped:
                continue
            key, value = stripped.split("=", 1)
            properties[key.strip()] = value.strip()
    return properties


def firebase_project_and_packages(path: Path) -> tuple[str | None, set[str]]:
    if not path.is_file():
        return None, set()
    config = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(config, dict):
        raise ValueError(f"{path} must contain a JSON object")
    project_id = str((config.get("project_info") or {}).get("project_id") or "").strip() or None
    clients = config.get("client") or []
    packages = {
        str(client.get("client_info", {}).get("android_client_info", {}).get("package_name", "")).strip()
        for client in clients
        if isinstance(client, dict)
    }
    return project_id, {package for package in packages if package}


def firebase_config_for(
    entry: dict[str, str],
    allow_fallback: bool = False,
) -> tuple[Path | None, str]:
    expected_project = entry["firebaseProjectId"]
    expected_package = entry["package"]

    candidates = (
        FIREBASE_CONFIGS_DIR / entry["id"] / "google-services.json",
        FIREBASE_CONFIGS_DIR / expected_project / "google-services.json",
        LEGACY_TENANT_FIREBASE_DIR / entry["id"] / "google-services.json",
        BASE_FIREBASE_CONFIG,
    )

    mismatch_notes: list[str] = []
    for candidate in candidates:
        if not candidate.is_file():
            continue
        try:
            project_id, packages = firebase_project_and_packages(candidate)
        except (OSError, json.JSONDecodeError, ValueError) as error:
            mismatch_notes.append(f"invalid JSON in {candidate.relative_to(ROOT)}: {error}")
            continue
        if project_id != expected_project:
            mismatch_notes.append(
                f"{candidate.relative_to(ROOT)} belongs to project {project_id!r}, expected {expected_project!r}"
            )
            continue
        if expected_package not in packages:
            mismatch_notes.append(
                f"{candidate.relative_to(ROOT)} does not contain package {expected_package!r}"
            )
            continue
        return candidate, ""

    if allow_fallback:
        return None, ""

    expected_path = (FIREBASE_CONFIGS_DIR / expected_project / "google-services.json").relative_to(ROOT)
    detail = f" ({'; '.join(mismatch_notes)})" if mismatch_notes else ""
    return None, (
        f"missing valid Firebase config for {expected_package} in project {expected_project}; "
        f"place the downloaded config at {expected_path}{detail}"
    )


def release_signing_issues(
    gradle_props: dict[str, str],
    keystore_props: dict[str, str],
) -> tuple[list[str], set[str]]:
    keystore = (
        os.environ.get("KEYSTORE_PATH")
        or gradle_props.get("KEYSTORE_PATH")
        or keystore_props.get("storeFile")
        or str(ROOT / "my-upload-key.jks")
    )
    store_password = (
        os.environ.get("STORE_PASSWORD")
        or gradle_props.get("STORE_PASSWORD")
        or keystore_props.get("storePassword")
        or ""
    )
    key_password = (
        os.environ.get("KEY_PASSWORD")
        or gradle_props.get("KEY_PASSWORD")
        or keystore_props.get("keyPassword")
        or ""
    )
    key_alias = (
        os.environ.get("KEY_ALIAS")
        or gradle_props.get("KEY_ALIAS")
        or keystore_props.get("keyAlias")
        or "upload"
    )

    keystore_path = Path(keystore)
    if not keystore_path.is_absolute():
        keystore_path = ROOT / keystore_path

    issues: list[str] = []
    if not keystore_path.is_file():
        issues.append(f"release keystore is missing at {keystore_path}")
    if not store_password:
        issues.append("STORE_PASSWORD / keystore.properties storePassword is not configured")
    if not key_password:
        issues.append("KEY_PASSWORD / keystore.properties keyPassword is not configured")
    if not key_alias:
        issues.append("KEY_ALIAS / keystore.properties keyAlias is not configured")

    secrets = {value for value in (store_password, key_password) if value}
    return issues, secrets


def android_sdk_issues() -> list[str]:
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        local_properties = ROOT / "local.properties"
        if local_properties.is_file():
            for line in local_properties.read_text(encoding="utf-8").splitlines():
                if line.strip().startswith("sdk.dir="):
                    sdk = line.split("=", 1)[1].strip().replace("\\:", ":").replace("\\\\", "\\")
                    break
    if not sdk or not Path(sdk).is_dir():
        return ["Android SDK path is missing or does not exist; set ANDROID_HOME or ANDROID_SDK_ROOT"]
    return []


def resolve_gradle_executable(requested: str | None) -> str | None:
    if requested:
        explicit = Path(requested)
        if explicit.is_file():
            return str(explicit.resolve())
        return shutil.which(requested)

    wrapper_name = "gradlew.bat" if os.name == "nt" else "gradlew"
    wrapper_path = ROOT / wrapper_name
    if wrapper_path.is_file():
        return str(wrapper_path)
    return shutil.which("gradle")


def safe_build_log(output: str, secrets: set[str]) -> str:
    result = output[-5000:]
    for secret in secrets:
        if secret:
            result = result.replace(secret, "[REDACTED]")
    return result.strip()


def expected_target_paths(
    output_dir: Path,
    entry: dict[str, str],
    build_type: str,
    artifact_format: str,
) -> dict[str, Path]:
    app_out_dir = output_dir / entry["firebaseProjectId"] / entry["id"]
    targets: dict[str, Path] = {}
    if artifact_format in ("aab", "both"):
        targets["aab"] = app_out_dir / f"{entry['id']}_{build_type}.aab"
    if artifact_format in ("apk", "both"):
        targets["apk"] = app_out_dir / f"{entry['id']}_{build_type}.apk"
    return targets


def gradle_tasks_for(build_type: str, artifact_format: str) -> list[str]:
    if build_type == "debug":
        return [":app:assembleDebug"]
    if artifact_format == "aab":
        return [":app:exportTenantReleaseAab"]
    if artifact_format == "apk":
        return [":app:exportTenantReleaseApk"]
    return [":app:exportTenantReleaseAab", ":app:exportTenantReleaseApk"]


def locate_built_artifact(entry: dict[str, str], build_type: str, kind: str) -> Path | None:
    if kind == "aab":
        safe_name = re.sub(r"[^a-z0-9]+", "-", entry["name"].lower()).strip("-")
        candidates = [
            APP_DIR
            / "build/outputs/tenant-aab"
            / f"{safe_name}__{entry['package']}"
            / f"{safe_name}__{entry['package']}.aab",
        ]
        for path in candidates:
            if path.is_file():
                return path
        bundle_dir = APP_DIR / "build/outputs/bundle/release"
        if bundle_dir.is_dir():
            matches = sorted(bundle_dir.glob("*.aab"))
            if matches:
                return matches[0]
        return None

    if build_type == "debug":
        apk_dir = APP_DIR / "build/outputs/apk/debug"
    else:
        apk_dir = APP_DIR / "build/outputs/tenant-apk" / entry["id"] / "release"
        if not apk_dir.is_dir() or not list(apk_dir.glob("*.apk")):
            apk_dir = APP_DIR / "build/outputs/apk/release"
    if apk_dir.is_dir():
        matches = sorted(apk_dir.glob("*.apk"))
        if matches:
            return matches[0]
    return None


def select_entries(catalog: list[dict[str, str]], args: argparse.Namespace) -> list[dict[str, str]]:
    if args.all:
        return catalog
    if args.project:
        project_id = args.project.strip()
        selected = [entry for entry in catalog if entry["firebaseProjectId"] == project_id]
        if not selected:
            known = sorted({entry["firebaseProjectId"] for entry in catalog})
            raise ValueError(
                f"Unknown Firebase project {project_id!r}. Valid projects: {', '.join(known)}"
            )
        return selected
    if args.apps:
        requested_ids = [part.strip() for part in args.apps.split(",") if part.strip()]
        if not requested_ids:
            raise ValueError("--apps must contain at least one app ID")
        by_id = {entry["id"]: entry for entry in catalog}
        missing = [app_id for app_id in requested_ids if app_id not in by_id]
        if missing:
            raise ValueError(f"Unknown app ID(s): {', '.join(missing)}")
        return [by_id[app_id] for app_id in requested_ids]

    app_id = args.app.strip()
    matched = [entry for entry in catalog if entry["id"] == app_id]
    if not matched:
        raise ValueError(f"Unknown app ID: {app_id!r}")
    return matched


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--app", help="Build one exact tenant catalog ID (e.g. andhra-pradesh-appsc-group-2)")
    group.add_argument("--apps", help="Comma-separated list of tenant catalog IDs to build")
    group.add_argument("--project", help="Build all 30 apps in one Firebase project (e.g. android-apps-001)")
    group.add_argument("--all", action="store_true", help="Build all 270 catalog apps sequentially")

    parser.add_argument(
        "--format",
        choices=("aab", "apk", "both"),
        default="aab",
        help="Artifact format to build (default: aab)",
    )
    parser.add_argument(
        "--build-type",
        choices=("release", "debug"),
        default="release",
        help="Build type (default: release; debug supports apk only)",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=DEFAULT_OUTPUT_DIR,
        help="Directory where built APKs/AABs are organized by project/app (default: dist_builds)",
    )
    parser.add_argument(
        "--skip-existing",
        action="store_true",
        help="Skip apps whose target APK/AAB already exists in --output-dir (enables resumable bulk builds)",
    )
    parser.add_argument(
        "--allow-fallback-firebase",
        action="store_true",
        help="Allow debug builds to run without downloaded google-services.json files",
    )
    parser.add_argument("--version-code", help="Optional integer versionCode override")
    parser.add_argument("--version-name", help="Optional versionName override")
    parser.add_argument("--gradle", default=None, help="Gradle executable (default: ./gradlew or gradle)")
    parser.add_argument("--report", type=Path, default=DEFAULT_REPORT, help="CSV report output path")
    parser.add_argument("--preflight-only", action="store_true", help="Validate inputs without invoking Gradle")
    parser.add_argument(
        "--require-admob",
        action="store_true",
        help="Block release builds for apps whose AdMob status is not VERIFIED or PARTIAL",
    )
    args = parser.parse_args()

    if args.build_type == "debug" and args.format != "apk":
        print("ERROR: --build-type debug only supports --format apk.", file=sys.stderr)
        return 2
    if args.allow_fallback_firebase and args.build_type == "release":
        print("ERROR: --allow-fallback-firebase is only allowed for debug builds, not release builds.", file=sys.stderr)
        return 2
    if args.version_code and not args.version_code.isdigit():
        print(f"ERROR: --version-code must be numeric (got {args.version_code!r}).", file=sys.stderr)
        return 2
    if args.version_name and not re.fullmatch(r"[A-Za-z0-9._-]+", args.version_name):
        print(f"ERROR: invalid --version-name {args.version_name!r}.", file=sys.stderr)
        return 2

    try:
        catalog = load_catalog()
        selected = select_entries(catalog, args)
        gradle_props = read_properties_file(ROOT / "gradle.properties")
        keystore_props = read_properties_file(ROOT / "keystore.properties")
    except (OSError, json.JSONDecodeError, ValueError) as error:
        print(f"Configuration validation failed: {error}", file=sys.stderr)
        return 2

    global_issues = android_sdk_issues()
    secrets: set[str] = set()
    if args.build_type == "release":
        signing_issues, secrets = release_signing_issues(gradle_props, keystore_props)
        global_issues.extend(signing_issues)

    gradle_path = resolve_gradle_executable(args.gradle)
    if not gradle_path:
        global_issues.append(f"Gradle executable not found: {args.gradle or 'gradlew / gradle'}")

    output_dir = args.output_dir if args.output_dir.is_absolute() else ROOT / args.output_dir
    tasks = gradle_tasks_for(args.build_type, args.format)

    admob_statuses = load_admob_status_map()
    rows: list[dict[str, str]] = []
    total = len(selected)
    for index, entry in enumerate(selected, start=1):
        admob_status = admob_statuses.get(entry["id"], "AWAITING_REGISTRATION")
        targets = expected_target_paths(output_dir, entry, args.build_type, args.format)
        if args.skip_existing and all(path.is_file() for path in targets.values()):
            rows.append(
                {
                    "app_config_id": entry["id"],
                    "app_name": entry["name"],
                    "application_id": entry["package"],
                    "firebase_project_id": entry["firebaseProjectId"],
                    "firebase_auth_tenant_id": entry["firebaseAuthTenantId"],
                    "firebase_config": "",
                    "admob_status": admob_status,
                    "status": "SKIPPED",
                    "aab_path": str(targets["aab"].relative_to(ROOT)) if "aab" in targets else "",
                    "apk_path": str(targets["apk"].relative_to(ROOT)) if "apk" in targets else "",
                    "reason": "existing artifact(s) present (--skip-existing)",
                    "build_log_tail": "",
                }
            )
            print(f"[{index}/{total}] SKIPPED {entry['id']} (already built)")
            continue

        firebase_config, firebase_issue = firebase_config_for(
            entry,
            allow_fallback=args.allow_fallback_firebase,
        )
        issues = list(global_issues)
        if firebase_issue:
            issues.append(firebase_issue)
        if args.require_admob and args.build_type == "release" and admob_status not in ("VERIFIED", "PARTIAL"):
            issues.append(f"AdMob status is {admob_status} (--require-admob)")

        row = {
            "app_config_id": entry["id"],
            "app_name": entry["name"],
            "application_id": entry["package"],
            "firebase_project_id": entry["firebaseProjectId"],
            "firebase_auth_tenant_id": entry["firebaseAuthTenantId"],
            "firebase_config": str(firebase_config.relative_to(ROOT)) if firebase_config else "",
            "admob_status": admob_status,
            "status": "BLOCKED" if issues else "PENDING",
            "aab_path": "",
            "apk_path": "",
            "reason": "; ".join(issues),
            "build_log_tail": "",
        }

        if not issues and not args.preflight_only:
            print(
                f"[{index}/{total}] Building {entry['id']} "
                f"({entry['firebaseProjectId']}, {args.build_type}/{args.format})..."
            )
            command = [
                gradle_path,
                *tasks,
                f"-PappId={entry['id']}",
                f"-PtenantId={entry['id']}",
                f"-PappConfigId={entry['id']}",
                "--no-daemon",
            ]
            if firebase_config is not None:
                command.append(f"-PgoogleServicesFile={firebase_config}")
            if args.version_code:
                command.append(f"-PversionCode={args.version_code}")
            if args.version_name:
                command.append(f"-PversionName={args.version_name}")

            completed = subprocess.run(
                command,
                cwd=ROOT,
                text=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                check=False,
            )

            if completed.returncode == 0:
                copied_ok = True
                missing_kinds: list[str] = []
                for kind, target_path in targets.items():
                    source_path = locate_built_artifact(entry, args.build_type, kind)
                    if source_path is None:
                        copied_ok = False
                        missing_kinds.append(kind)
                        continue
                    target_path.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(source_path, target_path)
                    row[f"{kind}_path"] = str(target_path.relative_to(ROOT))

                if copied_ok:
                    row["status"] = "SUCCESS"
                    print(f"[{index}/{total}] SUCCESS {entry['id']}")
                else:
                    row["status"] = "FAILED"
                    row["reason"] = f"Gradle succeeded but output missing for: {', '.join(missing_kinds)}"
                    row["build_log_tail"] = safe_build_log(completed.stdout, secrets)
                    print(f"[{index}/{total}] FAILED  {entry['id']}: {row['reason']}")
            else:
                row["status"] = "FAILED"
                row["reason"] = f"Gradle exited with status {completed.returncode}"
                row["build_log_tail"] = safe_build_log(completed.stdout, secrets)
                print(f"[{index}/{total}] FAILED  {entry['id']}: {row['reason']}")
        elif not issues:
            row["status"] = "READY"
        rows.append(row)

    report_path = args.report if args.report.is_absolute() else ROOT / args.report
    report_path.parent.mkdir(parents=True, exist_ok=True)
    with report_path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)

    counts = {
        status: sum(row["status"] == status for row in rows)
        for status in ("SUCCESS", "SKIPPED", "READY", "BLOCKED", "FAILED")
    }
    print(
        f"Processed {len(rows)} of {len(catalog)} configured apps: "
        f"{counts['SUCCESS']} built, {counts['SKIPPED']} skipped, "
        f"{counts['READY']} ready (preflight), {counts['BLOCKED']} blocked, {counts['FAILED']} failed."
    )
    print(f"Artifacts folder: {output_dir}")
    print(f"CSV report:       {report_path}")
    return 0 if counts["BLOCKED"] == 0 and counts["FAILED"] == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
