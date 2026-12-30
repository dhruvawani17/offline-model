# Restore Saath on another laptop

Use Python 3.12, curl, JDK 17 and Android SDK platforms 35 and 36 with Build Tools 35.0.0. Configure ANDROID_HOME for this machine. Use a filesystem with hard link support. From the repository root run

```sh
python3 tools/restore_laptop.py --research
./gradlew :app:assembleDebug
```

Omit `--research` for the smaller Android setup. Research mode downloads multiple gigabytes from external publishers, including Hindi and Hinglish datasets. Review [source URLs](public.json) and upstream terms before using datasets. Checkpoints are for local development. Files that differ from the snapshot are left untouched and stop restoration. Use a fresh checkout. See [model details and attributions](../reports/roadmap/README.md).

For ML work recreate the Python environment using ml/requirements.txt on a compatible host. This is a partial working snapshot. It excludes personal keys, local recordings, generated binaries in build folders, host SDKs, virtual environments, derived caches, the complete v31 audio corpus and experimental full-precision variants. Regenerate the optional Dhwani INT4 candidate with ml/dhwani_compress.py after fetching the original. Historical experiments may require further data or host-specific tools.
