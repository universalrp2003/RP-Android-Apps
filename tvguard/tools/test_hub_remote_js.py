"""Runs the browser remote's own tests (hub_remote_test.js) as part of the TV Guard tool tests.

The remote page is JavaScript inside an Android app: neither the Kotlin compiler nor the Android
unit tests execute it, so without this a typing mistake in it would reach the TV unnoticed.
"""
import os
import shutil
import subprocess
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent


class HubRemoteJavaScriptTest(unittest.TestCase):
    def test_remote_page_behaviour(self):
        node = shutil.which("node")
        if node is None:
            # A build server must not pass by having nothing to run the page with.
            if os.environ.get("CI"):
                self.fail("node is required to test the browser remote page")
            self.skipTest("node is not installed")
        result = subprocess.run(
            [node, str(HERE / "hub_remote_test.js")],
            capture_output=True, text=True, timeout=120, check=False,
        )
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertRegex(result.stdout, r"\b16 of 16 passed\b")


if __name__ == "__main__":
    unittest.main()
