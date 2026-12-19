"""Offline installer regressions: python -m unittest discover -s pack/tools."""
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

SPEC = importlib.util.spec_from_file_location("installer", Path(__file__).parents[1] / "install.py")
installer = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(installer)


class InstallerTests(unittest.TestCase):
    def test_empty_resource_list(self):
        result = installer.update_options("resourcePacks:[]\ngamma:0.7\n", ["file/test"])
        self.assertEqual(json.loads(result.splitlines()[0].split(":", 1)[1]), ["file/test"])
        self.assertIn("gamma:0.7", result)

    def test_options_idempotent(self):
        first = installer.update_options('resourcePacks:["vanilla"]\n', ["file/test"])
        self.assertEqual(first, installer.update_options(first, ["file/test"]))

    def test_missing_resource_list(self):
        self.assertIn('resourcePacks:["file/test"]', installer.update_options("gamma:1\n", ["file/test"]))

    def test_custom_keybind_preserved(self):
        line = "key_key.ftbquests.gui.extended_info:key.keyboard.f6"
        self.assertIn(line, installer.update_options(line, []))

    def test_f1_conflict_removed(self):
        line = "key_key.ftbquests.gui.extended_info:key.keyboard.f1"
        self.assertIn("extended_info:key.keyboard.unknown", installer.update_options(line, []))

    def test_bad_download_preserves_existing_file(self):
        import io
        with tempfile.TemporaryDirectory() as tmp:
            dst = Path(tmp) / "mod.jar"
            dst.write_bytes(b"original")
            with patch.object(installer.urllib.request, "urlopen", return_value=io.BytesIO(b"bad")):
                with self.assertRaises(ValueError):
                    installer.download("https://example.invalid/test", str(dst), "0" * 128)
            self.assertEqual(dst.read_bytes(), b"original")
            self.assertFalse(Path(str(dst) + ".part").exists())

    def test_verify_creates_no_directories(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            pack = root / "pack"
            pack.mkdir()
            (pack / "mods.json").write_text('{"mods":[]}', encoding="utf-8")
            (pack / "extras.json").write_text('{"items":[{"type":"shaderpack","file":"missing.zip","sha512":"none"}]}', encoding="utf-8")
            mc = root / "mc"
            mc.mkdir()
            with patch.object(installer, "HERE", str(pack)), patch("sys.argv", ["install.py", "--verify", "--mc-dir", str(mc)]):
                with self.assertRaises(SystemExit):
                    installer.main()
            self.assertEqual(list(mc.iterdir()), [])

    def test_modified_jar_is_not_trusted_just_because_animation_is_fixed(self):
        import zipfile
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            pack = root / "pack"
            (pack / "patches").mkdir(parents=True)
            mc = root / "mc"
            (mc / "mods").mkdir(parents=True)
            with zipfile.ZipFile(mc / "mods/test.jar", "w") as jar:
                jar.writestr("animation.json", '"0"')
                jar.writestr("other.class", b"unexpected change")
            (pack / "mods.json").write_text(json.dumps({"mods": [{"id": "test", "file": "test.jar", "sha512": "original", "patched_sha512": "trusted"}]}), encoding="utf-8")
            (pack / "patches/animfix.json").write_text(json.dumps({"test.jar": {"animation.json": [['"-"', '"0"']]}}), encoding="utf-8")
            with patch.object(installer, "HERE", str(pack)), patch("sys.argv", ["install.py", "--verify", "--mc-dir", str(mc)]):
                with self.assertRaises(SystemExit) as result:
                    installer.main()
                self.assertEqual(result.exception.code, 1)


if __name__ == "__main__":
    unittest.main()
