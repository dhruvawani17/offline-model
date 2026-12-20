"""Host guardrails for Android caller privacy; not a substitute for device tests."""
from pathlib import Path
import unittest


APP = Path(__file__).resolve().parents[1] / "app/src/main/java/org/saath/app"


class PhonePrivacyTest(unittest.TestCase):
    def test_posted_call_payload_stays_generic(self):
        source = (APP / "PhoneService.java").read_text()
        refresh = source.split("void refresh(){", 1)[1]
        self.assertIn('.setContentTitle(ringing?"Incoming call":"Call in progress")', refresh)
        self.assertIn('.setContentText("Open Saath for caller details")', refresh)
        for personal_content in ("ScreenService.number(", "detail(c)", ".setStyle("):
            self.assertNotIn(personal_content, refresh)
        self.assertIn(".setContentIntent(show)", refresh)
        self.assertIn("n.setFullScreenIntent(show,true)", refresh)

    def test_message_editor_uses_platform_api_only_on_android_11_or_newer(self):
        source = (APP / "MainActivity.java").read_text()
        self.assertRegex(source, r'if\(Build\.VERSION\.SDK_INT>=Build\.VERSION_CODES\.R\)\s*input\.setImportantForContentCapture')
        self.assertIn("WindowManager.LayoutParams.FLAG_SECURE", source)

    def test_phone_views_are_secure_and_dial_input_is_not_saved(self):
        source = (APP / "PhoneActivity.java").read_text()
        self.assertIn("number.setSaveEnabled(false)", source)
        self.assertIn("number.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO)", source)
        self.assertRegex(source, r'if\(Build\.VERSION\.SDK_INT>=Build\.VERSION_CODES\.R\)\s+number\.setImportantForContentCapture')
        self.assertIn("IME_FLAG_NO_PERSONALIZED_LEARNING", source)
        self.assertIn("WindowManager.LayoutParams.FLAG_SECURE", source)
        self.assertIn("extends PhonePage", source)
        self.assertIn("extends PhonePage", (APP / "CallActivity.java").read_text())


if __name__ == "__main__":
    unittest.main()
