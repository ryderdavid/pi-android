"""Stage the v0.4.3 runtime from the hash-pinned upstream sideload28 APK."""
import hashlib
from pathlib import Path
import shutil
import sys
import zipfile

EXPECTED = "43e3c4881448345dbf9f9fb16936394a1de4ff091e21531ab021eb9fbaeea8db"
TARGET = Path(__file__).resolve().parents[1] / "app/src/main"


def digest(stream):
    h = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        h.update(block)
    return h.digest()


def stage(source):
    with source.open("rb") as stream:
        if digest(stream).hex() != EXPECTED:
            raise SystemExit("Expected the upstream sideload28 v0.4.3 APK")
        with zipfile.ZipFile(stream) as apk:
            selected = {}
            for item in apk.namelist():
                if item.startswith(("assets/runtime/", "assets/runtime-payloads/")) or item == "assets/runtime-revision.txt":
                    selected[item] = TARGET / item
                elif item.startswith("lib/arm64-v8a/") and not item.endswith("/libandroidx.graphics.path.so"):
                    selected[item] = TARGET / "jniLibs" / item[4:]
            for item, target in selected.items():
                if target.exists():
                    with target.open("rb") as old, apk.open(item) as new:
                        if digest(old) != digest(new):
                            raise SystemExit("Different runtime already exists at " + str(target))
            for item, target in selected.items():
                if target.exists():
                    continue
                target.parent.mkdir(exist_ok=True, parents=True)
                with apk.open(item) as src, target.open("xb") as dest:
                    shutil.copyfileobj(src, dest)
            print("Validated", len(selected), "runtime files")


if __name__ == "__main__":
    stage(Path(sys.argv[1]))
