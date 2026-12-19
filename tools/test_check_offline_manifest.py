"""Run with python3 -m unittest discover -s tools -p test_check_offline_manifest.py."""
import unittest

from check_offline_manifest import check_manifest


BASE = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"
  package="org.saath.app">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <uses-permission android:name="android.permission.CALL_PHONE"/>
  <uses-permission android:name="org.saath.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>
  <application android:allowBackup="false" android:usesCleartextTraffic="false"
    android:fullBackupContent="false" android:dataExtractionRules="@xml/saath_data_extraction_rules">
    <activity android:name="PhoneActivity" android:exported="true"/>
    <activity android:name=".MainActivity" android:exported="true"/>
    <activity android:name="org.saath.app.CallActivity" android:exported="false"/>
    <service android:name="org.saath.app.PhoneService" android:exported="true"
      android:permission="android.permission.BIND_INCALL_SERVICE"/>
    <service android:name=".ScreenService" android:exported="true"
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

    def test_call_activity_must_be_explicitly_private(self):
        for attr in ('android:exported="true"', ''):
            with self.subTest(attr=attr):
                xml = BASE.replace('android:name="org.saath.app.CallActivity" android:exported="false"',
                                   f'android:name="org.saath.app.CallActivity" {attr}')
                with self.assertRaisesRegex(ValueError, "CallActivity"):
                    check_manifest(xml)

    def test_unexpected_exports(self):
        for kind in ("activity", "activity-alias", "service", "receiver", "provider"):
            with self.subTest(kind=kind):
                node = f'<{kind} android:name=".Unexpected" android:exported="true"/>'
                with self.assertRaisesRegex(ValueError, f"exported {kind}"):
                    check_manifest(BASE.replace("</application>", node + "</application>"))

    def test_expected_private_defaults(self):
        nodes = '<service android:name=".Internal"/><provider android:name=".PrivateProvider"/>'
        check_manifest(BASE.replace("</application>", nodes + "</application>"))

    def test_provider_without_export_at_legacy_target(self):
        xml = BASE.replace('targetSdkVersion="35"', 'targetSdkVersion="16"')
        xml = xml.replace("</application>", '<provider android:name=".Legacy"/></application>')
        with self.assertRaisesRegex(ValueError, "Provider must declare"):
            check_manifest(xml)

    def test_implicit_intent_filter_exports(self):
        node = '<receiver android:name=".Implicit"><intent-filter/></receiver>'
        with self.assertRaisesRegex(ValueError, "Filtered component"):
            check_manifest(BASE.replace("</application>", node + "</application>"))
