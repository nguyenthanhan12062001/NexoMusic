#!/usr/bin/env python3
"""
Nexo Music — Pre-Submission Google Play Compliance Guard.
Inspired by mjmirza/app-store-compliance & Google Play Developer Program policies.
Verifies manifest permissions, metadata rules, system integrity, and distribution isolation.
"""

from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

PROHIBITED_BASE_PERMISSIONS = {
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VIDEO",
    "android.permission.WRITE_EXTERNAL_STORAGE",
    "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.MANAGE_EXTERNAL_STORAGE",
}

PROHIBITED_PLAY_PERMISSIONS = PROHIBITED_BASE_PERMISSIONS | {
    "android.permission.INTERNET",
}

BUZZWORD_PATTERN = re.compile(
    r"\b(free|best|top|#1|number\s*one|download\s+now)\b",
    re.IGNORECASE,
)

DCL_PATTERNS = [
    (re.compile(r"\bDexClassLoader\b"), "Dynamic Code Loading via DexClassLoader is prohibited on Google Play."),
    (re.compile(r"\bInMemoryDexClassLoader\b"), "Dynamic Code Loading via InMemoryDexClassLoader is prohibited on Google Play."),
    (re.compile(r"Manifest\.permission\.READ_MEDIA_(IMAGES|VIDEO)\b"), "Use PickVisualMedia Photo Picker instead of broad image/video permissions."),
]


def check_manifest(manifest_path: Path, distribution: str, is_merged: bool = False) -> list[str]:
    errors: list[str] = []
    if not manifest_path.exists():
        return [f"Manifest not found: {manifest_path}"]

    tree = ET.parse(manifest_path)
    root = tree.getroot()

    forbidden = PROHIBITED_PLAY_PERMISSIONS if (distribution == "play" or not is_merged) else (
        PROHIBITED_BASE_PERMISSIONS - {"android.permission.REQUEST_INSTALL_PACKAGES"}
    )

    for perm in root.findall("uses-permission"):
        name = perm.attrib.get(f"{ANDROID_NS}name", "")
        if name in forbidden:
            errors.append(
                f"{manifest_path}: prohibited permission '{name}' for distribution='{distribution}'."
            )
        if name == "android.permission.READ_EXTERNAL_STORAGE":
            max_sdk = perm.attrib.get(f"{ANDROID_NS}maxSdkVersion")
            if not max_sdk or int(max_sdk) > 32:
                errors.append(
                    f"{manifest_path}: READ_EXTERNAL_STORAGE must declare android:maxSdkVersion='32'."
                )

    app = root.find("application")
    if app is not None:
        allow_backup = app.attrib.get(f"{ANDROID_NS}allowBackup")
        if allow_backup != "false":
            errors.append(f"{manifest_path}: android:allowBackup must be 'false'.")

        for tag_name in ("activity", "service", "receiver"):
            for comp in app.findall(tag_name):
                has_filter = comp.find("intent-filter") is not None
                exported = comp.attrib.get(f"{ANDROID_NS}exported")
                comp_name = comp.attrib.get(f"{ANDROID_NS}name", tag_name)
                if has_filter and exported not in ("true", "false"):
                    errors.append(
                        f"{manifest_path}: {tag_name} '{comp_name}' with <intent-filter> must declare android:exported."
                    )
                if tag_name == "service" and "Playback" in comp_name:
                    fg_type = comp.attrib.get(f"{ANDROID_NS}foregroundServiceType", "")
                    if "mediaPlayback" not in fg_type:
                        errors.append(
                            f"{manifest_path}: playback service '{comp_name}' must declare foregroundServiceType='mediaPlayback'."
                        )

        for provider in app.findall("provider"):
            p_name = provider.attrib.get(f"{ANDROID_NS}name", "provider")
            if provider.attrib.get(f"{ANDROID_NS}exported") != "false":
                errors.append(f"{manifest_path}: provider '{p_name}' must set android:exported='false'.")

    return errors


def check_metadata_titles(res_dir: Path) -> list[str]:
    errors: list[str] = []
    for strings_file in sorted(res_dir.glob("values*/strings.xml")):
        tree = ET.parse(strings_file)
        for elem in tree.getroot().findall("string"):
            if elem.attrib.get("name") == "app_name":
                title = (elem.text or "").strip()
                if not title:
                    errors.append(f"{strings_file}: app_name cannot be empty.")
                if len(title) > 30:
                    errors.append(f"{strings_file}: app_name '{title}' exceeds 30-character Play limit ({len(title)}).")
                if title.isupper() and len(title) > 3:
                    errors.append(f"{strings_file}: app_name '{title}' must not be ALL CAPS.")
                if BUZZWORD_PATTERN.search(title):
                    errors.append(f"{strings_file}: app_name '{title}' contains promotional buzzwords.")
    return errors


def check_source_integrity(src_dir: Path, build_gradle: Path) -> list[str]:
    errors: list[str] = []
    for kt_file in sorted(src_dir.rglob("*.kt")):
        content = kt_file.read_text(encoding="utf-8")
        for pattern, message in DCL_PATTERNS:
            if pattern.search(content):
                errors.append(f"{kt_file}: {message}")

    # Verify self-update is properly gated behind BuildConfig.SELF_UPDATE_ENABLED
    for required_file in (
        src_dir / "com" / "example" / "ui" / "viewmodel" / "MainViewModel.kt",
        src_dir / "com" / "example" / "MainActivity.kt",
        src_dir / "com" / "example" / "ui" / "screens" / "SettingsScreen.kt",
    ):
        if required_file.exists():
            text = required_file.read_text(encoding="utf-8")
            if "BuildConfig.SELF_UPDATE_ENABLED" not in text:
                errors.append(
                    f"{required_file}: must gate self-update UI/logic behind BuildConfig.SELF_UPDATE_ENABLED."
                )

    gradle_text = build_gradle.read_text(encoding="utf-8")
    if "productFlavors" in gradle_text:
        errors.append(f"{build_gradle}: productFlavors are not allowed; use -Pdistribution=play|github.")
    if "includeInApk = false" not in gradle_text:
        errors.append(f"{build_gradle}: dependenciesInfo.includeInApk = false is recommended for clean release metadata.")

    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Pre-submission Google Play compliance guard for Nexo Music.")
    parser.add_argument("--distribution", choices=["github", "play"], default="play")
    parser.add_argument("--merged-manifest", default=None)
    args = parser.parse_args()

    repo_root = Path(__file__).resolve().parents[2]
    base_manifest = repo_root / "app" / "src" / "main" / "AndroidManifest.xml"
    res_dir = repo_root / "app" / "src" / "main" / "res"
    java_dir = repo_root / "app" / "src" / "main" / "java"
    build_gradle = repo_root / "app" / "build.gradle.kts"

    errors: list[str] = []
    errors.extend(check_manifest(base_manifest, distribution="play", is_merged=False))
    if args.merged_manifest:
        errors.extend(check_manifest(Path(args.merged_manifest), distribution=args.distribution, is_merged=True))
    errors.extend(check_metadata_titles(res_dir))
    errors.extend(check_source_integrity(java_dir, build_gradle))

    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1

    print(f"OK: Play compliance checks passed (distribution={args.distribution})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
