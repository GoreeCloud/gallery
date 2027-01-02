"""Evidence export must not turn a skipped or failed emulator test into a pass."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().with_name("walk.sh")
MOCK = r"""#!/usr/bin/env python3
import os, sys
args = sys.argv[1:]
with open(os.environ["CALLS"], "a") as f:
    f.write(" ".join(args) + "\n")
if args == ["shell", "getprop", "ro.hardware"]:
    print(os.environ.get("HARDWARE", "ranchu"))
elif args == ["shell", "getprop", "ro.build.version.sdk"]:
    print("30")
elif args[:3] == ["shell", "am", "instrument"]:
    print(os.environ.get("JUNIT", "OK (1 test)"))
elif args == ["shell", "run-as", "com.goreecloud.gallery", "ls", "-1", "files/shots"]:
    print("finished-walk\nproof.png\ncovered-after.txt\n../other\nprivate.txt")
    if os.environ.get("FAILURE_EVIDENCE"): print("missing.png\nmissing.xml")
elif args[:4] == ["exec-out", "run-as", "com.goreecloud.gallery", "cat"]:
    name = args[4]
    if name == "files/shots/finished-walk":
        print(os.environ.get("MARKER", "The test reached its end"))
    elif name == "files/shots/proof.png":
        print("synthetic image")
    elif name == "files/shots/covered-after.txt":
        print("30")
    elif name in ("files/shots/missing.png", "files/shots/missing.xml"):
        print("failure evidence")
    else:
        sys.exit(1)
elif args and args[0] == "pull":
    sys.exit(1)
"""

class WalkEvidence(unittest.TestCase):
    def run_walk(self, **changes):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            adb = root / "adb"
            adb.write_text(MOCK)
            adb.chmod(0o755)
            (root / "app-debug.apk").touch()
            (root / "app-debug-androidTest.apk").touch()
            env = dict(os.environ, PATH=f"{tmp}:{os.environ['PATH']}", CALLS=str(root / "calls"))
            env.update(changes)
            result = subprocess.run(["bash", str(SCRIPT), tmp, "WalkTest#walk"], cwd=tmp, env=env,
                                    capture_output=True, text=True, timeout=15)
            calls = (root / "calls").read_text()
            files = {p.name for p in (root / "screens").glob("*")}
            return result, calls, files

    def test_android_11_private_evidence_and_marker(self):
        result, calls, files = self.run_walk()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("PASSED  WalkTest#walk", result.stdout)
        self.assertIn("run-as com.goreecloud.gallery cat files/shots/finished-walk", calls)
        self.assertNotIn("\npull ", calls)
        self.assertNotIn("cat files/shots/../", calls)
        self.assertNotIn("cat files/shots/private.txt", calls)
        self.assertEqual({"proof.png", "covered-after.txt"}, files)

    def test_marker_alone_cannot_pass_a_failed_test(self):
        result, _, _ = self.run_walk(JUNIT="FAILURES!!!")
        self.assertNotEqual(0, result.returncode)

    def test_junit_alone_cannot_pass_a_wrong_marker(self):
        result, _, _ = self.run_walk(MARKER="invented")
        self.assertNotEqual(0, result.returncode)

    def test_failure_evidence_is_named_for_the_test(self):
        result, _, files = self.run_walk(JUNIT="FAILURES!!!", FAILURE_EVIDENCE="1")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("missing-walk.png", files)
        self.assertIn("missing-walk.xml", files)
        self.assertNotIn("missing.png", files)
        self.assertNotIn("missing.xml", files)

    def test_physical_device_is_not_touched(self):
        result, calls, _ = self.run_walk(HARDWARE="qcom")
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("shell getprop ro.hardware\n", calls)

if __name__ == "__main__":
    unittest.main()
