#!/usr/bin/env python3
"""Compile, package, sign and verify the native PocketHoldem Android app."""

import argparse
import hashlib
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED


ANDROID = Path(__file__).resolve().parent
ROOT = ANDROID.parent
SDK = Path(os.environ.get("POCKET_SDK", "/tmp/pocket-android-sdk")).resolve()
KEYS = Path(os.environ.get("POCKET_SIGNING_DIR", "/tmp/pocket-android-private")).resolve()
TOOLS = SDK / "android-15"
FRAMEWORK = SDK / "android-35" / "android.jar"
KEYSTORE = KEYS / "pocket.p12"
PASSWORD = KEYS / "pocket.pass"


def run(*args):
    subprocess.run([str(a) for a in args], check=True)


def ensure_signing_key():
    KEYS.mkdir(mode=0o700, parents=True, exist_ok=True)
    if KEYS.stat().st_uid != os.getuid() or KEYS.stat().st_mode & 0o077:
        raise SystemExit("Refusing non-private signing directory. Use chmod 700.")
    if KEYSTORE.is_file() and PASSWORD.is_file():
        return
    if KEYSTORE.exists() or PASSWORD.exists():
        raise SystemExit("Incomplete signing credentials. Restore your key backup to continue.")
    with PASSWORD.open("x") as f:
        f.write(secrets.token_urlsafe(42) + "\n")
    run("keytool", "-genkeypair", "-alias", "pocket", "-storetype", "PKCS12",
        "-keyalg", "RSA", "-keysize", "3072", "-validity", "12000", "-keystore", KEYSTORE,
        "-storepass:file", PASSWORD, "-dname", "CN=PocketHoldem Release", "-noprompt")


def package(work, output):
    for folder in ("assets", "classes", "dex", "generated"):
        (work / folder).mkdir()
    resources = ANDROID / "assets"
    assets = sorted(p.relative_to(resources) for p in resources.rglob("*") if p.is_file() and (p.suffix==".png" or p.name=="LICENSE.txt"))
    if not assets:
        raise RuntimeError("No PNG files found under native/assets")
    for name in assets:
        target = work / "assets" / name
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(resources / name, target)
    compiled = work / "compiled.zip"
    base = work / "base.apk"
    aligned = work / "aligned.apk"
    signed = work / "signed.apk"
    run(TOOLS / "aapt2", "compile", "--dir", ANDROID / "res", "-o", compiled)
    run(TOOLS / "aapt2", "link", "-I", FRAMEWORK, "-A", work / "assets",
        "--manifest", ANDROID / "AndroidManifest.xml", "--java", work / "generated",
        "-o", base, compiled)
    bootpath = os.pathsep.join([str(FRAMEWORK), str(TOOLS / "core-lambda-stubs.jar")])
    run("java", "-jar", SDK / "ecj.jar", "-8", "-proc:none", "-encoding", "UTF-8",
        "-bootclasspath", bootpath, "-d", work / "classes",
        *sorted((work / "generated").rglob("*.java")), *sorted((ANDROID / "src").rglob("*.java")))
    run(TOOLS / "d8", "--min-api", "26", "--release", "--lib", FRAMEWORK,
        "--output", work / "dex", *sorted((work / "classes").rglob("*.class")))
    with ZipFile(base, "a") as apk:
        apk.write(work / "dex" / "classes.dex", "classes.dex", compress_type=ZIP_DEFLATED)
    run(TOOLS / "zipalign", "-f", "4", base, aligned)
    ensure_signing_key()
    run(TOOLS / "apksigner", "sign", "--ks", KEYSTORE, "--ks-key-alias", "pocket",
        "--ks-pass", "file:" + str(PASSWORD), "--v4-signing-enabled", "false",
        "--out", signed, aligned)
    run(TOOLS / "apksigner", "verify", "--verbose", "--print-certs", signed)
    run(TOOLS / "zipalign", "-c", "4", signed)
    check = subprocess.check_output([TOOLS / "aapt", "dump", "badging", signed], text=True)
    for ref in ("package: name='com.pocketpractice.holdem.cup'", "sdkVersion:'26'",
                "versionCode='3'", "versionName='1.1'", "application-label:'随手德扑·赛'",
                "targetSdkVersion:'35'", "launchable-activity: name='com.pocketpractice.holdem.MainActivity'"):
        if ref not in check:
            raise RuntimeError("Missing APK metadata: " + ref)
    if "uses-permission" in check:
        raise RuntimeError("Unexpected permission")
    with ZipFile(signed) as apk:
        if apk.testzip() is not None:
            raise RuntimeError("Invalid APK archive")
        if {s for s in apk.namelist() if s.startswith("assets/")} != {"assets/" + s.as_posix() for s in assets}:
            raise RuntimeError("Unexpected packaged assets")
        for name in assets:
            if apk.read("assets/" + name.as_posix()) != (resources / name).read_bytes():
                raise RuntimeError("Asset differs: " + str(name))
    # Create a fresh inode beside the destination so existing file metadata
    # cannot carry over to the new release and readers only see verified bytes.
    with tempfile.TemporaryDirectory(prefix=".holdem-release-", dir=output.parent) as stage:
        pending = Path(stage) / output.name
        shutil.copyfile(signed, pending)
        os.replace(pending, output)
    print(output, output.stat().st_size, "bytes")
    print("SHA256", hashlib.sha256(output.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "PocketHoldem-1.1.apk")
    args = parser.parse_args()
    os.umask(0o077)
    with tempfile.TemporaryDirectory(prefix="pocket-build-") as tmp:
        package(Path(tmp), args.out.absolute())
