# Device monitoring and alerts

[![Verify](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml/badge.svg)](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml)

A Spring Boot API that registers devices, accepts measurements and opens or closes alerts as readings cross operator-defined thresholds. Operators can query open alerts and their history.

**[Step-by-step Swagger guide](docs/user-guide.md)** · [Domain and alert lifecycle](docs/product-context.md) · [Architecture and code tour](docs/architecture.md) · [Database diagram](docs/architecture.md#database-relationships)

## Quick start with Docker

Download and extract the [source ZIP](https://github.com/armenaslikyan86/device-monitoring/archive/refs/heads/main.zip) or clone the repository. Open a terminal in the project folder. The only prerequisite for the demo is Docker with Compose v2 or later running Linux containers.

```sh
docker compose run --rm --build demo
```

The first build downloads Java, Maven and the dependencies, then runs the full test suite. The [warehouse demo](src/test/java/dev/monitoring/WarehouseDemoTest.java) runs in a temporary container with an in-memory database, generated credentials and no external network access. It calls the real HTTP API, checks that the **same alert** opens and closes, then exits.

```text
Registered Warehouse-A Temp Sensor in Building 3
Watching temperature > 80.0 (HIGH)
87.3 -> OPEN    <alert-id> at 2026-03-20T10:15:00Z
75.0 -> CLOSED  <alert-id> at 2026-03-20T10:15:30Z
```

### Start the API with Docker

For an interactive demo, follow the [Swagger walkthrough](docs/user-guide.md). To start the API from Bash or Zsh, generate a private operator token and run Compose.

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
docker compose up --build -d api
docker compose logs -f api
```

In Windows PowerShell, use `$env:OPERATOR_TOKEN = [guid]::NewGuid().ToString("N")` instead of the export line. The Docker commands are the same.

After `Started MonitoringApplication`, press Ctrl+C to leave the log viewer. The API stays available at `http://127.0.0.1:8080/api`. Open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) or use the [curl walkthrough](#try-it-with-curl) in the same terminal. The operator token is required at runtime and never goes into the image.

Run `docker compose down` to stop the API. The named volume keeps the H2 database when the container is replaced. The demo uses separate, temporary data.

## Run without Docker

Use JDK 21 and the included Maven wrapper. On Windows, use `mvnw.cmd` in place of `./mvnw`.

| Command | Purpose |
| --- | --- |
| `./mvnw -q -Dtest=WarehouseDemoTest test` | Run the warehouse demo |
| `./mvnw clean verify` | Run the [full test suite](src/test/java/dev/monitoring) and build the executable JAR |
| `./mvnw spring-boot:run` | Run the API after setting `OPERATOR_TOKEN` as above |

The local server uses the same address and saves data in `./data/`. Run one server at a time.

## Try it with curl

<details>
<summary>Run the warehouse scenario in a terminal</summary>

With Docker, continue in the terminal where you exported the token. For the JDK route, run `./mvnw clean verify`, export the token and start `java -jar target/device-monitoring-1.0.0.jar &` in that terminal. Wait for startup before sending requests.

The following Bash or Zsh commands use curl and jq. Each run registers a new device.

```sh
api() {
  printf 'Authorization: Bearer %s\n' "$1" |
    curl -fsS --noproxy '*' -H @- -H 'Content-Type: application/json' \
      "http://127.0.0.1:8080/api/$2" "${@:3}"
}

registration=$(api "$OPERATOR_TOKEN" devices -d '{
  "name":"Warehouse-A Temp Sensor","type":"SENSOR","location":"Building 3",
  "attributes":{"serialNumber":"SN-00123","vendor":"Acme"}
}')
id=$(echo "$registration" | jq -er '.device.id')
device_token=$(echo "$registration" | jq -er '.deviceToken')

api "$OPERATOR_TOKEN" "devices/$id/rules" -d '{
  "metricName":"temperature","operator":"GREATER_THAN","threshold":80.0,
  "severity":"HIGH","enabled":true
}' | jq

api "$device_token" metrics -d '{
  "metricName":"temperature","value":87.3,"timestamp":"2026-03-20T10:15:00Z"
}'
api "$OPERATOR_TOKEN" "alerts?deviceId=$id&status=OPEN" | jq

api "$device_token" metrics -d '{
  "metricName":"temperature","value":75.0,"timestamp":"2026-03-20T10:15:30Z"
}'
api "$OPERATOR_TOKEN" "alerts?deviceId=$id&status=CLOSED" | jq
```

When finished, stop the server with `docker compose down` or bring the background Java process to the foreground with `fg` and press Ctrl+C. Clear credentials with `unset OPERATOR_TOKEN registration device_token`.

</details>

## API reference

All paths start with `/api`. Send JSON and `Authorization: Bearer <token>`. Only metric submission uses a device token. All other requests use the operator token.

| Method | Path | Behavior |
| --- | --- | --- |
| POST, GET | `/devices` | Register an active device or list devices |
| GET, PUT | `/devices/{id}` | Read or replace name, type, location and optional attributes |
| POST | `/devices/{id}/deactivate` | Mark inactive and close open alerts |
| POST, GET | `/devices/{id}/rules` | Create or list rules for the device |
| GET, PUT, DELETE | `/devices/{id}/rules/{ruleId}` | Read, replace or delete a rule |
| POST | `/metrics` | Record a measurement for the authenticated device |
| GET | `/devices/{id}/metrics` | Read measurements, newest first |
| GET | `/alerts` | List alerts, optionally filtered by `deviceId` and `status=OPEN` or `CLOSED` |

Lists accept `limit` (default 50, maximum 200) and `offset` (default 0). PUT takes the same fields as creation. Device types are free text. Rule operators are `GREATER_THAN`, `LESS_THAN` and `EQUALS`. Severities are `LOW`, `MEDIUM`, `HIGH` and `CRITICAL`.

Creation returns 201. Successful ingestion, deactivation and deletion return 204. Invalid input returns 400, missing or invalid credentials 401, insufficient permission 403, missing individual resources 404 and conflicting readings 409.

## Follow an alert in the logs

While using Swagger, run `docker compose logs -f api` in a second terminal. Match `event=alert_opened` and `event=alert_closed` by `alertId`. Repeated breaches and retries do not produce more opening events. [The walkthrough](docs/user-guide.md#check-the-logs) shows an example.

## Where to look in the code

- [MonitoringService.record](src/main/java/dev/monitoring/service/MonitoringService.java) saves the reading and evaluates all matching rules in one database transaction.
- [Domain records](src/main/java/dev/monitoring/domain) implement comparisons, retry detection and alert snapshots. [Repositories](src/main/java/dev/monitoring/repository) own all SQL.
- [The database schema](src/main/resources/schema.sql) enforces one open alert per rule while preserving history.
- [API security](src/main/java/dev/monitoring/config/ApiSecurity.java) separates operator and device permissions. Swagger UI and the [OpenAPI schema](http://127.0.0.1:8080/v3/api-docs) are readable without credentials.
- [HTTP tests](src/test/java/dev/monitoring) cover management, authorization, input validation, thresholds, concurrency, retries and recovery. [Transaction tests](src/test/java/dev/monitoring/AlertTransactionTest.java) force a database error to verify rollback and check which events reach the logs.

This is a single-instance local application. Operators query alerts through the API. The [architecture guide](docs/architecture.md) covers persistence, credentials and production considerations.
