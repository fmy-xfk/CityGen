"""Build both CityGen loader jars and collect them into dist/.

Usage (from the CityGen directory):
    python build.py
    python build.py fabric
    python build.py forge
"""

import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DIST = ROOT / "dist"
PLATFORMS = ("fabric", "forge")


def build(platform: str) -> None:
    project = ROOT / platform
    if not (project / "gradlew.bat").is_file():
        raise SystemExit(f"Gradle wrapper not found in {project}")
    print(f"==> building {platform} ...", flush=True)
    subprocess.run(["cmd.exe", "/c", "gradlew.bat", "clean", "build"], cwd=project, check=True)

    for jar in (project / "build" / "libs").glob("*.jar"):
        if "sources" in jar.name or "javadoc" in jar.name:
            continue
        DIST.mkdir(exist_ok=True)
        shutil.copy2(jar, DIST / jar.name)
        print(f"    -> dist/{jar.name}", flush=True)


def main() -> None:
    targets = sys.argv[1:] or list(PLATFORMS)
    for target in targets:
        if target not in PLATFORMS:
            raise SystemExit(f"Unknown platform {target!r}, expected one of: {', '.join(PLATFORMS)}")
        build(target)


if __name__ == "__main__":
    main()
