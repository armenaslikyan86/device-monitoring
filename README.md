# Device monitoring and alerts

[![Verify](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml/badge.svg)](https://github.com/armenaslikyan86/device-monitoring/actions/workflows/verify.yml)

Spring Boot API for monitoring devices. Each reading can open or close an alert. A rule can have only one open alert at a time.

[Swagger guide](docs/user-guide.md) · [Alert rules](docs/product-context.md) · [Architecture](docs/architecture.md) · [Database schema](docs/architecture.md#database-relationships) · [Production and scalability](docs/architecture.md#production-and-scalability)

## Run with Docker

Run from the project root with Docker Compose v2 or later.

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
docker compose up --build -d api
docker compose logs -f api
```

Once you see `Started MonitoringApplication`, press Ctrl+C to leave the logs. The API keeps running. Open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) and [authorize the operator](docs/user-guide.md#2-authorize-the-operator), or run the [curl example](#try-it-with-curl) in the same terminal.

Stop the API with `docker compose down`. The database stays in the Docker volume.

## Run without Docker

With JDK 21 installed, run the tests and start the API using the Maven wrapper.

```sh
./mvnw clean verify
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
./mvnw spring-boot:run
```

Both options use port 8080. The local Java process stores data in `./data/`. Press Ctrl+C to stop it.

## Try it with curl

<details>
<summary>Register a sensor, configure a rule and check alert history</summary>

Run this in the terminal where you started Docker Compose. It requires `curl` and `jq`. Each run registers a new device.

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
id=$(printf '%s' "$registration" | jq -er '.device.id')
device_token=$(printf '%s' "$registration" | jq -er '.deviceToken')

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

The two alert queries should return the same alert ID. The first shows `OPEN` at 87.3. The second shows `CLOSED` with the original trigger value.

Run `unset registration device_token OPERATOR_TOKEN` to clear the credentials from the shell.

</details>

## API reference

All paths start with `/api`. Send JSON and `Authorization: Bearer <token>`. Only metric submission uses a device token. All other requests use the operator token.

| Method | Path | Behavior |
| --- | --- | --- |
| POST, GET | `/devices` | Register an active device or list devices |
| GET, PUT | `/devices/{id}` | Read or replace name, type, location and optional attributes |
| POST | `/devices/{id}/deactivate` | Mark inactive and close open alerts |
| POST, GET | `/devices/{id}/rules` | Create or list rules for the device |
| GET, PUT, DELETE | `/devices/{id}/rules/{id}` | Read, replace or delete a rule |
| POST | `/metrics` | Record a measurement for the authenticated device |
| GET | `/devices/{id}/metrics` | Read measurements, newest first |
| GET | `/alerts` | List alerts, optionally filtered by `deviceId` and `status=OPEN` or `CLOSED` |

Lists accept `limit` (default 50, maximum 200) and `offset` (default 0). PUT takes the same fields as creation. Device types are free text. Rule operators are `GREATER_THAN`, `LESS_THAN` and `EQUALS`. Severities are `LOW`, `MEDIUM`, `HIGH` and `CRITICAL`.

Listing rules or readings for an unknown device returns 404. An existing device with no results returns 200 and `[]`. Device clocks can be up to 30 seconds ahead of the server.

Creation returns 201. Successful ingestion, deactivation and deletion return 204. Invalid input returns 400, missing or invalid credentials 401, insufficient permission 403, missing individual resources 404 and conflicting readings 409.

## Tests

`./mvnw clean verify` runs the [unit and integration tests](src/test/java/dev/monitoring). The Docker build runs the same suite.

- [AlertLifecycleTest](src/test/java/dev/monitoring/AlertLifecycleTest.java) checks that a reading of 87.3 opens an alert and a reading of 75 closes the same alert.
- [AlertTransactionTest](src/test/java/dev/monitoring/AlertTransactionTest.java) forces a database error and checks that the transaction rolls back without logging a successful alert.
