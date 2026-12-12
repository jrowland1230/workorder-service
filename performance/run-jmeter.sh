#!/bin/sh

# Remove the previous dashboard so JMeter can generate a fresh one for this run.
set -eu
test_plan="/tests/${JMETER_TEST_PLAN:-workorder-api.jmx}"
results_file="/results/${JMETER_RESULTS_FILE:-workorder-api.jtl}"
log_file="/results/${JMETER_LOG_FILE:-jmeter.log}"
report_dir="/results/${JMETER_REPORT_DIR:-html}"
rm -rf "$report_dir"
: > "$log_file"

exec jmeter \
  -n \
  -f \
  -t "$test_plan" \
  -l "$results_file" \
  -j "$log_file" \
  -e \
  -o "$report_dir" \
  "-JtargetHost=${JMETER_TARGET_HOST:-app}" \
  "-JtargetPort=${JMETER_TARGET_PORT:-8080}" \
  "-Jthreads=${JMETER_THREADS:-6000}" \
  "-JrampSeconds=${JMETER_RAMP_SECONDS:-60}" \
  "-Jiterations=${JMETER_ITERATIONS:-1}" \
  "-JstartupDelaySeconds=${JMETER_STARTUP_DELAY_SECONDS:-20}" \
  "-JdurationSeconds=${JMETER_DURATION_SECONDS:-0}" \
  "-JthinkTimeMs=${JMETER_THINK_TIME_MS:-0}"
