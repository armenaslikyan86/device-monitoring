# Device monitoring and alerts

[![Verify](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml/badge.svg)](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml)

A Spring Boot API that registers devices, accepts measurements and opens or closes alerts as readings cross operator-defined thresholds. Operators can query open alerts and their history.

## Run the warehouse demo

Use **JDK 21**. The Maven wrapper downloads dependencies on the first run. On Windows, use `mvnw.cmd` in place of `./mvnw`.

```sh
./mvnw -q -Dtest=WarehouseDemoTest test
```

The [demo](src/test/java/dev/monitoring/WarehouseDemoTest.java) starts the application on a random loopback port with a fresh in-memory H2 database. It calls the HTTP API with separate operator and sensor credentials, checks the responses and shuts down. Both lines should show the same alert ID.

```text
Registered Warehouse-A Temp Sensor in Building 3
Watching temperature > 80.0 (HIGH)
87.3 -> OPEN    <alert-id> at 2026-03-20T10:15:00Z
75.0 -> CLOSED  <alert-id> at 2026-03-20T10:15:30Z
```

Run **`./mvnw clean verify`** for the full suite and executable JAR. The [HTTP tests](src/test/java/dev/monitoring) cover management, authorization, validation, all three comparisons, independent rules, retries, concurrent submissions and alert history.

## Run the API locally

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
./mvnw spring-boot:run
```

The server listens on `http://127.0.0.1:8080`. H2 saves data under `./data/` across restarts. Stop with Ctrl+C. The operator token must be set at startup and contain 32–128 URL-safe letters, digits, underscores or hyphens. Generate a random value and keep it private.

### Try it with curl

For an interactive demo in one Bash or Zsh terminal, first build with `./mvnw clean verify` and stop any foreground server. Start the JAR in the background so the server and requests share the same token.

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
java -jar target/device-monitoring-1.0.0.jar &
server_pid=$!
```

Wait for `Started MonitoringApplication`, then run the following in that terminal. These commands use curl and jq. Each run registers a new device.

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

Stop this background server and clear the credentials when finished.

```sh
kill "$server_pid"
unset OPERATOR_TOKEN registration device_token server_pid
```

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
