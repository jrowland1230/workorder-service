# Project Instructions

## Tech stack and environment

- Language: Java 21. Use Java records for request/response DTOs and immutable projections when appropriate.
- Framework: Use the Spring Boot version and dependencies configured by this project. The application uses Spring MVC, Spring Data JPA, Jakarta Validation, and Actuator where configured.
- Build tool: Use the Gradle Wrapper (`./gradlew`).
- Database: PostgreSQL. Use Flyway for schema migrations.
- Testing: Follow the test frameworks and Gradle tasks configured in this repository. Prefer JUnit 5, AssertJ, Mockito, and Testcontainers if they are already configured.

## Project structure

Use `com.qts.orders` as the base package. This project uses package-by-layer. Put new classes in these packages:

- `com.qts.orders.controller` — REST controllers
- `com.qts.orders.entity` — JPA entities and embeddables
- `com.qts.orders.repository` — Spring Data repositories and projections
- `com.qts.orders.service` — service interfaces and implementations
- `com.qts.orders.enums` — enum types
- `com.qts.orders.constant` — application constants
- `com.qts.orders.dto` — request and response DTOs
- `com.qts.orders.mapper` — entity/DTO mapper classes
- `com.qts.orders.messaging` — JMS consumers and producers, if JMS is configured
- `com.qts.orders.config` — application, auditing, security, webclients, and database configuration
- `com.qts.orders.utils` — small, stateless, reusable helpers shared across multiple features or layers. Keep feature-specific business rules in the service/domain layer, entity/DTO mapping in `mapper`, and one-off helpers near their owning feature; do not use `utils` as a general-purpose dumping ground.
- `com.qts.orders.exception` — shared exception handling, including `GlobalExceptionHandler`
- `com.qts.orders.gateway` — outbound adapters for calls this service makes to other services. Keep remote API calls, transport-specific details, and translation of remote responses or failures here; expose typed gateway interfaces to services so business logic does not depend on HTTP clients. Configure `RestClient` or `WebClient` in `config` and build clients with Spring Boot's auto-configured builders so trace context propagates. Keep business rules in `service` and do not put inbound REST controllers or local database access in `gateway`.

Before creating or moving classes, inspect the existing source tree and Gradle build files. Follow this layout for new classes. If existing classes are outside it, describe the proposed moves and wait for the user to request those moves before changing them.

## Services, DTOs, and mapping

- For each application service, create a public interface and a separate implementation class in `com.qts.orders.service` (for example, `OrderService` and `OrderServiceImpl`).
- Controllers must depend on service interfaces, not implementation classes.
- Name service variables after the service interface using lower camel case. For example, inject `WorkOrderService workOrderService`, rather than naming the field `service` or after the implementation class.
- Public service methods used by controllers and controller endpoints must accept and return DTOs, not JPA entities.
- Create mapper classes in `com.qts.orders.mapper` for entity/DTO conversion. Services must use these mappers when converting entities to response DTOs or request DTOs to entities.
- Use MapStruct for mapper implementations. Declare mapper types as interfaces annotated with `@Mapper(componentModel = "spring")` so the annotation processor generates Spring-injectable implementations. Keep custom conversion logic in default mapper methods when constructor or domain-specific mapping is needed.
- Add both `org.mapstruct:mapstruct` and `org.mapstruct:mapstruct-processor` to `build.gradle`, with the processor configured under `annotationProcessor`. Keep their versions aligned.
- Do not expose JPA entities through REST request or response bodies.
- When adding or changing an endpoint, update the relevant controller, service interface and implementation, DTOs, mapper, and tests as needed.

## Spring and REST conventions

