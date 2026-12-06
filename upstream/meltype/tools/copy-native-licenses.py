# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
"""Copy notices from the NuGet packages used in a NativeAOT publish."""

import json
from pathlib import Path
import shutil
import sys


assets_path, rid, output_path = sys.argv[1:]
assets = json.loads(Path(assets_path).read_text())
output = Path(output_path)
output.mkdir(parents=True, exist_ok=True)
folders = [Path(folder) for folder in assets["packageFolders"]]
versions = {
    name.lower(): version
    for name, version in (key.split("/", 1) for key in assets["libraries"])
}
for framework in assets["project"]["frameworks"].values():
    for dependency in framework.get("downloadDependencies", []):
        minimum, separator, maximum = dependency["version"].strip("[]").partition(", ")
        if not separator or minimum == maximum:
            versions.setdefault(dependency["name"].lower(), minimum)


def copy_notices(package, version, prefix, required):
    for folder in folders:
        package_path = folder / package / version
        if package_path.is_dir():
            files = {path.name.lower(): path for path in package_path.iterdir()}
            for filename in required:
                if filename not in files:
                    raise SystemExit(f"Missing {filename} in {package} {version}")
                shutil.copyfile(files[filename], output / f"{prefix}-{filename}")
            return
    raise SystemExit(f"Missing restored package {package} {version}")


if "microsoft.dotnet.ilcompiler" in versions:
    runtime = f"microsoft.netcore.app.runtime.nativeaot.{rid}"
    runtime_version = versions.get(runtime, versions["microsoft.dotnet.ilcompiler"])
    prefix = "dotnet-nativeaot" if rid.startswith("win-") else "dotnet"
    copy_notices(runtime, runtime_version, prefix, ["license.txt", "third-party-notices.txt"])
else:
    runtime = f"microsoft.netcore.app.runtime.{rid}"
    copy_notices(runtime, versions[runtime], "dotnet", ["license.txt", "third-party-notices.txt"])
    desktop = f"microsoft.windowsdesktop.app.runtime.{rid}"
    copy_notices(desktop, versions[desktop], "windowsdesktop", ["license"])

if "skiasharp" in versions:
    platform = "win32" if rid.startswith("win-") else "macos"
    for library in ("skiasharp", "harfbuzzsharp"):
        copy_notices(library, versions[library], library, ["license.txt"])
        native = f"{library}.nativeassets.{platform}"
        copy_notices(native, versions[native], f"{library}-{platform}",
                     ["license.txt", "third-party-notices.txt"])
