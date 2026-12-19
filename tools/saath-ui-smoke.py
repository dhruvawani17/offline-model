#!/usr/bin/env python3
"""Smoke-test the standard Saath UI on a dedicated unlocked English test device."""
import argparse
import re
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--audio-page", default="Recent",
                        help="The device's expected visible system document picker label")
    parser.add_argument("--message-only", action="store_true")
    args = parser.parse_args()
    package = "org.saath.app"
    dump_path = f"/data/local/tmp/saath-ui-{uuid.uuid4().hex}.xml"

    def adb(*command):
        return subprocess.run(
            ["adb", "-s", args.serial, *command], capture_output=True,
            text=True, check=True, timeout=25,
        ).stdout

    def assert_mic_denied():
        state = adb("shell", "dumpsys", "package", package)
        if not re.search(r"android\.permission\.RECORD_AUDIO: granted=false\b", state):
            raise AssertionError("Standard Saath must have microphone permission denied")

    def nodes():
        try:
            result = adb("shell", "uiautomator", "dump", dump_path)
            if "ERROR:" in result:
                return []
            rows = list(ET.fromstring(adb("shell", "cat", dump_path)).iter("node"))
            if any("permissioncontroller" in n.get("package", "").lower() for n in rows):
                raise AssertionError("Unexpected permission dialog")
            return rows
        finally:
            adb("shell", "rm", "-f", dump_path)

    def find(test, marker):
        for _ in range(7):
            for n in nodes():
                if test(n):
                    return n
            time.sleep(.3)
        raise AssertionError(f"Visible UI marker not found: {marker}")

    def label(text, *, clickable=False, external=False):
        def matches(node):
            values = (node.get("text", "").split("\n", 1)[0], node.get("content-desc", ""))
            return (text in values and (external or node.get("package") == package)
                    and (not clickable or node.get("clickable") == node.get("enabled") == "true"))
        return find(matches, text)

    def tap(node):
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if not match:
            raise AssertionError("Missing touch bounds")
        x0, y0, x1, y1 = map(int, match.groups())
        if x1 <= x0 or y1 <= y0:
            raise AssertionError("Empty touch bounds")
        adb("shell", "input", "tap", str((x0 + x1) // 2), str((y0 + y1) // 2))

    def scroll_to(test, marker):
        for _ in range(7):
            rows = nodes()
            for node in rows:
                if node.get("package") == package and test(node):
                    return node
            scroll = next((n for n in rows if n.get("package") == package and
                           n.get("class") == "android.widget.ScrollView"), None)
            match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                                 scroll.get("bounds", "") if scroll is not None else "")
            if not match:
                break
            x0, y0, x1, y1 = map(int, match.groups())
            x = str((x0 + x1) // 2)
            adb("shell", "input", "swipe", x, str((y0 + 4*y1)//5), x, str((3*y0 + 2*y1)//5), "400")
        raise AssertionError("Could not find UI marker after scrolling: " + marker)

    def scroll_to_action(title):
        return scroll_to(lambda n: n.get("text", "").split("\n", 1)[0] == title
                         and n.get("clickable") == n.get("enabled") == "true", title)

    def launch_checker():
        adb("shell", "am", "force-stop", package)
        adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
            "-c", "android.intent.category.LAUNCHER", "-p", package)
        label("Check while you talk")

    assert_mic_denied()
    launch_checker()
    tap(scroll_to(lambda n: n.get("class") == "android.widget.EditText", "message editor"))
    adb("shell", "input", "text", "The%smeeting%sis%stomorrow")
    if re.search(r"(?:mInputShown|mIsInputViewShown)=true\b",
                 adb("shell", "dumpsys", "input_method")):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
    tap(scroll_to_action("Check message"))
    label("Check result")
    scroll_to(lambda n: n.get("text") == "What was checked", "coverage notes")
    assert_mic_denied()
    launch_checker()
    tap(scroll_to_action("Try a practice check"))
    label("Practice check")
    tap(scroll_to_action("Open my payment app myself"))
    label("Practice result")
    scroll_to(lambda n: n.get("text") == "That’s the safer choice", "safe choice guidance")
    assert_mic_denied()
    launch_checker()
    tap(scroll_to_action("Protection settings"))
    label("Protection settings")
    scroll_to(lambda n: n.get("text") == "Caller ID screening", "caller screening status")
    scroll_to(lambda n: n.get("text") == "Call speech", "call speech status")
    assert_mic_denied()
    launch_checker()
    tap(scroll_to_action("Start speakerphone check"))
    label("Check a speakerphone call?")
    tap(label("Cancel", clickable=True))
    assert_mic_denied()
    if not args.message_only:
        launch_checker()
        tap(scroll_to_action("Check a voice note or audio file"))
        label(args.audio_page, external=True)
        assert_mic_denied()
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        label("Check while you talk")
    print("Saath launcher and non-microphone checker smoke passed.")


if __name__ == "__main__":
    main()
