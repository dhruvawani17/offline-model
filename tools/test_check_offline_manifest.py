"""Run with python3 -m unittest discover -s tools -p test_check_offline_manifest.py."""
import unittest

from check_offline_manifest import check_manifest


BASE = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"
  package="org.saath.app">
  <uses-permission android:name="android.permission.CALL_PHONE"/>
  <uses-permission android:name="org.saath.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>
  <application android:allowBackup="false" android:usesCleartextTraffic="false"
    android:fullBackupContent="false" android:dataExtractionRules="@xml/saath_data_extraction_rules">
    <service android:name="org.saath.app.PhoneService"
      android:permission="android.permission.BIND_INCALL_SERVICE"/>
    <service android:name=".ScreenService"
      android:permission="android.permission.BIND_SCREENING_SERVICE"/>
  </application>
</manifest>"""


class OfflineManifestTest(unittest.TestCase):
    def test_current_manifest(self):
        check_manifest(BASE)

    def test_network_permission(self):
        for element in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
            with self.subTest(element=element):
                xml = BASE.replace("<application", f'<{element} android:name="android.permission.INTERNET"/><application')
                with self.assertRaisesRegex(ValueError, "INTERNET"):
                    check_manifest(xml)

    def test_rejects_nonstandard_package(self):
        for suffix in (".lab", ".system", ".talk", ".test"):
            with self.subTest(suffix=suffix):
                with self.assertRaisesRegex(ValueError, "standard"):
                    check_manifest(BASE.replace('package="org.saath.app"', f'package="org.saath.app{suffix}"'))

    def test_rejects_shared_uid(self):
        xml = BASE.replace("<manifest ", '<manifest android:sharedUserId="android.uid.system" ')
        with self.assertRaisesRegex(ValueError, "UID"):
            check_manifest(xml)

    def test_requires_explicit_privacy_controls(self):
        for attr in ("allowBackup", "usesCleartextTraffic", "fullBackupContent"):
            with self.subTest(attr=attr):
                with self.assertRaisesRegex(ValueError, attr):
                    check_manifest(BASE.replace(f'android:{attr}="false"', ""))

    def test_requires_data_extraction_rules(self):
        check_manifest(BASE.replace("@xml/saath_data_extraction_rules", "@ref/0x7f040000"))
        with self.assertRaisesRegex(ValueError, "dataExtractionRules"):
            check_manifest(BASE.replace('android:dataExtractionRules="@xml/saath_data_extraction_rules"', ""))
        with self.assertRaisesRegex(ValueError, "dataExtractionRules"):
            check_manifest(BASE.replace("@xml/saath_data_extraction_rules", "false"))

    def test_requires_system_only_bindings(self):
        for binding in ("BIND_INCALL_SERVICE", "BIND_SCREENING_SERVICE"):
            with self.subTest(binding=binding):
                xml = BASE.replace(f'android:permission="android.permission.{binding}"', "")
                with self.assertRaisesRegex(ValueError, binding):
                    check_manifest(xml)
