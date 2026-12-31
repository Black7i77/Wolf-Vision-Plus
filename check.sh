#!/bin/bash
set -eu
cd "$(dirname "$0")"
mkdir -p build/check
V=app/src/main/java/com/wolfrivex/visionplus/live
javac -d build/check "$V"/{LivePixels,Shield,Coverage}.java tests/*.java
for test in LivePixelsTest ShieldTest CoverageTest;do java -ea -cp build/check com.wolfrivex.visionplus.live.$test; done
