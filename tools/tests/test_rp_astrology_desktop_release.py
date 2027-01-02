import hashlib
from pathlib import Path
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from rp_astrology_desktop_release import (  # noqa: E402
    ReleaseStagingError,
    stage_release,
)


class DesktopReleaseStagingTest(unittest.TestCase):
    def make_inputs(self, root):
        inputs = {}
        for key, suffix, payload in (
            ("windows_installer", ".msi", b"msi-payload"),
            ("windows_bundle", ".zip", b"zip-payload"),
            ("linux_installer", ".deb", b"deb-payload"),
            ("linux_bundle", ".tar.gz", b"tar-payload"),
        ):
            directory = root / key
            directory.mkdir()
            (directory / f"candidate{suffix}").write_bytes(payload)
            inputs[key] = directory
        return inputs

    def test_exact_versioned_assets_and_checksums_are_staged(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            inputs = self.make_inputs(root)
            output = root / "release"
            metadata = stage_release(
                inputs["windows_installer"], inputs["windows_bundle"],
                inputs["linux_installer"], inputs["linux_bundle"], output, "0.8.27",
            )
            names = [
                "RP-Astrology-Desktop-0.8.27-windows-x64.msi",
                "RP-Astrology-Desktop-0.8.27-windows-x64.zip",
                "RP-Astrology-Desktop-0.8.27-linux-x64.deb",
                "RP-Astrology-Desktop-0.8.27-linux-x64.tar.gz",
            ]
            self.assertEqual([item["name"] for item in metadata], names)
            self.assertEqual({path.name for path in output.iterdir()},
                             set(names) | {"SHA256SUMS.txt"})
            sums = (output / "SHA256SUMS.txt").read_text(encoding="utf-8").splitlines()
            self.assertEqual(len(sums), 4)
            for line, item in zip(sums, metadata):
                digest, name = line.split("  ", 1)
                self.assertEqual(name, item["name"])
                self.assertEqual(digest, hashlib.sha256((output / name).read_bytes()).hexdigest())

    def test_missing_or_ambiguous_package_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            inputs = self.make_inputs(root)
            (inputs["linux_bundle"] / "candidate.tar.gz").unlink()
            with self.assertRaises(ReleaseStagingError):
                stage_release(
                    inputs["windows_installer"], inputs["windows_bundle"],
                    inputs["linux_installer"], inputs["linux_bundle"],
                    root / "release", "0.8.27",
                )
            (inputs["linux_bundle"] / "one.tar.gz").write_bytes(b"one")
            (inputs["linux_bundle"] / "two.tar.gz").write_bytes(b"two")
            with self.assertRaises(ReleaseStagingError):
                stage_release(
                    inputs["windows_installer"], inputs["windows_bundle"],
                    inputs["linux_installer"], inputs["linux_bundle"],
                    root / "release", "0.8.27",
                )

    def test_nonempty_output_and_invalid_version_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            inputs = self.make_inputs(root)
            output = root / "release"
            output.mkdir()
            (output / "old.zip").write_bytes(b"old")
            with self.assertRaises(ReleaseStagingError):
                stage_release(
                    inputs["windows_installer"], inputs["windows_bundle"],
                    inputs["linux_installer"], inputs["linux_bundle"], output, "0.8.27",
                )
            with self.assertRaises(ReleaseStagingError):
                stage_release(
                    inputs["windows_installer"], inputs["windows_bundle"],
                    inputs["linux_installer"], inputs["linux_bundle"],
                    root / "other", "../0.8.27",
                )


if __name__ == "__main__":
    unittest.main()
