"""Host checks protecting the offline practice and readiness boundaries."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/org/saath/app"


class PracticePrivacyTest(unittest.TestCase):
    def test_practice_uses_fixed_guidance_and_no_recording(self):
        source = (APP / "MainActivity.java").read_text()
        practice = source.split("private void practice(){", 1)[1].split(
            "private String callerScreeningStatus(){", 1)[0]
        self.assertIn("Fictional example only", practice)
        self.assertIn("not an AI accuracy test", practice)
        for side_effect in ("requestPermissions(", "readyAudio(", "analyze(", "runMessageCheck(",
                            "startActivity(", "getSharedPreferences(", "this::speakerphoneConsent"):
            self.assertNotIn(side_effect, practice)
        self.assertIn('action("Exit practice",false,this::home)', practice)

    def test_capabilities_distinguish_unavailable_permission_and_offline(self):
        source = (APP / "MainActivity.java").read_text()
        settings = source.split("private String callerScreeningStatus(){", 1)[1].split(
            "private void messageComposer(){", 1)[0]
        for wording in ("!roles.isRoleAvailable(", "roles.isRoleHeld(",
                        "not speech", "Manual speakerphone only", "No microphone needed"):
            self.assertIn(wording, settings)
        self.assertNotIn("requestPermissions(", settings)
        self.assertNotIn("createRequestRoleIntent(", settings)


if __name__ == "__main__":
    unittest.main()
