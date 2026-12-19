"""Host source guards for the Saath Talk privacy manifest."""
import unittest
from pathlib import Path
from xml.etree import ElementTree

MAIN = Path(__file__).resolve().parents[1] / "talk" / "src" / "main"
A = "{http://schemas.android.com/apk/res/android}"
DOMAINS = {
    "root", "file", "database", "sharedpref", "external",
    "device_root", "device_file", "device_database", "device_sharedpref",
}


class TalkPrivacyTest(unittest.TestCase):
    def test_backup_and_migration_exclude_app_data(self):
        root = ElementTree.parse(MAIN / "AndroidManifest.xml").getroot()
        app = root.find("application")
        self.assertIsNotNone(app)
        self.assertEqual(app.get(A + "allowBackup"), "false")
        self.assertEqual(app.get(A + "fullBackupContent"), "false")
        self.assertEqual(app.get(A + "dataExtractionRules"), "@xml/saath_talk_data_extraction_rules")
        rules = ElementTree.parse(MAIN / "res/xml/saath_talk_data_extraction_rules.xml").getroot()
        self.assertEqual(rules.tag, "data-extraction-rules")
        self.assertEqual([entry.tag for entry in rules], ["cloud-backup", "device-transfer"])
        for section in rules:
            self.assertEqual(len(section), len(DOMAINS))
            self.assertEqual(
                {(entry.tag, entry.get("domain"), entry.get("path")) for entry in section},
                {("exclude", domain, ".") for domain in DOMAINS},
            )

    def test_declared_permissions_and_export_surface_are_minimal(self):
        root = ElementTree.parse(MAIN / "AndroidManifest.xml").getroot()
        app = root.find("application")
        self.assertIsNotNone(app)
        self.assertEqual(app.get(A + "usesCleartextTraffic"), "false")
        self.assertEqual(
            {e.get(A + "name") for e in root.findall("uses-permission")},
            {"android.permission.INTERNET", "android.permission.RECORD_AUDIO",
             "android.permission.MODIFY_AUDIO_SETTINGS"},
        )
        components = [e for e in app if e.tag in {"activity", "activity-alias", "service", "receiver", "provider"}]
        self.assertEqual(len(components), 1)
        self.assertEqual((components[0].tag, components[0].get(A + "name"),
                          components[0].get(A + "exported")), ("activity", ".Talk", "true"))
        self.assertEqual(
            [e.get(A + "name") for e in components[0].findall("intent-filter/action")],
            ["android.intent.action.MAIN"],
        )


if __name__ == "__main__":
    unittest.main()
