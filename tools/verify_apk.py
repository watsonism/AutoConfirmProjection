#!/usr/bin/env python3
"""Verify release APK packaging/signature, not on-device behavior.

Usage: python3 tools/verify_apk.py file.apk --build-tools "$ANDROID_HOME/build-tools/34.0.0"
"""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import zipfile


def require(condition, message):
    if not condition:
        raise SystemExit("FAIL: " + message)


def run(*args):
    result = subprocess.run([str(a) for a in args], text=True, capture_output=True)
    require(result.returncode == 0, result.stderr or result.stdout)
    return result.stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=pathlib.Path)
    parser.add_argument("--build-tools", type=pathlib.Path, required=True)
    args = parser.parse_args()
    with zipfile.ZipFile(args.apk) as apk:
        require(apk.testzip() is None, "ZIP integrity check")
        require(len(apk.namelist()) == len(set(apk.namelist())), "duplicate ZIP entries")
        require("assets/xposed_init" in apk.namelist(), "missing assets/xposed_init")
        require(apk.read("assets/xposed_init").decode().strip() ==
                "com.lain.autoconfirmprojection.AutoConfirmProjection", "wrong Xposed entry point")
        dex_files = [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        require(bool(dex_files), "no DEX files")
        forbidden = [n for n in apk.namelist() if n.endswith((".jks", ".keystore"))
                     or n in ("local.properties", "keystore.properties", ".env")]
        require(not forbidden, "private build/signing files packaged")
    bt = args.build_tools
    signature = run(bt / "apksigner", "verify", "--verbose", "--print-certs", args.apk)
    require(any(marker in signature for marker in (
                "Verified using v2 scheme (APK Signature Scheme v2): true",
                "Verified using v3 scheme (APK Signature Scheme v3): true")),
            "APK v2/v3 signature not verified")
    badging = run(bt / "aapt", "dump", "badging", args.apk)
    require("name='com.lain.autoconfirmprojection'" in badging, "wrong package name")
    require("versionCode='1'" in badging and "versionName='0.1.0-rc.1'" in badging,
            "unexpected release version")
    require("sdkVersion:'29'" in badging and "targetSdkVersion:'34'" in badging,
            "unexpected SDK versions")
    require("application-debuggable" not in badging, "debuggable APK")
    require("uses-permission:" not in badging, "unexpected manifest permissions")
    manifest = run(bt / "aapt", "dump", "xmltree", args.apk, "AndroidManifest.xml")
    for marker in ("xposedmodule", "xposedminversion", "xposeddescription", "xposedscope"):
        require(marker in manifest, "missing Xposed metadata: " + marker)
    resources = run(bt / "aapt", "dump", "--values", "resources", args.apk)
    require("com.android.systemui" in resources, "missing System UI scope")
    dex = run(bt / "dexdump", args.apk)
    definitions = re.findall(r"Class descriptor\s*:\s*'([^']+)'", dex)
    require("Lcom/lain/autoconfirmprojection/AutoConfirmProjection;" in definitions,
            "entry point class not defined")
    require(not any(d.startswith("Lde/robv/android/xposed/") for d in definitions),
            "compile-only Xposed API bundled")
    cert = re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-f]+)", signature)
    if cert is None:
        raise SystemExit("FAIL: missing signer certificate digest")
    print(json.dumps({"apk": args.apk.name, "sha256": hashlib.sha256(args.apk.read_bytes()).hexdigest(),
                      "signer_certificate_sha256": cert.group(1), "defined_classes": len(definitions),
                      "zip_integrity": "pass", "xposed_entry_point": "pass", "signature": "pass",
                      "release_manifest": "pass", "scope": "com.android.systemui",
                      "xposed_api_not_bundled": "pass", "phone_test_of_this_apk": "not performed"}, indent=2))


if __name__ == "__main__":
    main()
