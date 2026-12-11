








# Work Order Service

A Java REST API for maintenance and repair work. Operational users can create work orders, assign one or more technicians, move work through its lifecycle, search existing orders, and review an audit history. The service uses PostgreSQL, Flyway migrations, Spring Data JPA, and optimistic locking for concurrent updates.

## Technology and versions

| Technology or artifact | Version | How this project uses it |
| --- | --- | --- |
| Java | 21 | Java toolchain |
| Spring Boot | 4.2.0 | Application framework and dependency management |
| Gradle Wrapper | 9.0.0 | Build and test runner |
| Spring Boot starters | Managed by Spring Boot 4.2.0 | Web MVC, Data JPA, Flyway, Actuator, OpenTelemetry, Validation, Security, testing, and Testcontainers integration |
| Spring Dependency Management plugin | 1.1.6 | Applies Spring Boot dependency versions |
| PostgreSQL | 16 | Docker Compose database and Testcontainers integration database |
| Flyway PostgreSQL support | Managed by Spring Boot 4.2.0 | Versioned PostgreSQL schema and sample-data migrations |
| MapStruct | 1.6.3 | Entity and DTO mapper API and annotation processor |
| Springdoc OpenAPI UI | 3.2.1 | Swagger UI and generated OpenAPI document |
| Testcontainers BOM | 1.20.6 | PostgreSQL-backed integration tests |
| Apache JMeter | 5.6.3 | Optional Dockerized HTTP performance test plan |
| Jaeger all-in-one | 1.76.0 | Local OTLP trace receiver and trace UI |
| JUnit, AssertJ, Mockito | Versions managed by Spring Boot 4.2.0 | Unit and integration tests |
| JaCoCo Gradle plugin | Gradle-provided plugin; tool version not explicitly pinned | Line-coverage reports and thresholds |

Spring Boot manages the versions of the starters, JDBC driver, Flyway modules, and test libraries; their versions are not pinned individually in `build.gradle`.

## Start the application

Docker Compose starts the API, PostgreSQL, and Jaeger:

```bash
docker compose up --build -d
```

The API listens on port `8080`. PostgreSQL is available on host port `5433` and container port `5432`. Compose development defaults are database `appdb`, user `app`, and password `secret`. The application accepts `DB_URL`, `DB_USER`, and `DB_PASSWORD` overrides. Do not use the development credentials in a deployed environment.

Flyway applies pending migrations when the application starts. Hibernate validates the mapped schema (`spring.jpa.hibernate.ddl-auto=validate`) and does not create or update tables.

The JMeter runner is opt-in through the `performance` Compose profile; it does not run during a normal `docker compose up`.

