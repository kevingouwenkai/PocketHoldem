#!/usr/bin/env python3
"""Set up a private Linux x86-64 Android SDK and ECJ compiler for build.py."""

import hashlib
import os
from pathlib import Path
import subprocess


sdk = Path(os.environ.get("POCKET_SDK", "/tmp/pocket-android-sdk")).resolve()
sdk.mkdir(mode=0o700, parents=True, exist_ok=True)
if sdk.stat().st_uid != os.getuid() or sdk.stat().st_mode & 0o022:
    raise SystemExit("Use a private, writable SDK directory.")


def obtain(name, url, digest):
    dest = sdk / name
    if not dest.is_file():
        tmp = dest.with_suffix(".incomplete")
        subprocess.run(["curl", "-fLsS", "--retry", "2", "--max-time", "300", url, "-o", tmp],
                       check=True)
        if hashlib.sha256(tmp.read_bytes()).hexdigest() != digest:
            raise SystemExit("Unexpected content for " + name)
        tmp.replace(dest)
    if hashlib.sha256(dest.read_bytes()).hexdigest() != digest:
        raise SystemExit("Unexpected content for " + name)


base = "https://dl.google.com/android/repository/"
obtain("bt35.zip", base + "build-tools_r35_linux.zip",
       "bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88")
obtain("platform35.zip", base + "platform-35_r02.zip",
       "0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0")
obtain("ecj.jar", "https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar",
       "01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948")
subprocess.run(["unzip", "-qo", "bt35.zip"], cwd=sdk, check=True)
subprocess.run(["unzip", "-qo", "platform35.zip", "android-35/android.jar"], cwd=sdk, check=True)
print("Tools ready:", sdk)
