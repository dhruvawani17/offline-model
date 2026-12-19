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


def verify_phone_abis(apk_path, sherpa_aar_path):
    """Fail closed if either ARM ABI is missing, incomplete, or mislabeled."""
    with ZipFile(apk_path) as apk, ZipFile(sherpa_aar_path) as sherpa:
        for abi in PHONE_ABIS:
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
    return tuple(PHONE_ABIS)
