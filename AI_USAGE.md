# AI Usage and Security Notes

## Purpose

Use this file to orient AI-assisted work in this repository and to record the current security and integration design. `AGENTS.md` remains the source of detailed coding, package, testing, database, and observability instructions. Read both before making project changes; keep this document accurate when the security or integration design changes.

Do not provide AI tools with secrets, access tokens, private keys, production data, or personal information. Treat generated code and suggested dependencies as untrusted until reviewed, built, and tested. Do not claim that a security or integration feature is implemented unless it exists in the application and has been verified.

## Current security design

- `com.qts.orders.config.SecurityConfig` defines a stateless Spring Security filter chain. CSRF, form login, and logout are disabled because the API currently has no browser-login flow.
- Authentication and authorization are **not implemented**. The current `anyRequest().permitAll()` makes the API, actuator endpoints, and documentation publicly accessible to anything that can reach the application. The explicit public matchers do not make the other routes protected.
- Treat the Compose setup as local development only. Before exposing the service to an untrusted network, implement and test authentication and authorization, restrict actuator exposure, and use HTTPS.
- The intended future direction is JWT resource-server authentication. When implemented, permit only required operational endpoints such as health by default; authenticate API and documentation routes; map validated JWT claims to Spring Security authorities; enable method security and put endpoint policies such as `@PreAuthorize` on controller methods. Do not manually parse tokens in controllers or trust actor IDs supplied in request bodies. Resource-specific rules, such as requiring an assigned technician to progress a work order, must use the authenticated principal in service/domain checks. Derive audit actors from that principal, and use the explicit `anonymous` actor only while the unauthenticated placeholder is active.
- Do not add hardcoded or in-memory credentials, tokens, or keys. Read database credentials and future integration credentials from environment-specific configuration or a secret manager. Never log secrets, authorization headers, full request bodies, or unnecessary personal data.

## Integration design

There are no outbound microservice gateway clients configured in the current source tree. `com.qts.orders.gateway` is the intended package for future outbound adapters; it is not evidence that an integration already exists.

When adding an outbound service integration:

- Put a typed gateway interface and its remote-service adapter in `com.qts.orders.gateway`. Keep business rules in `service` and HTTP client configuration in `com.qts.orders.config`.
- Put shared `WebClient` bean definitions in `WebClientConfig` only when an integration needs them. Build clients from Spring Boot's injected `WebClient.Builder` (or `RestClient.Builder`) so configured tracing and instrumentation are retained. There is no `WebClientConfig` or `WebClient` bean in the current project yet.
- Externalize base URLs, credentials, and timeouts. Use HTTPS for credentials or bearer tokens outside local development; do not bake endpoints or secrets into source code or container images.
- Map remote errors into safe application-level results at the gateway boundary. Set explicit connection and response timeouts. Retry only operations that are safe to repeat or protected by idempotency; do not blindly retry create or other write operations.
- Propagate W3C trace context (`traceparent`) through the Spring Boot configured client builder. Do not use identifiers, actor values, or other per-request data as metric tags.
- Keep remote API request/response models separate from JPA entities and public REST contracts unless they intentionally share a stable contract.

## Current data and telemetry flow

```mermaid
flowchart LR
    Client[HTTP client] --> Security[Spring Security<br/>stateless, currently permitAll]
    Security --> Controller[REST controller]
    Controller --> Service[Transactional service]
    Service --> Repository[Spring Data JPA]
    Repository --> PostgreSQL[(PostgreSQL)]
    Service -. observations and trace context .-> OTLP[OTLP exporter]
    OTLP --> Jaeger[Jaeger in local Compose]
```

The API uses PostgreSQL through Spring Boot's configured datasource. Flyway owns schema changes. Service methods define transaction boundaries, and `spring.jpa.open-in-view=false` keeps persistence access inside those boundaries. Jaeger is a local tracing receiver; OTLP trace export is enabled by the Docker Compose configuration and is disabled by default for a direct local application run. No outbound microservice data flow is active today.

## Planned JWT policy flow (not implemented)

The following flow shows the intended authorization design once JWT resource-server support is added. It is a target design, not current behavior.

```mermaid
flowchart LR
    Client[HTTP client] --> Token[JWT bearer token]
    Token --> ResourceServer[Spring Security resource server validates token]
    ResourceServer --> Authorities[Map trusted claims to authorities]
    Authorities --> Policy[Controller method policy<br/>@PreAuthorize]
    Policy --> Service[Service checks resource-specific rules<br/>e.g. assigned technician]
    Service --> Repository[Spring Data JPA]
    Repository --> PostgreSQL[(PostgreSQL)]
    Service -. observations and trace context .-> OTLP[OTLP exporter]
    OTLP --> Jaeger[Jaeger or configured collector]
```

Controller policies should check endpoint-level permissions from mapped JWT authorities (for example, `workorder:update`). Service/domain checks should enforce record-specific rules using the authenticated principal, such as verifying that the caller is assigned to the requested work order. Do not authorize based on an actor or technician UUID supplied only in the request body. Continue to record the authenticated principal as the audit actor.
