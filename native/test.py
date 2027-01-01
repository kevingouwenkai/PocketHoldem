#!/usr/bin/env python3
"""Run the game and coaching checks on a JVM, without an Android device."""
import hashlib
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
BASE = "https://repo.maven.apache.org/maven2/"
DEPENDENCIES = {
    "ecj.jar": ("org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar",
                "01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948"),
    "json.jar": ("org/json/json/20240303/json-20240303.jar",
                 "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed"),
}


def tests():
    cache = Path(os.environ.get("POCKET_SDK", Path.home() / ".cache/pocket-holdem/sdk"))
    cache.mkdir(parents=True, exist_ok=True, mode=0o700)
    source = HERE / "src/com/pocketpractice/holdem"
    with TemporaryDirectory(dir=cache) as tmp:
        output = Path(tmp)
        for name, (path, digest) in DEPENDENCIES.items():
            dest = cache / name
            source_file = dest if dest.is_file() else output / name
            if source_file != dest:
                subprocess.run(["curl", "-fsSL", "--max-time", "120", "--retry", "2",
                                BASE + path, "-o", source_file], check=True)
            if hashlib.sha256(source_file.read_bytes()).hexdigest() != digest:
                raise SystemExit(f"Checksum mismatch for {name}")
            if source_file != dest:
                source_file.replace(dest)
        subprocess.run(["java", "-jar", cache / "ecj.jar", "-8", "-proc:none",
                        "-encoding", "UTF-8", "-classpath", cache / "json.jar",
                        "-d", output, source / "Game.java", source / "Coach.java", source / "Narrator.java",
                        *sorted((HERE / "checks").glob("*.java"))], check=True)
        for name in ("GameTest", "SessionTest", "TournamentTest", "AudioTest"):
            subprocess.run(["java", "-cp", os.pathsep.join([str(cache / "json.jar"), tmp]),
                            name], check=True)


if __name__ == "__main__":
    tests()
