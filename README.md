# Device monitoring and alerts

[![Verify](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml/badge.svg)](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml)

A Spring Boot API that registers devices, accepts measurements and opens or closes alerts as readings cross operator-defined thresholds. Operators can query open alerts and their history.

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

For a running server, generate a private operator token in your terminal and start the API. In Bash or Zsh, run

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
docker compose up --build -d api
docker compose logs -f api
```

In Windows PowerShell, use `$env:OPERATOR_TOKEN = [guid]::NewGuid().ToString("N")` instead of the export line. The Docker commands are the same.

After `Started MonitoringApplication`, press Ctrl+C to leave the log viewer. The API stays available at `http://127.0.0.1:8080/api`. Use the [curl walkthrough](#try-it-with-curl) in the same terminal. The operator token is required at runtime and never goes into the image.

Run `docker compose down` to stop the API. The named volume keeps the H2 database when the container is replaced. The demo uses separate, temporary data.

## Run without Docker

Use JDK 21 and the included Maven wrapper. On Windows, use `mvnw.cmd` in place of `./mvnw`.

| Command | Purpose |
| --- | --- |
| `./mvnw -q -Dtest=WarehouseDemoTest test` | Run the warehouse demo |
| `./mvnw clean verify` | Run the [HTTP tests](src/test/java/dev/monitoring) and build the executable JAR |
| `./mvnw spring-boot:run` | Run the API after setting `OPERATOR_TOKEN` as above |

The local server uses the same address and saves data in `./data/`. Run one server at a time.

## Try it with curl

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

## How alerts work

- [Monitoring.record](src/main/java/dev/monitoring/Monitoring.java) locks the device row, stores the reading and evaluates each enabled rule for that device and exact metric name in one transaction. Rule changes and deactivation take the same lock. Different devices can report independently.
- A breach opens one alert per rule. Further breaches keep its original value, severity and opening time. Recovery closes it. A later breach creates a new alert. The [schema](src/main/resources/schema.sql) enforces uniqueness for open alerts. Closed alerts have a null open-rule key, so history can grow.
- Measurements and thresholds use decimal comparison with up to 18 integer and 9 fractional digits. Numeric equality treats `80` and `80.0` as equal.
- Supply an ISO 8601 timestamp with a UTC offset. Reading time determines opening and recovery. Future times are rejected. For each device and metric, repeating the latest timestamp and value succeeds without new writes. Older readings and conflicting values at the same timestamp return 409.
- Threshold, operator and severity edits apply on the next reading. Disabling, deleting or changing the watched metric closes any open alert at server time. Deleted rules remain internally linked to their history. Inactive devices reject readings with 409.

## Security and scope

[Spring Security](src/main/java/dev/monitoring/ApiSecurity.java) checks opaque bearer tokens locally. Registration returns the device token once. Only its SHA-256 digest is stored. The token identifies the sender, so the measurement body has no device ID. The API uses no login cookies or server sessions.

This is a single-instance local application. Operators read alerts through the API. There is no external delivery service. The shared operator credential and long-lived device tokens are demo choices. Before network deployment, use HTTPS, individual operator identities, credential rotation and rate limits. A shared identity provider could issue short-lived access tokens if several services needed to verify the same identities.