| Service | Local URL |
| --- | --- |
| Swagger UI | [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html) |
| OpenAPI JSON | [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs) |
| Actuator health | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) |
| Actuator metrics | [http://localhost:8080/actuator/metrics](http://localhost:8080/actuator/metrics) |
| Jaeger UI | [http://localhost:16686](http://localhost:16686) |

`docker compose down` stops the containers while preserving the database volume. `docker compose down -v` deletes the local PostgreSQL volume; the next startup creates a fresh schema and reruns all Flyway migrations.

## Example AWS deployment architecture

This is a proposed production shape for the current Dockerized Spring Boot API. The repository currently provides a local Docker Compose setup; it does not provision these AWS resources.

```mermaid
flowchart LR
    User[Operational user or client] --> DNS[Amazon Route 53]
    DNS --> ALB[Application Load Balancer<br/>HTTPS]

    subgraph VPC[Amazon VPC]
        subgraph Public[Public subnets]
            ALB
        end
        subgraph PrivateApp[Private application subnets]
            ECS[Amazon ECS service<br/>AWS Fargate tasks<br/>Spring Boot REST API]
            ADOT[AWS Distro for OpenTelemetry<br/>collector sidecar]
        end
        subgraph PrivateDb[Private database subnets]
            RDS[(Amazon RDS for PostgreSQL<br/>Multi-AZ)]
        end
        ECS --> RDS
    end

    ECR[Amazon ECR<br/>container image] --> ECS
    ECS --> Secrets[AWS Secrets Manager<br/>DB credentials]
    ECS --> Logs[Amazon CloudWatch<br/>logs and metrics]
    ECS --> ADOT --> XRay[AWS X-Ray<br/>traces]
```

- **Route 53 and the load balancer** provide a DNS name and HTTPS entry point. The load balancer forwards API requests to healthy application tasks.
- **ECS on Fargate** runs the Spring Boot container in private subnets and can scale the task count. The container image is stored in **ECR**.
- **RDS for PostgreSQL** stores work orders, technicians, assignments, and audit history. Multi-AZ supports database availability; the database stays in private subnets and accepts connections from the application only.
- **Flyway** applies versioned schema migrations when the application starts. **Secrets Manager** supplies database credentials to the task rather than embedding them in the image.
- **CloudWatch** receives application logs and metrics. An **AWS Distro for OpenTelemetry** collector can receive OTLP traces from Spring Boot and export them to **X-Ray**.

Authentication and authorization are not implemented in this project yet. Add those controls and define task/network IAM permissions before treating this example as a deployable production design.

## Performance testing with JMeter

The `performance` profile runs a JMeter 5.6.3 CLI container against the API on the Compose network. Its plan performs a complete user flow for every iteration: create a unique technician, create a work order, assign the technician, start and complete the work, search by status and technician, then retrieve the audit history. HTTP response assertions are included. Every run writes fresh samples to `performance/results/workorder-api.jtl` and regenerates the HTML dashboard at `performance/results/html/index.html`.

Run the default profile after the stack starts, or let Compose start the dependencies for the JMeter run:

```bash
docker compose --profile performance run --rm jmeter
```

The default run starts 6,000 one-iteration virtual users over a 60-second ramp-up—an average arrival rate of 100 users per second for one minute—after a 20-second startup delay. Each user makes 7 HTTP requests, so the default plan issues 42,000 requests and creates technicians, work orders, assignments, and audit records in PostgreSQL. This is a substantial local load; make sure the machine and database have adequate resources before running it. Override the thread count, ramp-up, or iteration count from the shell:

```bash
JMETER_THREADS=6000 \
JMETER_RAMP_SECONDS=60 \
JMETER_ITERATIONS=1 \
docker compose --profile performance run --rm jmeter
```

The JMeter container waits 20 seconds after its dependencies start so the API can finish booting; override this with `JMETER_STARTUP_DELAY_SECONDS` if needed. Other supported overrides are `JMETER_TARGET_HOST` and `JMETER_TARGET_PORT` (defaults: `app` and `8080`). JMeter logs are written to `performance/results/jmeter.log`. The runner removes the previous HTML dashboard before each run, so the report cannot silently keep showing counts from an earlier run. Open `performance/results/html/index.html` only after JMeter exits successfully. Each iteration creates new records that remain in the database; use `docker compose down -v` to reset local data.

### Latest recorded run

The latest local run (December 10, 2026) used the default configuration: 6,000 one-iteration users ramped over 60 seconds. It completed all **42,000 HTTP requests** with **0 errors**. Each of the seven workflow requests ran 6,000 times. Create endpoints returned `201`; assignment, lifecycle, search, and history endpoints returned `200`.

| Measurement | Result |
| --- | ---: |
| Completed workflows | About 100 per second |
| HTTP request throughput | 700.7 requests per second |
| Per-request response time | 1.4 ms average; 4 ms p95; 6 ms p99; 127 ms maximum |
| End-to-end workflow duration | 10.3 ms average; 15 ms p95; 249 ms maximum |

These are measurements from one local run, not a production capacity guarantee. Response times are recorded at millisecond precision, so the very low per-request values should be treated as indicative rather than exact. The JTL and generated dashboard contain the detailed results.

## Project structure

The base package is `com.qts.orders`, arranged by layer:

- `controller` exposes REST endpoints and validates requests.
- `service` implements use cases, transactions, lifecycle rules, and observations.
- `repository` contains Spring Data JPA persistence and search queries.
- `entity` maps PostgreSQL tables; `dto` defines API request/response records.
- `mapper` contains MapStruct mappings between entities and DTOs.
- `config` contains security and application configuration.
- `exception` provides shared errors and the global REST exception handler.
- `enums` contains lifecycle and audit event values.

## Domain model

| Entity/table | Purpose |
| --- | --- |
| `technicians` | Technician UUID, name, email, active flag, and creation time. Email is unique case-insensitively. |
| `work_orders` | Work description, status, UUID, timestamps, and optimistic-lock version. |
| `work_order_assignments` | Many-to-many join between work orders and technicians; stores assignment time and actor. Composite key is `(work_order_id, technician_id)`. |
| `work_order_changes` | Append-only history of creation, assignment/removal, and status-change events. |

All IDs and foreign keys use UUIDs. Timestamps use PostgreSQL `TIMESTAMPTZ` and Java `Instant`. Work-order responses include assigned technicians and the current version. JPA entities are not exposed through the REST API.

### Relationship and lifecycle diagrams

One work order can have multiple technicians; one technician can be assigned to multiple work orders. The assignment table represents that many-to-many relationship. Each order also has multiple audit events.

```mermaid
erDiagram
    TECHNICIANS ||--o{ WORK_ORDER_ASSIGNMENTS : assigned_to
    WORK_ORDERS ||--o{ WORK_ORDER_ASSIGNMENTS : has
    WORK_ORDERS ||--o{ WORK_ORDER_CHANGES : records
    TECHNICIANS {
        uuid id PK
        string name
        string email UK
        boolean active
    }
    WORK_ORDERS {
        uuid id PK
        string title
        string description
        string status
        bigint version
    }
    WORK_ORDER_ASSIGNMENTS {
        uuid work_order_id PK, FK
        uuid technician_id PK, FK
        timestamptz assigned_at
        string assigned_by
    }
    WORK_ORDER_CHANGES {
        uuid id PK
        uuid work_order_id FK
        string action
        string old_value
        string new_value
        string actor
        timestamptz occurred_at
    }
```

New work orders start in `OPEN`. Assigning the first technician changes the order to `ASSIGNED`; additional technicians can be added at this stage. Removing the final technician before work starts returns the order to `OPEN`. Once work begins, assignments cannot be added or removed.

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> ASSIGNED: first technician assigned
    ASSIGNED --> OPEN: last technician removed before work
    ASSIGNED --> IN_PROGRESS: assigned technician starts work
    ASSIGNED --> CANCELLED: cancel
    IN_PROGRESS --> COMPLETED: complete
    IN_PROGRESS --> CANCELLED: cancel
```

Only an assigned technician can change the status. `COMPLETED` and `CANCELLED` are terminal statuses. Status transitions are enforced in the service layer.

### Assignments, audit, and concurrent changes

Assignment requests include a technician UUID and the work-order version the client last read. The composite primary key prevents duplicate assignment of the same technician to the same order. Only active technicians can receive new assignments.

Assignment, unassignment, and status-change requests include the expected `version`. The service rejects a stale version with HTTP `409 Conflict`; JPA `@Version` on `WorkOrder` detects a concurrent update that races with the service's read. Each successful mutation increments the version, including assignment changes. Clients should reload and retry after a conflict.

Service write methods are transactional. A work-order mutation and its corresponding `work_order_changes` audit event commit or roll back together. Read operations use read-only transactions. History is returned chronologically.

## REST API

Application routes are versioned under `/api/v1`. Swagger documents each controller operation, success response, and relevant error response.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/technicians` | Create a technician |
| `GET` | `/api/v1/technicians` | List active technicians |
| `GET` | `/api/v1/technicians/{technicianId}` | Get a technician by UUID |
| `POST` | `/api/v1/work-orders` | Create an `OPEN` work order |
| `GET` | `/api/v1/work-orders/{workOrderId}` | Get an order and its assigned technicians |
| `GET` | `/api/v1/work-orders` | Search by status, technician UUID, and/or text |
| `POST` | `/api/v1/work-orders/{workOrderId}/technicians` | Assign another technician |
| `DELETE` | `/api/v1/work-orders/{workOrderId}/technicians` | Remove a technician before work begins |
| `PATCH` | `/api/v1/work-orders/{workOrderId}/status` | Advance or cancel an order |
| `GET` | `/api/v1/work-orders/{workOrderId}/history` | Review the audit trail |

Search accepts optional `status`, `technicianId`, and `query` parameters. Status is case-insensitive (`in_progress` and `IN_PROGRESS` are equivalent). Text matches the title or description; missing or blank text disables the text filter.

Create a technician:

```http
POST /api/v1/technicians
Content-Type: application/json

{"name":"Morgan Tech","email":"morgan@example.test"}
```

Create a work order:

```http
POST /api/v1/work-orders
Content-Type: application/json

{"title":"Inspect pump","description":"Check pressure and bearings"}
```

Assign using the new order's UUID and version `0`:

```http
POST /api/v1/work-orders/{workOrderId}/technicians
Content-Type: application/json

{"technicianId":"{technicianUuid}","version":0}
```

Then update the status using the assigned technician and the latest returned version:

```http
PATCH /api/v1/work-orders/{workOrderId}/status
Content-Type: application/json

{"status":"IN_PROGRESS","technicianId":"{technicianUuid}","version":1}
```

Use the latest response version for subsequent updates, then call `GET /api/v1/work-orders/{workOrderId}/history` to review the recorded events.

Jakarta Validation checks request DTOs. `GlobalExceptionHandler` returns Problem Details for errors: `400` invalid input, `404` missing resources, `409` business or concurrency conflicts, and a generic `500` for unexpected failures.

## Flyway migrations and sample data

Migrations are stored in `src/main/resources/db/migration/` and execute in version order:

- `V202612081300__create_work_order_schema.sql` creates the tables, constraints, and indexes.
- `V202612091200__seed_work_order_test_data.sql` inserts 20 technicians (one inactive example), 10 work orders spanning all five statuses, 21 assignments, and 39 audit events.

Flyway records applied migrations in its schema history table and runs each version once per database. Subsequent application starts only apply pending migrations.

## Swagger, authentication, and authorization

Swagger UI is at `/swagger-ui/index.html`; the OpenAPI document is at `/v3/api-docs`. `SecurityConfig` explicitly permits the Swagger UI, OpenAPI document, and health endpoint paths.

**Authentication and authorization are not implemented.** `SecurityConfig` is a stateless placeholder for future JWT authentication and authorization rules. The current `.anyRequest().permitAll()` means application API routes are public; the explicit Swagger matchers do not add authentication. Also, Actuator web exposure currently includes `*`. Configure authentication/authorization and restrict management endpoints before deploying beyond local development.

## Metrics, tracing, and logs

### Metrics and observations

Public service operations are instrumented with Micrometer `@Observed`. Stable observation names include:

- `technician.service.create`, `technician.service.list`, `technician.service.get`
- `workorder.service.create`, `workorder.service.get`, `workorder.service.search`
- `workorder.service.assign`, `workorder.service.unassign`, `workorder.service.status`, `workorder.service.history`

Observation annotation processing is enabled with `management.observations.annotations.enabled=true`. Actuator metrics are available under `/actuator/metrics`; the local simple metrics registry is enabled. OTLP metrics export is disabled by default. No Prometheus exporter is configured in the current build.

### Tracing

W3C trace-context propagation is configured. An incoming `traceparent` is continued through the HTTP request and observed service operation; the integration suite checks this propagation. The default sampling probability is `0.1`, configurable with `TRACING_SAMPLING_PROBABILITY`. OTLP trace export is disabled by default for a local application run.

Docker Compose enables OTLP trace export by default, sends traces to Jaeger's OTLP HTTP receiver at `http://jaeger:4318/v1/traces`, and sets sampling to `1.0`. View local traces at [http://localhost:16686](http://localhost:16686).

### Logs

Controllers use parameterized SLF4J `INFO` logs containing the method name, request URI, and a safe parameter summary. They do not log request bodies, passwords, or technician names/emails. `GlobalExceptionHandler` logs conflicts at `WARN`, expected missing-resource/validation and framework client errors at `DEBUG`, and unexpected exceptions at `ERROR` with a stack trace.

## Tests and coverage

Unit tests cover controller delegation and errors, service business rules, domain behavior, MapStruct conversions, and exception handling. PostgreSQL integration tests use Testcontainers to exercise Flyway migrations, REST workflows, optimistic locking, and trace propagation. H2 is not used.

Run unit tests and verify unit-only line coverage:

```bash
./gradlew unitTestCoverageVerification
```

The unit-only JaCoCo line coverage is **94.51%**, above the enforced **85%** threshold. The unit-only task excludes the PostgreSQL workflow integration test. Its HTML report is `build/reports/jacoco/unitTestJacocoTestReport/html/index.html`.

Run all tests and both coverage gates:

```bash
./gradlew check
```

The full-suite JaCoCo HTML report is `build/reports/jacoco/test/html/index.html`.
