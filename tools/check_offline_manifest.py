"""Verify the standard APK's compiled manifest, decoded by apkanalyzer."""
import sys
import xml.etree.ElementTree as ET


ANDROID = "{http://schemas.android.com/apk/res/android}"
APP_ID = "org.saath.app"
ALLOWED = {
    "android.permission.RECORD_AUDIO",
    "android.permission.CALL_PHONE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.USE_FULL_SCREEN_INTENT",
    APP_ID + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
SYSTEM_BINDINGS = {
    ".PhoneService": "android.permission.BIND_INCALL_SERVICE",
    ".ScreenService": "android.permission.BIND_SCREENING_SERVICE",
}


def check_manifest(xml):
    manifest = ET.fromstring(xml)
    if manifest.tag != "manifest" or manifest.get("package") != APP_ID:
        raise ValueError(f"Expected the standard {APP_ID} application")
    if ANDROID + "sharedUserId" in manifest.attrib:
        raise ValueError("The standard app must not share another app's UID")
    for node in manifest:
        # Android supports permission declarations limited to newer SDK levels.
        if node.tag == "uses-permission" or node.tag.startswith("uses-permission-sdk-"):
            name = node.get(ANDROID + "name")
            if name not in ALLOWED:
                raise ValueError(f"Unexpected requested permission: {name!r}")
    app = manifest.find("application")
    if app is None:
        raise ValueError("Missing application manifest")
    for key in ("allowBackup", "usesCleartextTraffic"):
        if app.get(ANDROID + key) != "false":
            raise ValueError(f"Application must set {key}=false")
    services = {
        node.get(ANDROID + "name", "").removeprefix(APP_ID + ".")
        .removeprefix("."): node for node in app.findall("service")
    }
    for name, permission in SYSTEM_BINDINGS.items():
        service = services.get(name[1:])
        if service is None or service.get(ANDROID + "permission") != permission:
            raise ValueError(f"{name} must require {permission}")


def main():
    try:
        check_manifest(sys.stdin.buffer.read())
    except (ET.ParseError, ValueError) as error:
        print(f"Offline APK manifest check failed: {error}", file=sys.stderr)
        return 1
    print("Standard APK manifest passed the offline permission and binding checks")
    return 0


if __name__ == "__main__":
    sys.exit(main())
