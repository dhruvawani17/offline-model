"""Host source guards for the result transcript visibility boundary."""
import unittest
from pathlib import Path

SOURCE = (Path(__file__).resolve().parents[1] /
          "app/src/main/java/org/saath/app/MainActivity.java").read_text()


class TranscriptVisibilityTest(unittest.TestCase):
    def test_transcript_starts_collapsed_and_follows_the_toggle_in_focus_order(self):
        result = SOURCE.split("private void show(", 1)[1].split("private void addTranscriptControl", 1)[0]
        self.assertIn("addTranscriptControl(r.transcript)", result)
        self.assertNotIn("resultCard(r.transcript", result)
        panel = SOURCE.split("private void addTranscriptControl", 1)[1].split("protected void onPause", 1)[0]
        self.assertLess(panel.index('action("Show transcript"'), panel.index('preview=text(""'))
        self.assertIn("control.hide();", panel)

    def test_hide_clears_visible_text_and_resets_the_toggle(self):
        hide = SOURCE.split("void hide(){", 1)[1].split("TranscriptControl control=", 1)[0]
        self.assertIn('preview.setText("");', hide)
        self.assertIn("preview.setVisibility(View.GONE);", hide)
        self.assertIn('toggle.setText("Show transcript");', hide)

    def test_leaving_result_clears_activation_and_pausing_hides_preview(self):
        start = SOURCE.split("private void startPage", 1)[1].split("protected void onCreate", 1)[0]
        pause = SOURCE.split("protected void onPause", 1)[1].split("protected void onDestroy", 1)[0]
        self.assertIn("concealTranscript=null;", start)
        self.assertIn("if(concealTranscript!=null)concealTranscript.run();", pause)
        self.assertIn("if(recording)stop=true;", pause)


if __name__ == "__main__":
    unittest.main()
