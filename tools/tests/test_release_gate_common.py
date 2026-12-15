import importlib.util
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
TOOLS = ROOT / "tools"
sys.path.insert(0, str(TOOLS))


def load(name):
    spec = importlib.util.spec_from_file_location(name, TOOLS / (name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


common = load("release_gate_common")
gate = load("check_version_gate")


def git(cwd, *args):
    result = subprocess.run(["git", *args], cwd=str(cwd), capture_output=True, text=True)
    if result.returncode != 0:
        raise AssertionError("git " + " ".join(args) + ": " + result.stderr)


class ReleaseGateCommonTests(unittest.TestCase):
    def test_application_id_by_flavor(self):
        self.assertEqual(common.expected_application_id("legacy"), "io.github.kelebao.colorosclockseconds")
        self.assertEqual(common.expected_application_id("modern"), "io.github.kelebao.colorosclockseconds.modern")

    def test_apk_version_suffix_by_flavor_and_build_type(self):
        self.assertEqual(common.expected_apk_version_name("1.7.96", "legacy", "release"), "1.7.96")
        self.assertEqual(common.expected_apk_version_name("1.7.96", "legacy", "debug"), "1.7.96-test.clockprobe")
        self.assertEqual(common.expected_apk_version_name("1.7.96", "modern", "release"), "1.7.96-api102")
        self.assertEqual(common.expected_apk_version_name("1.7.96", "modern", "debug"), "1.7.96-api102-test.clockprobe")

    def test_compare_versions(self):
        self.assertGreater(common.compare_versions("1.7.96", "1.7.91"), 0)
        self.assertGreater(common.compare_versions("1.10.0", "1.9.9"), 0)
        self.assertEqual(common.compare_versions("1.7", "1.7.0"), 0)

    def test_read_gradle_version(self):
        text = 'defaultConfig { versionCode = 790\n versionName = "1.7.96" }'
        self.assertEqual(gate.read_gradle_version(text), ("790", "1.7.96"))

    def test_baseline_from_release_tag(self):
        with tempfile.TemporaryDirectory() as tmp:
            repo = Path(tmp)
            gradle = repo / "app" / "build.gradle.kts"
            gradle.parent.mkdir(parents=True)
            gradle.write_text('versionCode = 10\nversionName = "1.0.0"\n', encoding="utf-8")
            git(repo, "init", "-q")
            git(repo, "config", "user.email", "test@example.com")
            git(repo, "config", "user.name", "Test")
            git(repo, "add", "app/build.gradle.kts")
            git(repo, "commit", "-qm", "v1.0.0")
            git(repo, "tag", "v1.0.0")
            gradle.write_text('versionCode = 11\nversionName = "1.0.1"\n', encoding="utf-8")
            git(repo, "add", "app/build.gradle.kts")
            git(repo, "commit", "-qm", "next")
            baseline = gate.select_baseline("11", "1.0.1", root=repo)
            self.assertEqual(baseline["tag"], "v1.0.0")
            self.assertEqual(baseline["version_code"], "10")
            with self.assertRaises(SystemExit):
                gate.select_baseline("10", "1.0.0", root=repo)

    def test_explicit_baseline_override(self):
        baseline = gate.select_baseline("790", "1.7.96", root=ROOT,
                                        baseline_vc="779", baseline_vn="1.7.91")
        self.assertEqual(baseline["source"], "explicit")
        self.assertEqual(baseline["version_code"], "779")


if __name__ == "__main__":
    unittest.main(verbosity=2)
