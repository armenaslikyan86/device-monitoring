# Architecture

[Quick start](../README.md) · [User guide](user-guide.md) · [Product context](product-context.md)

One Spring Boot process owns the API, rule evaluation and embedded H2 database. When a device receives a successful response, the reading and its alert changes have committed together. Operators can query the result immediately.

```mermaid
flowchart LR
    O[Operator or Swagger UI] -->|Operator token| S
    D[Physical device] -->|Device token| S
    subgraph App[Spring Boot]
        S[Spring Security] -->|Manage devices and rules| C[DeviceController and RuleController]
        S -->|Submit readings| M[MonitoringController]
        C --> DR[Devices and Rules]
        S -->|Query readings and alerts| M
        M --> E[Monitoring]
        E -->|Lock device and find rules| DR
        DR -->|JDBC| H[(Embedded H2)]
        E -->|Readings and alerts| H
    end
```

## Follow a reading through the code

1. [ApiSecurity](../src/main/java/dev/monitoring/ApiSecurity.java) authenticates the opaque bearer token. Device registration returns a random token once and saves its SHA-256 digest. Only a device can submit readings. Management and history require the operator credential.
2. [MonitoringController](../src/main/java/dev/monitoring/MonitoringController.java) validates the request and takes the device ID from the authenticated principal. [Monitoring.record](../src/main/java/dev/monitoring/Monitoring.java) starts the transaction and locks that device row.
3. [Devices](../src/main/java/dev/monitoring/Devices.java) supplies the status. Monitoring rejects inactive devices and stale or conflicting readings, and treats a retry of the latest reading as a no-op.
4. Monitoring stores a new measurement and asks [Rules](../src/main/java/dev/monitoring/Rules.java) for enabled rules watching that metric. It compares decimal values and opens or closes an alert for each rule as needed. A failure rolls back the reading and all of those transitions.

## What protects the history

The [schema](../src/main/resources/schema.sql) links metrics and rules to devices and alerts to rules. A metric's primary key is the combination of device, metric name and measurement time. Each rule stays attached to its original device.

- **Concurrent submissions.** The device row lock serializes writes for that device, including rule changes and deactivation. Different devices can proceed independently. The tradeoff is that a single high-volume device can queue behind its own writes.
- **One open alert.** H2 generates `open_rule_id` from the rule ID while `closed_at` is null. A unique constraint prevents two open rows for one rule. Closed rows have a null key, so earlier incidents remain available.
- **Stable snapshots.** Alerts store the original metric name, trigger value, severity and opening time. The API derives status from the closing time. Soft deletion keeps the rule link valid.

## Runtime boundaries

The Docker API runs as a non-root user with a named volume at `/app/data`. The host publishes port 8080 on loopback. Local JDK runs use `./data/`. The demo and [HTTP tests](../src/test/java/dev/monitoring) use an in-memory database and random ports.

Swagger UI and its OpenAPI schema can be read without credentials. Operations still require the appropriate token. This local single-instance design uses one operator credential and long-lived device tokens. Network deployment would need TLS, individual operator identities, credential rotation and rate limits. Multiple application replicas would need shared persistence and a review of the H2-specific locking and uniqueness rules.
