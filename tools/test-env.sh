# Host environment for the Apple silicon JNI stand-alone tests.
if [ -f .local-build/env ]; then
  source .local-build/env
else
  : "${ANDROID_HOME:?Set ANDROID_HOME to Android SDK 35}"
  ASSETS="$PWD/detector/src/main/assets"
  D="$PWD/detector/src/main/java/org/saath/detector"
  KOTLIN=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21" -name 'kotlin-stdlib-2.2.21.jar' |head -1)
  CP=".local-build/test:.local-build/sherpa.jar:.local-build/ort.jar:$ANDROID_HOME/platforms/android-35/android.jar:$KOTLIN"
fi
