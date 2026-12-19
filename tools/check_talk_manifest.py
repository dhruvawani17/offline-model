"""Check Saath Talk's declared LAN and microphone surface in the built APK."""
import sys
import xml.etree.ElementTree as ET


ANDROID = "{http://schemas.android.com/apk/res/android}"
APP = "org.saath.talk"
LAUNCHER = APP + ".Talk"
REQUIRED_PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.RECORD_AUDIO",
    "android.permission.MODIFY_AUDIO_SETTINGS",
}
ALLOWED_PERMISSIONS = REQUIRED_PERMISSIONS | {APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}


def qualified_name(name):
    if name.startswith("."):
        return APP + name
    return APP + "." + name if name and "." not in name else name


def check_talk_manifest(xml):
    manifest = ET.fromstring(xml)
    if manifest.tag != "manifest" or manifest.get("package") != APP:
        raise ValueError(f"Expected the separate {APP} APK")
    if ANDROID + "sharedUserId" in manifest.attrib:
        raise ValueError("Saath Talk cannot share another app's UID")
    requested = {
        item.get(ANDROID + "name") for item in manifest
        if item.tag == "uses-permission" or item.tag.startswith("uses-permission-sdk-")
    }
    if unexpected := requested - ALLOWED_PERMISSIONS:
        raise ValueError(f"Unexpected Talk permission(s): {', '.join(sorted(map(str, unexpected)))}")
    # All supported SDKs require these, not just devices matching a permission override.
    unconditional = {item.get(ANDROID + "name") for item in manifest.findall("uses-permission")
                     if ANDROID + "maxSdkVersion" not in item.attrib}
    if missing := REQUIRED_PERMISSIONS - unconditional:
        raise ValueError(f"Missing Talk permission(s): {', '.join(sorted(missing))}")
    app = manifest.find("application")
    if app is None:
        raise ValueError("Saath Talk has no application manifest")
    for key in ("allowBackup", "usesCleartextTraffic"):
        if app.get(ANDROID + key) != "false":
            raise ValueError(f"Saath Talk must declare {key}=false")

    saw_launcher = False
    for node in app:
        if node.tag not in COMPONENTS:
            continue
        name = qualified_name(node.get(ANDROID + "name", ""))
        flag = node.get(ANDROID + "exported")
        filters = node.findall("intent-filter")
        if name == LAUNCHER and node.tag == "activity":
            if saw_launcher or flag != "true" or len(filters) != 1:
                raise ValueError("Saath Talk must have exactly one exported launcher activity")
            actions = [x.get(ANDROID + "name") for x in filters[0].findall("action")]
            categories = [x.get(ANDROID + "name") for x in filters[0].findall("category")]
            if (actions != ["android.intent.action.MAIN"]
                    or categories != ["android.intent.category.LAUNCHER"]
                    or filters[0].find("data") is not None):
                raise ValueError("Saath Talk launcher must not accept other external intents")
            saw_launcher = True
        elif not name or (flag != "false" and (flag is not None or filters or node.tag == "provider")):
            raise ValueError(f"Unexpected Talk component exposure: {node.tag} {name}")
    if not saw_launcher:
        raise ValueError("Saath Talk launcher is missing")


def main():
    try:
        check_talk_manifest(sys.stdin.buffer.read())
    except (ET.ParseError, ValueError) as error:
        print(f"Talk manifest check failed: {error}", file=sys.stderr)
        return 1
    print("Talk APK permissions, privacy flags, and component surface verified")
    return 0


if __name__ == "__main__":
    sys.exit(main())
