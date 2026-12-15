import hashlib
import importlib.util
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parent.parent.parent
sys.path.insert(0, str(ROOT / "tools"))
spec = importlib.util.spec_from_file_location("create_release", ROOT / "tools" / "create_release.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

ASSET = "io.github.kelebao.colorosclockseconds_1.6.32.apk"


class CreateReleaseTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        self.apk = self.dir / "arbitrary-local-name.apk"
        self.apk.write_bytes(b"apk-bytes-for-idempotency")
        self.body = self.dir / "body.md"
        self.body.write_text("release body", encoding="utf-8")
        self.identity = {
            "package": mod.LEGACY_APPLICATION_ID,
            "versionCode": "612",
            "versionName": "1.6.32",
        }
        self.digest = "sha256:" + hashlib.sha256(self.apk.read_bytes()).hexdigest()

    def tearDown(self):
        self.tmp.cleanup()

    def test_tag_accepts_pure_dotted_version(self):
        self.assertTrue(mod.TAG_RE.match("612-1.6.32"))
        self.assertTrue(mod.TAG_RE.match("790-1.7.96"))

    def test_tag_rejects_descriptive_suffix(self):
        self.assertIsNone(mod.TAG_RE.match("555-1.3.91-audit-fixes"))
        self.assertIsNone(mod.TAG_RE.match("612-v1.6.32"))
        self.assertIsNone(mod.TAG_RE.match("612-1.6.x"))

    def test_asset_name_is_module_repo_rule(self):
        self.assertEqual(mod.asset_name_for("1.6.32"), ASSET)

    def test_payload_is_not_draft_and_title_is_pure_version(self):
        payload = mod.build_payload("612-1.6.32", "1.6.32", "body")
        self.assertEqual(payload["tag_name"], "612-1.6.32")
        self.assertEqual(payload["name"], "1.6.32")
        self.assertFalse(payload["draft"])
        self.assertFalse(payload["prerelease"])

    def test_require_legacy_release_identity_rejects_modern(self):
        identity = dict(self.identity)
        identity["package"] = mod.LEGACY_APPLICATION_ID + ".modern"
        with self.assertRaises(SystemExit):
            mod.require_legacy_release_identity(identity, "612", "1.6.32")

    def test_publish_creates_release_and_uploads_canonical_asset_name(self):
        calls = []

        def fake(method, url, headers, payload=None, data=None, content_type=None, allow_404=False):
            calls.append((method, url, payload))
            if method == "GET" and "/releases/tags/" in url:
                return None
            if method == "POST" and url.endswith("/releases"):
                return {"id": 7, "draft": False, "upload_url": "https://uploads.github.com/releases/7/assets{?name,label}"}
            if method == "GET" and url.endswith("/assets"):
                return []
            if method == "POST" and "?name=" in url:
                self.assertIn(urllib_quote(ASSET), url)
                return {"name": ASSET, "size": len(data)}
            raise AssertionError("unexpected call " + method + " " + url)

        with patch.dict(os.environ, {"GITHUB_TOKEN": "test-token"}):
            with patch.object(mod, "api_request", side_effect=fake):
                mod.publish("612-1.6.32", self.apk, self.body, self.identity)
        self.assertIn(("POST", mod.API + "/releases", mod.build_payload("612-1.6.32", "1.6.32", "release body")), calls)
        self.assertTrue(any(m == "PATCH" for m, _u, _p in calls) is False)

    def test_publish_patches_existing_release_and_skips_matching_asset(self):
        calls = []

        def fake(method, url, headers, payload=None, data=None, content_type=None, allow_404=False):
            calls.append((method, url, payload))
            if method == "GET" and "/releases/tags/" in url:
                return {"id": 9, "draft": True}
            if method == "PATCH" and url.endswith("/releases/9"):
                return {"id": 9, "draft": False, "upload_url": "https://uploads.github.com/releases/9/assets{?name,label}"}
            if method == "GET" and url.endswith("/assets"):
                return [{"name": ASSET, "size": len(self.apk.read_bytes()), "digest": self.digest}]
            raise AssertionError("unexpected upload: " + method + " " + url)

        with patch.dict(os.environ, {"GITHUB_TOKEN": "test-token"}):
            with patch.object(mod, "api_request", side_effect=fake):
                mod.publish("612-1.6.32", self.apk, self.body, self.identity)
        self.assertEqual(calls[1][0], "PATCH")
        self.assertFalse(any(m == "POST" and "/releases" in u for m, u, _p in calls))

    def test_publish_rejects_conflicting_asset_without_deleting_it(self):
        def fake(method, url, headers, payload=None, data=None, content_type=None, allow_404=False):
            if method == "GET" and "/releases/tags/" in url:
                return {"id": 11, "draft": False, "upload_url": "https://uploads.github.com/releases/11/assets{?name,label}"}
            if method == "PATCH" and url.endswith("/releases/11"):
                return {"id": 11, "draft": False, "upload_url": "https://uploads.github.com/releases/11/assets{?name,label}"}
            if method == "GET" and url.endswith("/assets"):
                return [{"name": ASSET, "size": 1, "digest": "sha256:deadbeef"}]
            raise AssertionError("unexpected call " + method + " " + url)

        with patch.dict(os.environ, {"GITHUB_TOKEN": "test-token"}):
            with patch.object(mod, "api_request", side_effect=fake):
                with self.assertRaises(SystemExit):
                    mod.publish("612-1.6.32", self.apk, self.body, self.identity)

    def test_verify_inputs_with_fake_local_tools(self):
        tools_dir = self.dir / "fake-tools"
        tools_dir.mkdir()
        aapt = tools_dir / "aapt2.bat"
        signer = tools_dir / "apksigner.bat"
        aapt.write_text(
            '@echo off\n'
            "echo package: name='io.github.kelebao.colorosclockseconds' versionCode='612' versionName='1.6.32'\n",
            encoding='utf-8')
        signer.write_text(
            '@echo off\n'
            'echo Verified\n'
            'echo Signer #1 certificate SHA-256 digest: '
            '2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e\n',
            encoding='utf-8')
        with patch.object(mod, "find_build_tools", return_value=(str(aapt), str(signer))):
            with patch.dict(os.environ, {"RELEASE_EXPECTED_SHA256": ""}):
                identity, certs = mod.verify_inputs("612-1.6.32", self.apk, self.body)
        self.assertEqual(identity, self.identity)
        self.assertIn("Verified", certs)


def urllib_quote(value):
    from urllib.parse import quote
    return quote(value, safe="")


if __name__ == "__main__":
    unittest.main(verbosity=2)
