# Architecture

[Quick start](../README.md) · [User guide](user-guide.md) · [Product context](product-context.md)

A single Spring Boot process handles the HTTP API, evaluates rules and writes to embedded H2. A successful submission means the reading and its alert changes have committed together. Operators can query the result immediately.

```mermaid
flowchart TD
    O[Operator or Swagger UI] -->|Operator token| S[Spring Security]
    D[Device] -->|Device token| S
    S --> C[REST controllers]
    C -->|Validated requests| W[Application services]
    W -->|Decisions| M[Domain records and operators]
    W -->|Reads and writes| R[JDBC repositories]
    S -->|Device token lookup| R
    R --> H[(Embedded H2)]
```

## Where to start

| Package | Responsibility |
| --- | --- |
| [controller](../src/main/java/dev/monitoring/controller) | HTTP routes, authenticated device identity, validation and error responses |
| [dto](../src/main/java/dev/monitoring/dto) | JSON request and response shapes, Swagger examples and conversions |
| [service](../src/main/java/dev/monitoring/service) | Transaction boundaries and workflows for devices, rules and readings |
| [domain](../src/main/java/dev/monitoring/domain) | Plain Java records and enums for comparisons, retries and alert snapshots |
| [repository](../src/main/java/dev/monitoring/repository) | Parameterized SQL, row mapping and locking for each table |
| [config](../src/main/java/dev/monitoring/config) and [security](../src/main/java/dev/monitoring/security) | Swagger configuration, authorization, token generation and hashing |

## Follow one reading

1. [ApiSecurity](../src/main/java/dev/monitoring/config/ApiSecurity.java) looks up the device by the SHA-256 digest of its bearer token. Only a device can submit readings. Management and history require the operator credential.
2. [MonitoringController](../src/main/java/dev/monitoring/controller/MonitoringController.java) validates the JSON and combines it with the authenticated device ID. The client cannot supply a different ID in the request.
3. [MonitoringService.record](../src/main/java/dev/monitoring/service/MonitoringService.java) starts a transaction, locks the device row and checks its status. [Metric](../src/main/java/dev/monitoring/domain/Metric.java) identifies a retry of the latest reading. Older or conflicting readings are rejected.
4. For a new reading, the service saves it and loads the enabled rules for that device and metric. [AlertRule](../src/main/java/dev/monitoring/domain/AlertRule.java) compares the value to its threshold. A temperature of 87.3 violates a rule of greater than 80.
5. [AlertRepository](../src/main/java/dev/monitoring/repository/AlertRepository.java) inserts the trigger snapshot only if no alert is open. A later reading of 75 closes the incident using the measurement time. A failure rolls back the reading and all alert changes for that request.

[Domain tests](../src/test/java/dev/monitoring/domain) run without Spring or H2. The [HTTP tests](../src/test/java/dev/monitoring) exercise the same decisions through security, validation, transactions and the database.

## What protects the history

The [schema](../src/main/resources/schema.sql) links metrics and rules to devices and alerts to rules. A metric's primary key is the combination of device, metric name and measurement time. Each rule stays attached to its original device.

- **Concurrent submissions.** The device row lock serializes writes for that device, including rule changes and deactivation. Different devices can proceed independently. The tradeoff is that a single high-volume device can queue behind its own writes.
- **One open alert.** H2 generates `open_rule_id` from the rule ID while `closed_at` is null. A unique constraint prevents two open rows for one rule. Closed rows have a null key, so earlier incidents remain available.
- **Stable snapshots.** Alerts store the original metric name, trigger value, severity and opening time. The API derives status from the closing time. Soft deletion keeps the rule link valid.

## Logging and rollback

[LifecycleLog](../src/main/java/dev/monitoring/service/LifecycleLog.java) writes events after the transaction commits. The alert insert reports whether a new row was created. On recovery, H2’s `FINAL TABLE` returns the ID of the updated row in the same statement. Neither operation emits a transition when no row changes. Administrative changes such as deactivation report the number of alerts closed.

Lifecycle events contain IDs, flags, counts and severity. They omit credentials, device metadata and measurements. Unexpected database errors in controllers return a generic 500 response and log the exception type. The database remains the source of truth if the process stops between commit and logging.

[AlertTransactionTest](../src/test/java/dev/monitoring/AlertTransactionTest.java) creates a temporary unique index in its isolated H2 database so the second of two matching rules fails to open an alert. It checks that the reading, the first alert and its success log are all absent, then retries the reading with one rule.

## Runtime boundaries

The Docker API runs as a non-root user with a named volume at `/app/data`. The host publishes port 8080 on loopback. Local JDK runs use `./data/`. The demo and [HTTP tests](../src/test/java/dev/monitoring) use an in-memory database and random ports.

Swagger UI and its OpenAPI schema can be read without credentials. Operations still require the appropriate token. This local single-instance design uses one operator credential and long-lived device tokens. Network deployment would need TLS, individual operator identities, credential rotation and rate limits. Multiple application replicas would need shared persistence and a review of the H2-specific locking and uniqueness rules.
