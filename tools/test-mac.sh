#!/bin/bash
# Run from project root on an Apple silicon Mac after the Gradle build.
set -eu
python3 tools/fetch.py --mac-tests
mkdir -p .local-build/tools .local-build/test
tar xf .local-build/mac.tar.bz2 -C .local-build/tools --strip-components=1
unzip -p vendor/sherpa.aar classes.jar > .local-build/sherpa.jar
KOTLIN=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21" -name 'kotlin-stdlib-2.2.21.jar' |head -1)
CP=".local-build/test:.local-build/sherpa.jar:.local-build/ort.jar:$ANDROID_HOME/platforms/android-35/android.jar:$KOTLIN"
javac -cp "$CP" -d .local-build/test detector/src/main/java/org/saath/detector/*.java research/org/saath/detector/*.java tests/*.java
engine_test() {
    java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" "org.saath.detector.$1" detector/src/main/assets "${@:2}"
}
engine_test EngineTest .local-build/speech/en.pcm
engine_test AudioTest .local-build/speech/*.pcm
