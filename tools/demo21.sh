#!/bin/bash
set -eu
source tools/test-env.sh
javac -cp "$CP" -d .local-build/test "$D"/*.java research/HostDemo.java
java -ea -cp "$CP" -Djava.library.path="$PWD/.local-build/tools/lib" org.saath.detector.HostDemo .local-build/ml/v21/assets .local-build/speech/en.pcm
