#!/bin/sh

# Remove the previous dashboard so JMeter can generate a fresh one for this run.
set -eu
rm -rf /results/html
: > /results/jmeter.log

exec jmeter \
  -n \
  -f \
  -t /tests/workorder-api.jmx \
  -l /results/workorder-api.jtl \
  -j /results/jmeter.log \
  -e \
  -o /results/html \
  "-JtargetHost=${JMETER_TARGET_HOST:-app}" \
  "-JtargetPort=${JMETER_TARGET_PORT:-8080}" \
  "-Jthreads=${JMETER_THREADS:-6000}" \
  "-JrampSeconds=${JMETER_RAMP_SECONDS:-60}" \
  "-Jiterations=${JMETER_ITERATIONS:-1}" \
  "-JstartupDelaySeconds=${JMETER_STARTUP_DELAY_SECONDS:-20}"