- Prefix REST API routes with `/api/v1` (for example, `GET /api/v1/orders/{id}`).
- Put the shared `/api/v1` prefix and resource path in the controller's class-level `@RequestMapping` (for example, `@RequestMapping("/api/v1/orders")`). Put item or sub-resource paths on method mappings (for example, `@GetMapping("/{id}")`). Do not repeat the prefix on individual methods.
- Keep the version in the URL path. Do not introduce header-based or query-parameter API versioning unless the user asks for it.
- Use constructor injection with `private final` fields for injected dependencies. Do not use field injection with `@Autowired`.
- Keep the layers separate: controllers call services; services call repositories. Never inject a Spring Data repository directly into a controller.
- Validate API inputs with Jakarta Validation annotations such as `@Valid`, `@NotNull`, and `@NotBlank` where appropriate.
- Handle API errors centrally with `@RestControllerAdvice`. Use Spring's `ProblemDetail` format when consistent with the existing API.
- Document every controller endpoint with OpenAPI (Swagger) annotations: use `@Operation` for its purpose and `@ApiResponses`/`@ApiResponse` for success and relevant error status codes. Use `@Parameter` for path, query, or header parameters when their meaning is not clear from the signature; use `@Tag` to group controller resources where useful.
- Check `build.gradle` for an existing OpenAPI dependency before adding one. If these annotations are not available, add a Spring Boot-compatible OpenAPI/Swagger annotations dependency rather than introducing a separate documentation style.
- Use SLF4J with parameterized messages. Do not use `System.out.println` or log secrets or sensitive personal data.

## Code comments and documentation

- Add a concise Javadoc comment to every method, including private helpers, describing its responsibility. For public service and controller methods, document meaningful parameters, return values, and relevant status or error behavior.
- Add comments to non-obvious business rules, lifecycle transitions, concurrency safeguards, transaction boundaries, and migration choices. Explain why the code exists rather than restating what the code already says.
- Keep comments accurate when behavior changes, and remove outdated comments as part of the change.

## Metrics and observability

- Instrument public service operations with Micrometer's `@Observed` annotation when execution metrics and tracing context are useful.
- Enable annotation processing with `management.observations.annotations.enabled=true`; use the Spring Boot `ObservedAspect` auto-configuration and keep the AspectJ weaver dependency available for proxies.
- Include a Spring Boot Micrometer Tracing implementation (prefer `spring-boot-starter-opentelemetry` with OTLP) so observations can create spans as well as metrics.
- Use W3C Trace Context (`traceparent`) for inbound and outbound propagation unless an integration requires another format. Keep propagation and export configuration in environment-specific properties; do not hardcode collector credentials or endpoints.
- Configure OTLP export through `management.opentelemetry.tracing.export.otlp.*` and the `OTEL_EXPORTER_OTLP_*` environment variables. Local Docker Compose should start Jaeger all-in-one and route application traces to its OTLP HTTP receiver; production collector endpoints remain environment-specific.
- Sample all traces in local Compose for reliable development visibility; set a production sampling probability appropriate to traffic volume and observability cost.
- Keep OTLP metrics export independently configurable from trace export; do not enable a second metrics pipeline just by adding tracing support.
- Preserve trace and span IDs in correlated logs through Spring Boot's tracing MDC support. Do not use trace IDs, span IDs, work-order IDs, actor names, or other per-request values as metric tags.
- For outbound HTTP calls, build clients with Spring Boot's auto-configured `RestClient.Builder` or `WebClient.Builder` so trace context is propagated.
- Give observations stable names and contextual names, such as `workorder.service.create` and `workOrderCreate`. Do not add work order IDs, technician names, actor values, or other per-request data as low-cardinality metric tags.
- Avoid duplicate manual observations, timers, or counters for operations already covered by `@Observed` unless they provide a distinct measurement.
- Add or update tests to verify annotated service calls publish observation metrics and HTTP requests continue a supplied `traceparent` when tracing is enabled.

## PostgreSQL and Flyway

