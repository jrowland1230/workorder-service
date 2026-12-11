# Work Order Service Startup Guide

## Summary

This project is a Java 21 and Spring Boot 4.2.0 REST API for creating, assigning, tracking, searching, and reviewing work orders. It uses PostgreSQL 16, and Flyway applies the versioned database migrations when the application starts. Docker Compose runs the API, database, and Jaeger locally; JMeter is an optional performance-test profile.

Authentication and authorization are not implemented. The current security configuration permits API requests, so run this setup for local development only.

## Prerequisites

- Docker Desktop with Docker Compose
- A clone of this repository, opened in a terminal at the repository root

## Start the application

Build the application image and start the API, PostgreSQL, and Jaeger:

```bash
docker compose up --build -d
```

Check that the services are running and follow application logs:

```bash
docker compose ps
docker compose logs -f app
```

The API waits for PostgreSQL to become healthy. Flyway applies pending migrations at application startup. Local defaults are database `appdb`, username `app`, and password `secret`. PostgreSQL is published on host port `5433` and listens on container port `5432`; the API is on host port `8080`.

| Resource | Local address |
| --- | --- |
| API health | <http://localhost:8080/actuator/health> |
| Swagger UI | <http://localhost:8080/swagger-ui/index.html> |
| OpenAPI document | <http://localhost:8080/v3/api-docs> |
| Jaeger UI | <http://localhost:16686> |
| PostgreSQL from host tools | `localhost:5433` |

To override database credentials, set `DB_URL`, `DB_USER`, and `DB_PASSWORD` in the environment or a local `.env` file. Do not use the development defaults outside local development.

## Jaeger tracing

Jaeger starts with the normal Compose command. Trace export is enabled by default, the API sends OTLP/HTTP traces to `http://jaeger:4318/v1/traces` inside the Compose network, and local sampling defaults to `1.0`. Open <http://localhost:16686>, select the work-order service, then find traces.

To change the sampling probability, for example to sample 10% of traces:

```bash
TRACING_SAMPLING_PROBABILITY=0.1 docker compose up -d
```

To disable API trace export:

```bash
OTEL_TRACES_EXPORT_ENABLED=false docker compose up -d
```

Jaeger remains part of the Compose stack in both cases; disabling export stops the API from sending traces to it.

## JMeter performance test

Run the optional performance profile:

```bash
docker compose --profile performance run --rm jmeter
```

If required services are not running, Compose starts the JMeter service's dependencies. By default, the plan runs 6,000 one-iteration virtual users over a 60-second ramp after a 20-second startup delay. Each user sends seven API requests, for 42,000 total requests. This is a substantial local load. A run creates records that remain in PostgreSQL.

Override the load, for example, to run 100 virtual users over a 20-second ramp:

```bash
JMETER_THREADS=100 \
JMETER_RAMP_SECONDS=20 \
JMETER_ITERATIONS=1 \
docker compose --profile performance run --rm jmeter
```

The runner writes fresh results and regenerates the HTML dashboard each time:

- JMeter report: `performance/results/html/index.html`
- Sample data: `performance/results/workorder-api.jtl`
- JMeter log: `performance/results/jmeter.log`

Open the HTML report directly from the project root on macOS with:

```bash
open performance/results/html/index.html
```

See [PERFORMANCE_RESULTS.md](PERFORMANCE_RESULTS.md) for a summary of the latest recorded run.

## Stop or reset

Stop the containers and keep the database volume:

```bash
docker compose down
```

To delete the local database and all records, remove the database volume too:

```bash
docker compose down -v
```

The next start creates an empty database and Flyway applies all migrations and seed data again.
