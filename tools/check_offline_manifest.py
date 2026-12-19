"""Verify the standard APK's compiled manifest, decoded by apkanalyzer."""
import re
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


# All other components should stay internal to the installed standard app.
PUBLIC_COMPONENTS = {
    ("activity", APP_ID + ".PhoneActivity"),
    ("activity", APP_ID + ".MainActivity"),
    *(("service", APP_ID + name) for name in SYSTEM_BINDINGS),
}
COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}


def component_name(name):
    if name.startswith("."):
        return APP_ID + name
    if name and "." not in name:
        return APP_ID + "." + name
    return name


def check_component_exports(manifest, app):
    sdk = manifest.find("uses-sdk")
    target = sdk.get(ANDROID + "targetSdkVersion", "") if sdk is not None else ""
    for node in app:
        if node.tag not in COMPONENTS:
            continue
        name = component_name(node.get(ANDROID + "name", ""))
        exported = node.get(ANDROID + "exported")
        if not name or exported not in {None, "true", "false"}:
            raise ValueError(f"Invalid component name or export flag: {name!r}")
        if name == APP_ID + ".CallActivity" and exported != "false":
            raise ValueError("CallActivity must remain explicitly private")
        if exported is None:
            # Activity/service/receiver/alias defaults depend on intent filters.
            # Provider defaults are private only once targetSdkVersion is 17+.
            if node.tag == "provider":
                if not target.isdecimal() or int(target) < 17:
                    raise ValueError(f"Provider must declare exported explicitly: {name}")
            elif node.find("intent-filter") is not None:
                raise ValueError(f"Filtered component must declare exported explicitly: {name}")
        elif exported == "true" and (node.tag, name) not in PUBLIC_COMPONENTS:
            raise ValueError(f"Unexpected exported {node.tag}: {name}")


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
    if app.get(ANDROID + "fullBackupContent") != "false":
        raise ValueError("Application must disable fullBackupContent")
    transfer = app.get(ANDROID + "dataExtractionRules", "")
    if transfer != "@xml/saath_data_extraction_rules" and not re.fullmatch(
        r"@(?:ref/)?0x[0-9a-fA-F]{8}", transfer
    ):
        raise ValueError("Application must reference Android dataExtractionRules")
    check_component_exports(manifest, app)
    services = {
        component_name(node.get(ANDROID + "name", "")): node for node in app.findall("service")
    }
    for name, permission in SYSTEM_BINDINGS.items():
        service = services.get(APP_ID + name)
        if service is None or service.get(ANDROID + "permission") != permission:
            raise ValueError(f"{name} must require {permission}")


BACKUP_DOMAINS = {
    "root", "file", "database", "sharedpref", "external",
    "device_root", "device_file", "device_database", "device_sharedpref",
}


def check_backup_rules(xml):
    rules = ET.fromstring(xml)
    if rules.tag != "data-extraction-rules" or [e.tag for e in rules] != [
        "cloud-backup", "device-transfer"
    ]:
        raise ValueError("Expected cloud backup and device transfer exclusions")
    expected = {("exclude", domain, ".") for domain in BACKUP_DOMAINS}
    for section in rules:
        entries = {(e.tag, e.get("domain"), e.get("path")) for e in section}
        if len(section) != len(expected) or entries != expected:
            raise ValueError(f"Incomplete or unexpected {section.tag} data exclusions")


def main():
    backup_rules = sys.argv[1:] == ["--backup-rules"]
    if len(sys.argv) > 1 and not backup_rules:
        print("Usage: check_offline_manifest.py [--backup-rules]", file=sys.stderr)
        return 2
    try:
        (check_backup_rules if backup_rules else check_manifest)(sys.stdin.buffer.read())
    except (ET.ParseError, ValueError) as error:
        print(f"Offline APK manifest check failed: {error}", file=sys.stderr)
        return 1
    print("Standard APK backup and device transfer exclusions verified" if backup_rules
          else "Standard APK manifest passed the offline permission, privacy, component exposure, and binding checks")
    return 0


if __name__ == "__main__":
    sys.exit(main())
