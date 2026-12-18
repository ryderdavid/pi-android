#!/usr/bin/env python3
"""Exercise the manifest and resource links in an optimized Pi Studio APK."""
import os
from pathlib import Path
import re
import subprocess
import sys

aapt = Path(os.environ["ANDROID_HOME"]) / "build-tools/37.0.0/aapt2"
apk = sys.argv[1]


def dump(what, *extra):
    return subprocess.check_output([aapt, "dump", what, apk, *extra], text=True)


table = dump("resources")


def resource(name):
    match = re.search(r"resource (0x\w+) " + re.escape(name) +
                      r"\s+\([^)]*\) \(file\) (\S+) type=XML", table)
    if not match:
        raise SystemExit("Missing " + name)
    return match[1], dump("xmltree", "--file", match[2])


launcher_id, launcher = resource("mipmap/ic_launcher")
manifest = dump("xmltree", "--file", "AndroidManifest.xml")
assert re.search(r"android:icon\([^)]+\)=@" + launcher_id + r"\b", manifest)
assert "E: adaptive-icon " in launcher
for layer, name, paths in [
    ("background", "studio_cobalt", 50),
    ("foreground", "studio_porcelain", 5),
    ("monochrome", "ic_launcher_monochrome", 1),
]:
    identifier, vector = resource("drawable/" + name)
    assert re.search(r"E: " + layer + r" [^\n]*\n[^\n]*=@" + identifier + r"\b", launcher)
    assert vector.count("E: path ") == paths
    print(f"Verified {layer} -> {name} ({paths} paths)")
