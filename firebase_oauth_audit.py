#!/usr/bin/env python3
"""Firebase OAuth Configuration Audit - Main module"""
import json
import csv
import os
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent
APPS_CONFIG = ROOT / "app" / "src" / "main" / "assets" / "apps_config.json"
FIREBASE_PROJECTS = ROOT / "firebase-projects.json"
APP_IDENTITY_AUDIT = ROOT / "APP_IDENTITY_AUDIT.csv"


def load_apps_config():
    with open(APPS_CONFIG, "r", encoding="utf-8") as f:
        return json.load(f)


def load_firebase_projects():
    with open(FIREBASE_PROJECTS, "r", encoding="utf-8") as f:
        data = json.load(f)
    projects = {}
    for proj in data["projects"]:
        projects[proj["projectId"]] = {
            "name": proj["name"],
            "projectNumber": proj["projectNumber"]
        }
    return projects


def load_app_identity_audit():
    apps = {}
    with open(APP_IDENTITY_AUDIT, "r", encoding="utf-8-sig") as f:
        reader = csv.DictReader(f)
        for row in reader:
            apps[row["application_id"]] = {
                "app_config_id": row["app_config_id"],
                "display_name": row["display_name"]
            }
    return apps


def audit_sha1_fingerprints(apps_config):
    """Check SHA-1 fingerprints for Debug and Release certificates."""
    print("SHA-1 FINGERPRINTS AUDIT")
    results = {
        "total_apps": len(apps_config),
        "apps_with_debug_sha1": 0,
        "apps_with_release_sha1": 0,
        "missing_debug": [],
        "missing_release": [],
        "sha1_debug_std": "D4:E3:2E:0A:A6:1F:81:B9:E1:C0:69:4C:AF:E1:93:6B:57:DD:20:4D",
    }

    for app in apps_config:
        pkg = app.get("package", "")
        sha1_debug = app.get("sha1Debug", "")
        sha1_release = app.get("sha1Release", "")

        if sha1_debug and sha1_debug.strip() and sha1_debug != results["sha1_debug_std"]:
            results["apps_with_debug_sha1"] += 1
        else:
            results["missing_debug"].append({
                "id": app.get("id", ""),
                "package": pkg,
                "project": app.get("firebaseProjectId", ""),
            })

        if sha1_release and sha1_release.strip():
            results["apps_with_release_sha1"] += 1
        else:
            results["missing_release"].append({
                "id": app.get("id", ""),
                "package": pkg,
                "project": app.get("firebaseProjectId", ""),
            })

    print(f"  Total apps: {results['total_apps']}")
    print(f"  Apps with Debug SHA-1: {results['apps_with_debug_sha1']}")
    print(f"  Apps with Release SHA-1: {results['apps_with_release_sha1']}")
    print(f"  Missing Debug SHA-1: {len(results['missing_debug'])}")
    print(f"  Missing Release SHA-1: {len(results['missing_release'])}")

    return results


def audit_android_oauth_clients(apps_config, firebase_projects):
    """Audit Android OAuth Clients (client_type: 1)."""
    print("ANDROID OAUTH CLIENTS (client_type: 1) AUDIT")

    # Group apps by firebaseProjectId
    projects_apps = defaultdict(list)
    for app in apps_config:
        pid = app.get("firebaseProjectId", "")
        projects_apps[pid].append(app)

    results = {
        "total_apps": len(apps_config),
        "apps_by_project": {},
        "missing_sha1_debug": [],
        "missing_sha1_release": [],
        "duplicate_packages": [],
        "package_count": len(set(app.get("package", "") for app in apps_config)),
    }

    for proj_id in sorted(projects_apps.keys()):
        proj_apps = projects_apps[proj_id]
        proj_name = firebase_projects.get(proj_id, {}).get("name", proj_id)

        print(f"\nProject {proj_id} ({proj_name}): {len(proj_apps)} apps")

        packages = []
        sha1_debug_present = []
        sha1_release_present = []

        for app in proj_apps:
            pkg = app.get("package", "")
            sha1_debug = app.get("sha1Debug", "")
            sha1_release = app.get("sha1Release", "")

            packages.append(pkg)

            debug_ok = bool(sha1_debug and sha1_debug.strip() and sha1_debug != "D4:E3:2E:0A:A6:1F:81:B9:E1:C0:69:4C:AF:E1:93:6B:57:DD:20:4D")
            release_ok = bool(sha1_release and sha1_release.strip() and sha1_release != "D4:E3:2E:0A:A6:1F:81:B9:E1:C0:69:4C:AF:E1:93:6B:57:DD:20:4D")

            sha1_debug_present.append(debug_ok)
            sha1_release_present.append(release_ok)

            if not debug_ok:
                results["missing_sha1_debug"].append({
                    "id": app.get("id", ""),
                    "package": pkg,
                    "project": proj_id
                })

            if not release_ok:
                results["missing_sha1_release"].append({
                    "id": app.get("id", ""),
                    "package": pkg,
                    "project": proj_id
                })

        # Check for duplicate packages
        from collections import Counter
        pkg_counts = Counter(packages)
        dups = {pkg: count for pkg, count in pkg_counts.items() if count > 1}

        if dups:
            results["duplicate_packages"].extend(
                [{"package": pkg, "count": count, "project": proj_id}
                 for pkg, count in dups.items()]
            )
            print(f"  WARNING: Duplicate package names found: {dups}")

        unique_packages = len(set(packages))
        total_packages = len(packages)

        print(f"  Packages: {unique_packages} unique / {total_packages} total")
        print(f"  Duplicate packages: {unique_packages < total_packages}")

        results["apps_by_project"][proj_id] = {
            "count": len(proj_apps),
            "unique_packages": unique_packages,
            "total_packages": total_packages,
            "has_duplicates": unique_packages < total_packages,
            "missing_sha1_debug": sum(1 for d in sha1_debug_present if not d),
            "missing_sha1_release": sum(1 for r in sha1_release_present if not r),
        }

    return results