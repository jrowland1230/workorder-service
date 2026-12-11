# JMeter Performance Results

This document summarizes the latest available JMeter run for the Work Order Service. The test ran on December 10, 2026; the HTML dashboard was regenerated from its JTL results on December 11, 2026. Regenerating the dashboard did not rerun the load test.

## Test inputs

| Input | Value |
| --- | --- |
| JMeter image/version | `alpine/jmeter:5.6.3` |
| Target host | `app` (Compose service) |
| Target port | `8080` |
| Virtual users (`JMETER_THREADS`) | `6000` |
| Ramp-up (`JMETER_RAMP_SECONDS`) | `60` seconds |
| Iterations per user (`JMETER_ITERATIONS`) | `1` |
| Startup delay (`JMETER_STARTUP_DELAY_SECONDS`) | `20` seconds |
| Requests per user journey | `7` |

The nominal ramp starts about 100 virtual users per second over one minute. Each user creates a technician and work order, assigns the technician, starts and completes the work, searches completed work by technician, and reads the work-order history. The startup delay occurs before load begins and is not included in the measured request window.

## Results

| Measurement | Result |
| --- | ---: |
| Total HTTP samples | 42,000 |
| Samples per workflow request | 6,000 each |
| Successful samples | 42,000 (100%) |
| Failed samples | 0 (0%) |
| HTTP status codes | 12,000 responses with `201`; 30,000 with `200` |
| Measured request window | About 60 seconds |
| HTTP throughput | About 700.7 requests/second |
| Completed work-order workflows | About 100/second during the ramp |
| Request response time | 1.4 ms average; 4 ms p90; 4 ms p95; 6 ms p99; 127 ms maximum |
| Full workflow duration | 10.3 ms average; 15 ms p95; 249 ms maximum |

All seven workflow steps completed without an HTTP error. The request response times are recorded with millisecond precision, so values near 0–1 ms are indicative rather than precise. These figures describe one local Docker Compose run and are not a production capacity guarantee; they depend on the machine, database, and environment used for the run.

## Result files

- JTL samples: `performance/results/workorder-api.jtl`
- JMeter log: `performance/results/jmeter.log`
- HTML dashboard: `performance/results/html/index.html`
- Dashboard statistics: `performance/results/html/statistics.json`
