"""Check the packaged Android native runtime without requiring a device."""

from zipfile import ZipFile


# ELF e_ident class and e_machine. Both Android ABIs use little-endian objects.
PHONE_ABIS = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40)}
ORT_LIBS = {"libonnxruntime.so", "libonnxruntime4j_jni.so"}
SHERPA_JNI = "libsherpa-onnx-jni.so"


def _libraries(archive, prefix, abi):
    base = f"{prefix}/{abi}/"
    result = set()
    for member in archive.infolist():
        if not member.filename.startswith(base):
            continue
        name = member.filename[len(base):]
        if "/" in name or not name.endswith(".so"):
            continue
        if name in result:
            raise ValueError(f"Duplicate native library: {member.filename}")
        result.add(name)
    return result


def _check_elf(archive, entry, abi):
    with archive.open(entry) as binary:
        head = binary.read(64)
    elf_class, machine = PHONE_ABIS[abi]
    minimum_size = 52 if elf_class == 1 else 64
    if (len(head) < minimum_size
            or head[:4] != b"\x7fELF"
            or tuple(head[4:7]) != (elf_class, 1, 1)
            or int.from_bytes(head[16:18], "little") != 3  # ET_DYN
            or int.from_bytes(head[18:20], "little") != machine):
        raise ValueError(f"Invalid native library for {abi}: {entry}")


def verify_phone_abis(apk_path, sherpa_aar_path, *, only_abi=None):
    """Validate the universal APK or an exact, deliberately selected phone ABI."""
    if only_abi is not None and only_abi not in PHONE_ABIS:
        raise ValueError(f"Unsupported phone ABI: {only_abi}")
    abis = tuple(PHONE_ABIS) if only_abi is None else (only_abi,)
    with ZipFile(apk_path) as apk, ZipFile(sherpa_aar_path) as sherpa:
        if only_abi is not None:
            actual = {parts[1] for name in apk.namelist()
                      if len(parts := name.split("/")) == 3
                      and parts[0] == "lib" and parts[2].endswith(".so")}
            if actual != {only_abi}:
                names = ", ".join(sorted(actual)) or "none"
                raise ValueError(f"APK must contain only {only_abi}; found native ABIs: {names}")
        for abi in abis:
            vendor = _libraries(sherpa, "jni", abi)
            if SHERPA_JNI not in vendor:
                raise ValueError(f"Sherpa AAR is missing {abi}/{SHERPA_JNI}")
            required = vendor | ORT_LIBS
            packaged = _libraries(apk, "lib", abi)
            if missing := required - packaged:
                names = ", ".join(sorted(missing))
                raise ValueError(f"APK is missing {abi} native libraries: {names}")
            for name in sorted(packaged):
                _check_elf(apk, f"lib/{abi}/{name}", abi)
    return abis


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("sherpa_aar")
    parser.add_argument("--only-abi", choices=PHONE_ABIS)
    args = parser.parse_args()
    try:
        abis = verify_phone_abis(args.apk, args.sherpa_aar, only_abi=args.only_abi)
    except ValueError as error:
        parser.error(str(error))
    print("Verified native runtime libraries for " + ", ".join(abis))