- Keep `spring.jpa.hibernate.ddl-auto` set to `validate` or `none`. Do not set it to `update` or `create`.
- Store migrations in `src/main/resources/db/migration/` and follow the naming convention already used in the project. If none exists, use `V{YYYYMMDDHHMM}__{description}.sql` (for example, `V202612061200__create_orders_table.sql`).
- Never edit, rename, or delete an existing committed versioned migration. Add a new migration for schema changes.
- Use lowercase `snake_case` for table, column, and index names. Name indexes `idx_<table>_<column>` and foreign-key constraints `fk_<table>_<ref>`.
- Use plural table names (for example, `orders`, `order_items`).
- Use UUIDs for all identifiers: primary keys, foreign keys, entity fields, repository parameters, DTOs, and API path values. Use PostgreSQL `UUID` columns and Java `java.util.UUID`; do not introduce numeric identifiers such as `BIGINT` identities. Generate UUIDs consistently with the project's JPA strategy or PostgreSQL `gen_random_uuid()` defaults, and keep foreign-key types aligned with their referenced keys.
- Use `TIMESTAMPTZ` for timestamps and map them to `Instant` in Java. Do not use timestamp-without-time-zone for instants.
- Use `JSONB` for structured JSON data stored in PostgreSQL.
- Add indexes on foreign-key columns when query patterns warrant them; PostgreSQL does not create these indexes automatically.

## Spring Data JPA and Hibernate

- Keep `spring.jpa.open-in-view=false`. Fetch required associations within transactional service boundaries using suitable queries or entity graphs; avoid N+1 queries.
- Prefer lazy fetching for associations. Specify `FetchType.LAZY` where supported and verify actual behavior for one-to-one mappings with the configured JPA provider.
- Do not use Lombok `@Data` or `@EqualsAndHashCode` on entities. Keep lazy collections out of `toString()`. Implement equality consistently with the entity's identifier strategy and domain requirements.
- Persist enums as strings using `@Enumerated(EnumType.STRING)`, not ordinal values.
- Add `@Version` to mutable entities when optimistic locking is needed for concurrent updates.
- Put transaction boundaries on service methods. Use read-only transactions for read operations and regular transactions for writes when appropriate.
- For read-only list queries, consider projections or DTO queries when they avoid loading full managed entities and fit the existing design.

## Tests and verification

- Do not use H2 or another in-memory database to stand in for PostgreSQL in integration tests. Use the project's PostgreSQL Testcontainers setup when configured.
- Keep unit tests focused and avoid starting a Spring context unless the test requires one.
- Follow the repository's configured test source sets, naming conventions, and Gradle tasks. Do not assume `./gradlew test` runs integration tests; inspect the Gradle configuration.
- Run the narrowest relevant tests for the changes. Run `./gradlew check` when the change warrants full verification and its requirements (such as Docker) are available.
- Before adding dependencies, inspect `build.gradle` or `build.gradle.kts` and use versions compatible with the project's dependency management.

## Configuration and security

- Do not commit secrets, tokens, or private keys.
- Use the project's established configuration mechanism for environment-specific settings.
- Put shared outbound `WebClient` bean configuration in `com.qts.orders.config.WebClientConfig`. Build clients from Spring Boot's injected `WebClient.Builder` so tracing and other auto-configuration are retained; use named or qualified beans when integrations require different settings. Externalize base URLs, timeouts, and credentials, and keep request behavior and business logic in gateway/service classes rather than configuration.
- Do not weaken authentication, authorization, or input validation without an explicit requirement.
- Keep the HTTP `SecurityFilterChain` in `com.qts.orders.config.SecurityConfig`. Until JWT authentication is implemented, leave the placeholder chain permissive; when adding JWT, permit only operational endpoints such as actuator health and authenticate API and documentation routes by default.
- Do not add hardcoded or in-memory application credentials. When JWT is introduced, derive audit actors from the authenticated principal; public placeholder requests should use the explicit anonymous actor.
- Use HTTPS anywhere bearer tokens or other credentials leave a local development environment.

## When finishing a task

- Summarize the files changed and the behavior affected.
- Report the verification commands run and their results. If a relevant check was not run, say why.
- State assumptions or follow-up work that materially affects the change.
