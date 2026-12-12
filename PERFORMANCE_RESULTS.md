# JMeter Performance Results

This file summarizes two local JMeter runs. The latest run sustained 100 concurrent virtual users; the earlier 6,000-user run used a ramp of about 100 user starts per second and did not sustain 100 active users.

## Sustained 100 concurrent users

The latest run started on December 12, 2026, at about 10:11 AM Eastern Time. It used a dedicated looping JMeter plan and ran for 60 seconds after a 20-second startup delay.

### Inputs

| Input | Value |
| --- | --- |
| JMeter image/version | `alpine/jmeter:5.6.3` |
| Target host / port | `app:8080` |
| Concurrent virtual users (`JMETER_THREADS`) | `100` |
| Ramp-up (`JMETER_RAMP_SECONDS`) | `1` second |
| Test duration (`JMETER_DURATION_SECONDS`) | `60` seconds |
| Requests per workflow | `7` |
| Pacing timer (`JMETER_THINK_TIME_MS`) | `200` ms before each request |
| Startup delay | `20` seconds |

The timer keeps the 100 virtual users active while pacing the write-heavy workflow. Each workflow creates a technician and work order, assigns the technician, starts and completes work, searches by technician, and reads history.

### Results

| Measurement | Result |
| --- | ---: |
| HTTP samples | 28,053 |
| Successful / failed samples | 28,053 / 0 |
| HTTP status codes | 8,065 responses with `201`; 19,988 with `200` |
| Active JMeter threads | 100 during both 30-second summary intervals; peak 100 |
| Samples recording at least 100 active threads | 27,830 of 28,053 (99.2%) |
| HTTP throughput | About 470.1 requests/second |
| Fully completed workflows, including history read | 3,988 (about 66.5/second) |
| Request response time | 10.2 ms average; 23 ms p90; 31 ms p95; 41 ms p99; 289 ms maximum |

The test sustained 100 active virtual users for the measured minute. The one-second ramp accounts for the small number of samples recorded below 100 active threads. Throughput reflects the configured 200 ms pacing delay and is not a maximum-capacity measurement. The duration ended during some in-progress workflows: technician creation had 65 more samples than work-order creation, and history had 12 fewer samples than the other middle steps. These partial final iterations had no HTTP errors, but may leave technician-only records. Results are from a single local run and are not a production capacity guarantee.

## Earlier 6,000-user ramp test

The December 11, 2026 run started 6,000 one-iteration virtual users over a 60-second ramp. It completed 42,000 HTTP requests with no errors and throughput of about 700.5 requests/second. It briefly peaked at 117 active threads, but only 371 samples (0.9%) recorded 100 or more active threads, concentrated in two one-second buckets. That run demonstrated about 100 user arrivals per second, not sustained concurrency.

## Result files

100-user concurrent scenario:

- JTL samples: `performance/results/workorder-api-100-concurrent.jtl`
- JMeter log: `performance/results/jmeter-100-concurrent.log`
- HTML dashboard: `performance/results/html-100-concurrent/index.html`
- Dashboard statistics: `performance/results/html-100-concurrent/statistics.json`

Earlier ramp scenario:

- JTL samples: `performance/results/workorder-api.jtl`
- JMeter log: `performance/results/jmeter.log`
- HTML dashboard: `performance/results/html/index.html`
