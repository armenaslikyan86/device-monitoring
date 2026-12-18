# Architecture

[Quick start](../README.md) · [User guide](user-guide.md) · [Product context](product-context.md)

One Spring Boot service handles the API and evaluates rules. Each reading and its alert changes commit in a single H2 transaction.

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

## Packages

| Package | Responsibility |
| --- | --- |
| [controller](../src/main/java/dev/monitoring/controller) | HTTP routes, authenticated device identity, validation and error responses |
| [dto](../src/main/java/dev/monitoring/dto) | Request validation, Swagger examples and mapping between JSON and domain values |
| [service](../src/main/java/dev/monitoring/service) | Transaction boundaries and workflows for devices, rules and readings |
| [domain](../src/main/java/dev/monitoring/domain) | Plain Java records and enums for comparisons, retries and alert snapshots |
| [repository](../src/main/java/dev/monitoring/repository) | Parameterized SQL, row mapping and locking for each table |
| [logging](../src/main/java/dev/monitoring/logging) | Logs device, rule and alert changes after commit |
| [config](../src/main/java/dev/monitoring/config) and [security](../src/main/java/dev/monitoring/security) | Swagger configuration, authorization, token generation and hashing |

## POST /api/metrics

1. [ApiSecurity](../src/main/java/dev/monitoring/config/ApiSecurity.java) looks up the device by the SHA-256 digest of its bearer token. Only a device can submit readings. Management and history require the operator credential.
2. [MonitoringController](../src/main/java/dev/monitoring/controller/MonitoringController.java) combines the validated JSON with the authenticated device ID and rejects timestamps more than 30 seconds ahead of the server. The client cannot supply a different ID in the request.
3. [MonitoringService.record](../src/main/java/dev/monitoring/service/MonitoringService.java) starts a transaction, locks the device row and checks its status. [Metric](../src/main/java/dev/monitoring/domain/Metric.java) identifies a retry of the latest reading. Older or conflicting readings are rejected.
4. The service saves the reading and loads the enabled rules for that device and metric. [AlertRule](../src/main/java/dev/monitoring/domain/AlertRule.java) compares the value to its threshold.
5. [AlertRepository](../src/main/java/dev/monitoring/repository/AlertRepository.java) opens an alert on the first breach of a rule. The first normal reading closes it at the measurement time. A failure rolls back the reading and all alert changes for that request.

[Domain tests](../src/test/java/dev/monitoring/domain) run without Spring or H2. The [HTTP tests](../src/test/java/dev/monitoring) exercise the same decisions through security, validation, transactions and the database.

## Database relationships

```mermaid
erDiagram
    devices ||--o{ metrics : reports
    devices ||..o{ rules : has
    rules ||..o{ alerts : triggers

    devices {
        uuid id PK
        varchar name
        varchar type
        varchar location
        varchar attributes
        varchar status
        binary token_hash UK
    }
    metrics {
        uuid device_id PK, FK
        varchar metric_name PK
        timestamp measured_at PK
        numeric reading
    }
    rules {
        uuid id PK
        uuid device_id FK
        varchar metric_name
        varchar operator
        numeric threshold
        varchar severity
        boolean enabled
        boolean deleted
    }
    alerts {
        uuid id PK
        uuid rule_id FK
        varchar metric_name
        numeric trigger_value
        varchar severity
        timestamp opened_at
        timestamp closed_at
        uuid open_rule_id UK "Generated for open alerts only"
    }
```

**PK** identifies a row, **FK** references a parent row and **UK** marks a unique key. Each device can have many metrics and rules. Each rule can have many historical alerts but only one open alert.

| Foreign key in [schema.sql](../src/main/resources/schema.sql) | Child column | Parent column |
| --- | --- | --- |
| `fk_metrics_device` | `metrics.device_id` | `devices.id` |
| `fk_rules_device` | `rules.device_id` | `devices.id` |
| `fk_alerts_rule` | `alerts.rule_id` | `rules.id` |

The composite key `(device_id, metric_name, measured_at)` lets a device report temperature and humidity at the same instant. Multiple rules can match one reading, so `metrics` has no `rule_id`.

The alerts query joins `alerts.rule_id` to `rules.id` to get the device ID.

## Concurrency and alert history

- **Concurrent submissions.** The device row lock serializes writes for that device, including rule changes and deactivation. Different devices can proceed independently. Readings from a busy device may have to wait for earlier writes.
- **One open alert.** H2 generates `open_rule_id` from the rule ID while `closed_at` is null. The unique constraint `uq_alerts_open_rule` prevents two open rows for one rule. Closed rows have a null key, so earlier incidents remain available.
- **Stable snapshots.** Alerts store the original metric name, trigger value, severity and opening time. The API derives status from the closing time. Soft deletion keeps the rule link valid.

`schema.sql` creates missing tables on startup. It does not migrate existing tables.

## Logging and rollback

[AfterCommitLogger.info](../src/main/java/dev/monitoring/logging/AfterCommitLogger.java) writes events after the transaction commits. The alert insert reports whether a new row was created. On recovery, H2’s `FINAL TABLE` returns the ID of the updated row in the same statement. Neither operation emits a transition when no row changes. Administrative changes such as deactivation report the number of alerts closed.

Lifecycle events contain IDs, flags, counts and severity. They omit credentials, device metadata and measurements. Unexpected database errors in controllers return a generic 500 response and log the exception type. The database remains the source of truth if the process stops between commit and logging.

[AlertTransactionTest](../src/test/java/dev/monitoring/AlertTransactionTest.java) creates a temporary unique index in its isolated H2 database so the second of two matching rules fails to open an alert. It checks that the reading, the first alert and its success log are all absent, then retries the reading with one rule.

## Deployment

The container runs as a non-root user with a named volume at `/app/data`. The host publishes port 8080 on loopback. Local JDK runs use `./data/`. The [HTTP tests](../src/test/java/dev/monitoring) use an in-memory database and random ports.

Swagger UI and the OpenAPI schema are public. API calls require an operator or device token.

## Production and scalability

### Before going to production

For local use, I kept everything in one Spring Boot application with H2 and a single operator token. I’d keep the same service in production and change how we run it.

- Replace the shared token with individual operator accounts through OpenID Connect. That way we can record who changed a rule and revoke one person’s access.
- Use HTTPS, keep secrets in a secret manager and support rotating or revoking a device token without registering the device again.
- Move from H2 to PostgreSQL and use Flyway for schema changes. I’d run the concurrency tests against PostgreSQL to make sure two readings arriving together can’t open two alerts for the same rule.
- Set up health checks, rate limits and monitoring for slow requests, errors and database lock waits. I’d also agree on how long to keep readings and test restoring the database from a backup.

### Scaling the API

I’d run separate load tests for alert queries and incoming readings.

- **More operators.** If 1,000 operators refresh their alerts every 5 seconds, that’s 200 requests per second on average. I’d check the query plan for `GET /api/alerts` and tune the indexes first. If operators need live updates, I’d consider pushing changes with Server-Sent Events.
- **More devices.** I’d measure how long it takes to save a reading and evaluate its rules. With a shared database, we can run several API instances behind a load balancer. Writes for the same device still wait on the same row lock.

I’d keep processing readings synchronously while the API can handle peak traffic. If bursts become a problem, I’d consider Kafka with the device ID as the partition key. In that case, `202 Accepted` would mean the reading was queued. The alert might only appear after the device gets its response.
