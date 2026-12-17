#!/usr/bin/env bash
# Measure cold startup of Annapurna on a connected device or emulator.
#
# Usage:
#   scripts/measure-cold-start.sh [runs] [package]
#
# Defaults: 10 runs against the release applicationId.
# For a debug build pass the ".debug" applicationId:
#   scripts/measure-cold-start.sh 10 io.github.shashanks1011.annapurna.debug
#
# Each run force-stops the app, drops its compiled code back to the
# "verify" state (so the Baseline Profile has to do the work, like a
# fresh install), then times `am start -W`. TotalTime is the time until
# the first frame is drawn; compare the median across runs, not a
# single run. See docs/startup-measurement.md for background and for
# the Macrobenchmark setup that gives more reliable numbers.
set -euo pipefail

RUNS="${1:-10}"
PACKAGE="${2:-io.github.shashanks1011.annapurna}"
ACTIVITY="com.example.annapurna.MainActivity"

if ! command -v adb >/dev/null 2>&1; then
    echo "adb not found on PATH; install the Android SDK platform-tools." >&2
    exit 1
fi

if ! adb get-state >/dev/null 2>&1; then
    echo "No device or emulator connected (check 'adb devices')." >&2
    exit 1
fi

if ! adb shell pm path "$PACKAGE" >/dev/null 2>&1; then
    echo "Package $PACKAGE is not installed on the device." >&2
    echo "Install a release (or profileable) build first, e.g.:" >&2
    echo "  ./gradlew :app:installRelease" >&2
    exit 1
fi

echo "Cold-start measurement: $PACKAGE/$ACTIVITY, $RUNS runs"
echo "run  TotalTime(ms)  WaitTime(ms)"

total_times=()
for run in $(seq 1 "$RUNS"); do
    adb shell am force-stop "$PACKAGE"
    # Reset compiled code so each run starts from the same state a fresh
    # install would. This needs a profileable/debuggable build or root on
    # some devices; ignore failures and still measure the cold start.
    adb shell cmd package compile --reset "$PACKAGE" >/dev/null 2>&1 || true
    sleep 1
    output="$(adb shell am start -W -n "$PACKAGE/$ACTIVITY")"
    total="$(printf '%s\n' "$output" | awk -F': ' '/^TotalTime:/ {print $2}')"
    wait="$(printf '%s\n' "$output" | awk -F': ' '/^WaitTime:/ {print $2}')"
    if [ -z "$total" ]; then
        echo "Run $run failed to start the activity:" >&2
        printf '%s\n' "$output" >&2
        exit 1
    fi
    printf '%-4s %-14s %s\n' "$run" "$total" "${wait:-?}"
    total_times+=("$total")
done

printf '%s\n' "${total_times[@]}" | sort -n | awk '
    { values[NR] = $1; sum += $1 }
    END {
        median = (NR % 2) ? values[(NR + 1) / 2] \
                          : (values[NR / 2] + values[NR / 2 + 1]) / 2
        printf "TotalTime over %d runs: min %d ms, median %.1f ms, mean %.1f ms, max %d ms\n", \
            NR, values[1], median, sum / NR, values[NR]
    }'
