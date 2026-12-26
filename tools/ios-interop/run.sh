#!/bin/sh
# Checks data exchange with the iOS app, using the iOS app's own code. Needs macOS with Xcode's Swift and JDK 21.
#
#   tools/ios-interop/run.sh <path to a checkout of tinylevers/Kitbag>
#
# 1. Writes the fixtures the Android tests read (core/src/test/resources/ios and app/src/test/resources/ios).
# 2. Runs the Android tests, which write what Android exports into build/ios-interop/from-android.
# 3. Restores and reads those files with the iOS code.
set -eu

ios=${1:?usage: tools/ios-interop/run.sh <path to the Kitbag iOS checkout>}
ios=$(cd "$ios" && pwd)
root=$(cd "$(dirname "$0")/../.." && pwd)
work="$root/build/ios-interop"
from_android="$work/from-android"

rm -rf "$work"
mkdir -p "$work/source" "$from_android"

# BackupManager.swift imports the core as a module; here they are compiled together.
sed -e 's/^import KitbagCore$//' -e 's/UserDefaults\.standard/memoryDefaults/g' "$ios/App/Backup/BackupManager.swift" >"$work/source/BackupManager.swift"
swiftc -o "$work/interop" "$ios"/Sources/KitbagCore/*.swift "$work/source/BackupManager.swift" \
  "$root/tools/ios-interop/stubs.swift" "$root/tools/ios-interop/main.swift"

# The iOS code reads and writes its settings in memory (stubs.swift), not in this Mac's preferences.
interop() { INTEROP_WORK="$work" "$work/interop" "$@"; }

interop make "$work/fixtures"
mkdir -p "$root/core/src/test/resources/ios" "$root/app/src/test/resources/ios"
cp "$work/fixtures/term.json" "$work/fixtures/deadlines.json" "$work/fixtures/deadlines.ics" \
  "$work/fixtures/classes.ics" "$root/core/src/test/resources/ios/"
cp "$work/fixtures/backup.kitbag" "$root/app/src/test/resources/ios/"

(cd "$root" && KITBAG_INTEROP_OUT="$from_android" ./gradlew --rerun-tasks :core:test :app:testDebugUnitTest -q)

interop check "$from_android/round-trip.kitbag" "$work/fixtures/backup.kitbag"
interop read "$from_android/made-on-android.kitbag"
interop term "$from_android/term.json"
interop deadlines "$from_android/deadlines.json"
