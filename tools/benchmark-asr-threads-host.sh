#!/usr/bin/env bash
# Research-only: production model/logic, synthetic speech, Linux x86-64.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
default_threads=3
candidate_threads=${1:-1}
if [[ $# -gt 1 || ! $candidate_threads =~ ^[12]$ || $(uname -s) != Linux || $(uname -m) != x86_64 ]]; then
    echo "Usage on Linux x86-64: $0 [1|2]" >&2; exit 2
fi
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
android_jar="${sdk%/}/platforms/android-35/android.jar"
if [[ -z $sdk || ! -r $android_jar ]]; then
    echo "Set ANDROID_HOME to an Android SDK with platform 35 installed." >&2; exit 2
fi
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
javac=${JAVA_HOME:+$JAVA_HOME/bin/}javac
for tool in "$java" "$javac" ffmpeg curl unzip tar sha256sum; do command -v "$tool" >/dev/null; done
python3 tools/fetch.py
python3 tools/fetch.py --host-text-tests
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

base=https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.20
name=sherpa-onnx-v1.12.20-linux-x64-jni
curl -fsSL --proto '=https' --retry 2 "$base/$name.tar.bz2" -o "$work/jni.tar.bz2"
printf '%s  %s\n' c3527aa70c704ac042d4c9ffbce6406208ed3ffddbd598bda4f5b91eadfd92c9 "$work/jni.tar.bz2" | sha256sum -c -
tar -xjf "$work/jni.tar.bz2" -C "$work"
curl -fsSL --proto '=https' --retry 2 https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.2.21/kotlin-stdlib-2.2.21.jar -o "$work/kotlin.jar"
printf '%s  %s\n' 6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd "$work/kotlin.jar" | sha256sum -c -
unzip -p vendor/sherpa.aar classes.jar > "$work/sherpa.jar"
mkdir "$work/classes"
phrase=(
    'The library will open earlier on Monday and close at five in the afternoon.'
    'Our team meeting is after lunch in the second floor conference room.'
    'Please remember the spare umbrella if the weather gets worse this afternoon.'
    'The local train has moved to platform number four for this journey.'
)
voices=(kal slt rms awb)
fixtures=()
for i in 0 1 2 3; do
    file="$work/$i.pcm"
    ffmpeg -y -loglevel error -f lavfi -i "flite=voice=${voices[i]}:text=${phrase[i]}" \
        -af apad -t 8 -ar 16000 -ac 1 -f f32le "$file"
    fixtures+=("$file")
done
cp="$android_jar:$PWD/.local-build/ort.jar:$work/sherpa.jar:$work/kotlin.jar"
"$javac" --release 17 -encoding UTF-8 -cp "$cp" -d "$work/classes" \
    detector/src/main/java/org/saath/detector/*.java tests/SpeechThreadsBenchmark.java
"$java" -version
lib="$work/$name/lib"
reference=
for threads in "$default_threads" "$candidate_threads" "$candidate_threads" "$default_threads"; do
    LD_LIBRARY_PATH="$lib" "$java" -Xms256m -Xmx600m "-Djava.library.path=$lib" \
        -cp "$work/classes:$cp" org.saath.detector.SpeechThreadsBenchmark \
        "$threads" "$PWD/detector/src/main/assets" "${fixtures[@]}" | tee "$work/result"
    parity=$(sed -n 's/^.* parity=\([a-f0-9]\{64\}\)$/\1/p' "$work/result")
    if [[ -z $parity || ( -n $reference && $reference != "$parity" ) ]]; then
        echo "Output parity failed; do not promote the candidate." >&2; exit 1
    fi
    reference=$parity
done
echo "Exact result parity passed on these synthetic clips; do not extrapolate to phones or real calls."
