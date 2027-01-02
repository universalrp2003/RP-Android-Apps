#!/usr/bin/env python3
"""Stage the four official RP Astrology Desktop x64 release assets.

The candidate workflow has already validated each package on its own OS.  This
helper only selects those validated artifacts, gives them the public versioned
names, and writes a checksum manifest in the release directory.  It never
creates or modifies a GitHub release by itself.
"""

from __future__ import annotations

import argparse
import hashlib
import shutil
import sys
from pathlib import Path


class ReleaseStagingError(ValueError):
    """The CI artifacts do not form exactly the requested release set."""


def _one_file(directory: Path, suffix: str, label: str) -> Path:
    if not directory.is_dir():
        raise ReleaseStagingError(f"{label}: artifact directory is missing: {directory}")
    matches = sorted(path for path in directory.rglob("*")
                     if path.is_file() and path.name.endswith(suffix))
    if len(matches) != 1:
        raise ReleaseStagingError(
            f"{label}: expected exactly one *{suffix} file, found {len(matches)}"
        )
    if matches[0].stat().st_size == 0:
        raise ReleaseStagingError(f"{label}: package is empty: {matches[0]}")
    return matches[0]


def stage_release(
    windows_installer: Path,
    windows_bundle: Path,
    linux_installer: Path,
    linux_bundle: Path,
    output: Path,
    version: str,
) -> list[dict[str, object]]:
    """Copy exactly four artifacts and return their size and SHA-256 metadata."""
    if not version or any(character not in "0123456789." for character in version):
        raise ReleaseStagingError(f"Invalid desktop version: {version!r}")
    if output.exists() and any(output.iterdir()):
        raise ReleaseStagingError(f"Release output directory must be empty: {output}")
    output.mkdir(parents=True, exist_ok=True)

    sources = {
        f"RP-Astrology-Desktop-{version}-windows-x64.msi": _one_file(
            windows_installer, ".msi", "Windows MSI"),
        f"RP-Astrology-Desktop-{version}-windows-x64.zip": _one_file(
            windows_bundle, ".zip", "Windows portable bundle"),
        f"RP-Astrology-Desktop-{version}-linux-x64.deb": _one_file(
            linux_installer, ".deb", "Linux DEB installer"),
        f"RP-Astrology-Desktop-{version}-linux-x64.tar.gz": _one_file(
            linux_bundle, ".tar.gz", "Linux portable bundle"),
    }

    metadata: list[dict[str, object]] = []
    for name, source in sources.items():
        destination = output / name
        shutil.copyfile(source, destination)
        data = destination.read_bytes()
        metadata.append({
            "name": name,
            "bytes": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
        })

    manifest = output / "SHA256SUMS.txt"
    manifest.write_text(
        "".join(f"{item['sha256']}  {item['name']}\n" for item in metadata),
        encoding="utf-8",
    )
    expected = set(sources) | {manifest.name}
    actual = {path.name for path in output.iterdir()}
    if actual != expected:
        raise ReleaseStagingError(f"Unexpected release directory contents: {sorted(actual)}")
    return metadata


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--windows-installer", type=Path, required=True)
    parser.add_argument("--windows-bundle", type=Path, required=True)
    parser.add_argument("--linux-installer", type=Path, required=True)
    parser.add_argument("--linux-bundle", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--version", required=True)
    args = parser.parse_args(argv)
    metadata = stage_release(
        args.windows_installer, args.windows_bundle,
        args.linux_installer, args.linux_bundle, args.output, args.version,
    )
    for item in metadata:
        print(f"STAGED {item['name']} bytes={item['bytes']} sha256={item['sha256']}")
    print(f"WROTE {args.output / 'SHA256SUMS.txt'}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (ReleaseStagingError, OSError) as error:
        print(f"RELEASE_ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
