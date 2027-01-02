import ctypes
import ctypes.util
import gzip
import io
from pathlib import Path
import struct
import sys
import tarfile
import tempfile
import unittest
import zipfile
import zlib

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from site_ledger_desktop_candidate import (  # noqa: E402
    EXPECTED_TESTS,
    REQUIRED_RESOURCES,
    CandidateValidationError,
    validate_bundle,
    validate_installer,
    validate_test_reports,
)
from site_ledger_desktop_assets import icons  # noqa: E402


def make_jar(entries):
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w") as jar:
        for name, data in entries.items():
            jar.writestr(name, data)
    return output.getvalue()


def bundle_files(platform):
    image_icons = icons()
    resources = {name: b"font-or-license" * 100 for name in REQUIRED_RESOURCES
                 if not name.startswith("icons/")}
    resources.update({"icons/site-ledger.png": image_icons[256],
                      "icons/site-ledger.ico": __import__("site_ledger_desktop_assets").ico(image_icons)})
    application = make_jar(resources)
    runtime = make_jar({"androidx/compose/runtime/Composer.class": b"runtime"})
    if platform == "windows":
        return {
            "bin/site-ledger-desktop.bat": b"@echo off",
            "lib/sitekanakku-desktop.jar": application,
            "lib/runtime-desktop-1.9.0.jar": runtime,
            "runtime/bin/java.exe": b"MZ" + b"\0" * 2048,
            "runtime/lib/modules": b"modules" + b"\0" * 2048,
            "runtime/legal/java.base/LICENSE": b"java license",
            "LICENSE": b"license",
        }
    return {
        "bin/site-ledger-desktop": b"#!/bin/sh\n",
        "lib/sitekanakku-desktop.jar": application,
        "lib/runtime-desktop-1.9.0.jar": runtime,
        "lib/runtime/bin/java": b"\x7fELF" + b"\0" * 2048,
        "lib/runtime/lib/modules": b"modules" + b"\0" * 2048,
        "lib/runtime/legal/java.base/LICENSE": b"java license",
        "LICENSE": b"license",
    }


def write_archive(path, platform, files):
    if platform == "windows":
        with zipfile.ZipFile(path, "w") as archive:
            for name, data in files.items():
                archive.writestr(name, data)
    else:
        with tarfile.open(path, "w:gz") as archive:
            for name, data in files.items():
                info = tarfile.TarInfo(name)
                info.size = len(data)
                archive.addfile(info, io.BytesIO(data))


def zstd_compress(data):
    library = ctypes.CDLL(ctypes.util.find_library("zstd"))
    library.ZSTD_createCCtx.restype = ctypes.c_void_p
    library.ZSTD_CCtx_setParameter.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int]
    library.ZSTD_CCtx_setParameter.restype = ctypes.c_size_t
    library.ZSTD_compressBound.argtypes = [ctypes.c_size_t]
    library.ZSTD_compressBound.restype = ctypes.c_size_t
    library.ZSTD_compress2.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_size_t,
                                       ctypes.c_void_p, ctypes.c_size_t]
    library.ZSTD_compress2.restype = ctypes.c_size_t
    library.ZSTD_isError.argtypes = [ctypes.c_size_t]
    library.ZSTD_isError.restype = ctypes.c_uint
    library.ZSTD_freeCCtx.argtypes = [ctypes.c_void_p]
    context = library.ZSTD_createCCtx()
    if library.ZSTD_isError(library.ZSTD_CCtx_setParameter(context, 200, 0)):
        raise RuntimeError("Could not configure zstd")
    source = ctypes.create_string_buffer(data)
    output = ctypes.create_string_buffer(library.ZSTD_compressBound(len(data)))
    written = library.ZSTD_compress2(context, output, len(output), source, len(data))
    library.ZSTD_freeCCtx(context)
    if library.ZSTD_isError(written):
        raise RuntimeError("Could not compress zstd")
    return output.raw[:written]


def write_deb(path, files, compression="zst"):
    payload = io.BytesIO()
    with tarfile.open(fileobj=payload, mode="w") as tar:
        for name, data in files.items():
            info = tarfile.TarInfo(name)
            info.size = len(data)
            tar.addfile(info, io.BytesIO(data))
    raw = payload.getvalue()
    if compression == "zst":
        compressed, member = zstd_compress(raw), b"data.tar.zst"
    else:
        compressed, member = gzip.compress(raw), b"data.tar.gz"
    members = [(b"debian-binary", b"2.0\n"), (member, compressed)]
    with path.open("wb") as output:
        output.write(b"!<arch>\n")
        for name, data in members:
            header = (name.ljust(16) + b"0".ljust(12) + b"0".ljust(6) + b"0".ljust(6)
                      + b"100644".ljust(8) + str(len(data)).encode().ljust(10) + b"`\n")
            output.write(header + data + (b"\n" if len(data) % 2 else b""))


class SiteLedgerDesktopCandidateTest(unittest.TestCase):
    def test_expected_junit_cases_are_present_and_successful(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            cases = "".join(f'<testcase classname="{classname}" name="{name}"/>'
                            for classname, name in sorted(EXPECTED_TESTS))
            (root / "TEST-desktop.xml").write_text(
                f'<testsuite tests="{len(EXPECTED_TESTS)}" failures="0" errors="0" skipped="0">'
                + cases + "</testsuite>", encoding="utf-8")
            self.assertEqual(validate_test_reports(root),
                             {"reports": 1, "tests": len(EXPECTED_TESTS)})

    def test_missing_test_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "TEST-desktop.xml").write_text(
                '<testsuite tests="0" failures="0" errors="0" skipped="0"/>', encoding="utf-8")
            with self.assertRaises(CandidateValidationError):
                validate_test_reports(root)

    def test_windows_and_linux_bundles_contain_runtime_fonts_and_icons(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for platform in ("windows", "ubuntu"):
                with self.subTest(platform=platform):
                    archive = root / f"candidate-{platform}"
                    write_archive(archive, platform, bundle_files(platform))
                    summary = validate_bundle(archive, platform)
                    self.assertTrue(summary["runtime_jars"])
                    self.assertEqual(len(summary["resources"]), len(REQUIRED_RESOURCES))

    def test_missing_bundled_jre_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            files = bundle_files("ubuntu")
            del files["lib/runtime/bin/java"]
            del files["lib/runtime/lib/modules"]
            archive = root / "candidate.tar.gz"
            write_archive(archive, "ubuntu", files)
            with self.assertRaises(CandidateValidationError):
                validate_bundle(archive, "ubuntu")

    @unittest.skipUnless(ctypes.util.find_library("zstd"), "libzstd is not available")
    def test_zstd_deb_payload_is_decoded(self):
        with tempfile.TemporaryDirectory() as directory:
            deb = Path(directory) / "Site-Ledger-Desktop-linux-x64.deb"
            write_deb(deb, bundle_files("ubuntu"), compression="zst")
            summary = validate_installer(deb, "ubuntu")
            self.assertEqual(summary["format"], "deb")
            self.assertTrue(summary["bundled_jre"]["modules"].endswith("modules"))


if __name__ == "__main__":
    unittest.main()
