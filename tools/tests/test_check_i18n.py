import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
spec = importlib.util.spec_from_file_location("check_i18n", ROOT / "tools" / "check_i18n.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


def xml(entries):
    body = "\n".join('<string name="%s">%s</string>' % (k, v) for k, v in entries)
    return '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n%s\n</resources>\n' % body


class CheckI18nTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.res = self.root / "app" / "src" / "main" / "res"
        self.base = [("greet", "Hello %1$s"), ("plain", "Plain")]
        for locale in mod.EXPECTED_LOCALES:
            path = self.res / locale / "strings.xml"
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(xml(self.base), encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def write_locale(self, locale, entries):
        (self.res / locale / "strings.xml").write_text(xml(entries), encoding="utf-8")

    def test_placeholder_signature(self):
        self.assertEqual(mod.placeholder_signature("a %s %2$d 100%%"),
                         [("1", "s"), ("2", "d")])

    def test_clean_fixture_passes(self):
        ok, keys = mod.check_files(self.root)
        self.assertTrue(ok)
        self.assertEqual(len(keys), 2)

    def test_placeholder_mismatch_fails(self):
        self.write_locale("values-de", [("greet", "Hallo %2$s"), ("plain", "Plain")])
        self.assertFalse(mod.check_files(self.root)[0])

    def test_empty_translation_fails(self):
        self.write_locale("values-fr", [("greet", "Bonjour %1$s"), ("plain", "  ")])
        self.assertFalse(mod.check_files(self.root)[0])

    def test_key_count_mismatch_fails(self):
        self.write_locale("values-es", [("greet", "Hola %1$s")])
        self.assertFalse(mod.check_files(self.root)[0])


if __name__ == "__main__":
    unittest.main(verbosity=2)
