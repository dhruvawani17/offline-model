#!/usr/bin/env bash
# Run the engine and audio host harnesses on Apple silicon after the Android build.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
android_jar="${sdk%/}/platforms/android-35/android.jar"
[[ -r "$android_jar" ]] || { echo "Android SDK 35 not found. Set ANDROID_HOME to your SDK." >&2; exit 1; }
jbin=""
if [[ -n "${JAVA_HOME:-}" ]]; then jbin="${JAVA_HOME%/}/bin/"; fi
for tool in "${jbin}java" "${jbin}javac"; do
    command -v "$tool" >/dev/null || { echo "JDK 17+ is required; set JAVA_HOME." >&2; exit 1; }
done
kotlin_cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21"
[[ -d "$kotlin_cache" ]] || { echo "Kotlin dependency not cached. Assemble the project with Gradle first." >&2; exit 1; }
kotlin=$(find "$kotlin_cache" -name 'kotlin-stdlib-2.2.21.jar' -print -quit)
[[ -f "$kotlin" ]] || { echo "Kotlin stdlib JAR not found. Assemble the project with Gradle first." >&2; exit 1; }
[[ -s .local-build/speech/en.pcm ]] || { echo "Missing test-only 16 kHz mono float PCM fixture: .local-build/speech/en.pcm" >&2; exit 1; }

python3 tools/fetch.py --mac-tests
mkdir -p .local-build
work=$(mktemp -d "$PWD/.local-build/mac-host.XXXXXX")
trap 'find "$work" -depth -delete' EXIT
mkdir -p "$work/native" "$work/classes"
tar xf .local-build/mac.tar.bz2 -C "$work/native" --strip-components=1
unzip -p vendor/sherpa.aar classes.jar > "$work/sherpa.jar"
cp="$work/classes:$work/sherpa.jar:.local-build/ort.jar:$android_jar:$kotlin"
"${jbin}javac" -encoding UTF-8 -cp "$cp" -d "$work/classes" \
    detector/src/main/java/org/saath/detector/*.java tests/EngineTest.java tests/TextEngineTest.java tests/AudioTest.java
engine_test() {
    local harness=$1
    shift
    "${jbin}java" -ea -cp "$cp" -Djava.library.path="$work/native/lib" \
        "org.saath.detector.$harness" detector/src/main/assets "$@"
}
engine_test EngineTest .local-build/speech/en.pcm
engine_test AudioTest .local-build/speech/*.pcm
