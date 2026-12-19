"""Talk manifest tests; no device, call media or pairing operations."""
import unittest

from check_talk_manifest import check_talk_manifest


BASE = """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.saath.talk">
  <uses-permission android:name="android.permission.INTERNET"/>
  <uses-permission android:name="android.permission.RECORD_AUDIO"/>
  <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS"/>
  <application android:allowBackup="false" android:usesCleartextTraffic="false">
    <activity android:name=".Talk" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
      </intent-filter>
    </activity>
  </application>
</manifest>"""


class TalkManifestTest(unittest.TestCase):
    def test_talk_launcher_and_internal_components(self):
        for name in (".Talk", "org.saath.talk.Talk", "Talk"):
            with self.subTest(name=name):
                check_talk_manifest(BASE.replace('name=".Talk"', f'name="{name}"').replace(
                    "</application>", '<service android:name=".Helper"/><provider android:name=".Files" '
                    'android:exported="false"/></application>'))

    def test_standard_package_and_shared_uid_rejected(self):
        for source in (BASE.replace('package="org.saath.talk"', 'package="org.saath.app"'),
                       BASE.replace("<manifest ", '<manifest android:sharedUserId="bad" ')):
            with self.subTest(source=source):
                with self.assertRaises(ValueError):
                    check_talk_manifest(source)

    def test_rejects_extra_permission_and_sdk_specific_restriction(self):
        added = ('<uses-permission-sdk-23 android:name="android.permission.READ_CALL_LOG"/>')
        with self.assertRaisesRegex(ValueError, "READ_CALL_LOG"):
            check_talk_manifest(BASE.replace("<application", added + "<application"))
        with self.assertRaisesRegex(ValueError, "Missing Talk permission"):
            check_talk_manifest(BASE.replace('permission.RECORD_AUDIO"', 'permission.RECORD_AUDIO" android:maxSdkVersion="30"'))

    def test_requires_both_privacy_flags(self):
        for key in ("allowBackup", "usesCleartextTraffic"):
            with self.subTest(key=key):
                with self.assertRaisesRegex(ValueError, key):
                    check_talk_manifest(BASE.replace(f'{key}="false"', f'{key}="true"'))

    def test_rejects_external_component_or_ambiguous_defaults(self):
        for node in ('<service android:name=".Other" android:exported="true"/>',
                     '<receiver android:name=".Other"><intent-filter/></receiver>',
                     '<provider android:name=".Other"/>',
                     '<activity-alias android:name=".Other" android:exported="true"/>'):
            with self.subTest(node=node):
                with self.assertRaisesRegex(ValueError, "Unexpected"):
                    check_talk_manifest(BASE.replace("</application>", node + "</application>"))

    def test_rejects_extra_launcher_action(self):
        with self.assertRaisesRegex(ValueError, "external intents"):
            check_talk_manifest(BASE.replace("android.intent.action.MAIN", "android.intent.action.SEND"))

    def test_missing_launcher_fails(self):
        with self.assertRaisesRegex(ValueError, "launcher"):
            check_talk_manifest(BASE.replace('android:name=".Talk" android:exported="true"',
                                             'android:name=".Hidden" android:exported="false"'))
