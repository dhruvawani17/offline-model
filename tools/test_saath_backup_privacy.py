"""Check the standard APK source rules for cloud backup and device migration."""
import unittest
from pathlib import Path
from xml.etree import ElementTree
from check_offline_manifest import check_backup_rules

MAIN = Path(__file__).resolve().parents[1] / "app" / "src" / "main"
ANDROID = "{http://schemas.android.com/apk/res/android}"


class SaathBackupPrivacy(unittest.TestCase):
    def test_older_android_automatic_backup_disabled(self):
        app = ElementTree.parse(MAIN / "AndroidManifest.xml").find("application")
        self.assertIsNotNone(app)
        self.assertEqual(app.get(ANDROID + "allowBackup"), "false")
        self.assertEqual(app.get(ANDROID + "fullBackupContent"), "false")

    def test_newer_android_cloud_and_migration_exclude_all_domains(self):
        app = ElementTree.parse(MAIN / "AndroidManifest.xml").find("application")
        self.assertIsNotNone(app)
        self.assertEqual(app.get(ANDROID + "dataExtractionRules"), "@xml/saath_data_extraction_rules")
        xml = (MAIN / "res/xml/saath_data_extraction_rules.xml").read_bytes()
        check_backup_rules(xml)
        with self.assertRaisesRegex(ValueError, "device-transfer"):
            before, section = xml.split(b"<device-transfer>", 1)
            check_backup_rules(before + b"<device-transfer>" + section.replace(
                b'<exclude domain="sharedpref" path="."/>', b"", 1))


if __name__ == "__main__":
    unittest.main()
