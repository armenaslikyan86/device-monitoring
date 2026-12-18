# From a new device to a closed alert

[Quick start](../README.md) · [Product context](product-context.md) · [Architecture](architecture.md)

The example uses a warehouse sensor with a temperature limit of 80. A reading of 87.3 opens a HIGH alert. A later reading of 75 closes it.

## 1. Start the API

If the API is already running, skip to [authorization](#2-authorize-the-operator). Otherwise, start Docker and run these commands from the project root.

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
docker compose up --build -d api
docker compose logs -f api
```

When `Started MonitoringApplication` appears, press Ctrl+C to leave the logs. Keep this terminal open.

## 2. Authorize the operator

1. Run `printf %s "$OPERATOR_TOKEN" | pbcopy` in the same terminal.
2. Open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) and click **Authorize**.
3. Paste the token under **operator**, click **Authorize**, then **Close**. Leave **device** empty.

Swagger clears authorization on reload. Keep generated curl commands and registration responses private because they contain tokens.

## 3. Register a device

Under **Devices**, open `POST /api/devices`. Click **Try it out**, keep the Warehouse-A Temp Sensor example and click **Execute**.

Copy these two values from the **201** response without the quotes.

| Value | Where it goes |
| --- | --- |
| `device.id` | The `deviceId` field in rule and history requests |
| `deviceToken` | The **device** authorization field for sending readings |

Registration returns the device token only once. Store it securely. If you lose the token, deactivate the old device and register a replacement.

## 4. Create the rule

Under **Alert rules**, run `POST /api/devices/{deviceId}/rules` with the device ID and the prefilled body.

```json
{
  "metricName": "temperature",
  "operator": "GREATER_THAN",
  "threshold": 80.0,
  "severity": "HIGH",
  "enabled": true
}
```

The **201** response includes the rule ID. The rule takes effect on the next reading.

## 5. Trigger the alert

Open **Authorize** again. Under **device**, paste the `deviceToken`, click **Authorize**, then **Close**. Keep the operator authorized too. Swagger selects the correct token for each operation.

Under **Metrics**, run `POST /api/metrics`. The device token identifies the sensor.

```json
{"metricName":"temperature","value":87.3,"timestamp":"2026-03-20T10:15:00Z"}
```

The API returns **204** with an empty body. Under **Alerts**, run `GET /api/alerts` with the device ID and `status=OPEN`. Look for one HIGH alert with `triggerValue=87.3` and `closedAt=null`. Keep its `id`.

## 6. Confirm recovery

Send a second reading to `POST /api/metrics` with a later timestamp.

```json
{"metricName":"temperature","value":75.0,"timestamp":"2026-03-20T10:15:30Z"}
```

After the **204** response, repeat `GET /api/alerts` for the same device.

- `status=OPEN` returns `[]`.
- `status=CLOSED` returns the same alert ID. The trigger value stays at 87.3 and `closedAt` is 10:15:30 UTC.

Use `GET /api/devices/{deviceId}/metrics` to see both readings.

### Check the logs

Run `docker compose logs --tail=30 -f api` in the project folder. Match the two events by `alertId`. IDs are shortened here.

```text
event=alert_opened deviceId=d1 ruleId=r1 alertId=a1 severity=HIGH
event=alert_closed deviceId=d1 ruleId=r1 alertId=a1
```

Logs show when the server processed each reading. The API shows when the sensor took it. Press Ctrl+C to leave the logs.

## 7. Manage the rule and stop the API

A later reading above the threshold opens a new alert. To edit the rule, use **PUT /api/devices/{deviceId}/rules/{id}** with the device and rule IDs and the complete rule body. Set `enabled` to false to stop evaluation. Deactivating a device stops further submissions permanently.

Close Swagger and run the following commands in the original terminal. Docker keeps the database in a named volume.

```sh
docker compose down
unset OPERATOR_TOKEN
```

If your clipboard still holds a token, clear it with `printf '' | pbcopy`.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Swagger does not load | Run `docker compose ps` and `docker compose logs api`. Check the operator token was set before startup and port 8080 is free. |
| 400 | Check the request body and enum spelling. The timestamp can be at most 30 seconds ahead of the server. |
| 401 | Authorize again with the raw token. Omit the word `Bearer`. A new operator token requires recreating the API container. |
| 403 | Verify which token you pasted. Only the device can submit metrics. All reads and management calls use the operator token. |
| 404 | Check the device ID first. If the device exists, check that the rule belongs to it. |
| 409 | Check that the device is active. For a new reading, use a timestamp later than the last reading for that device and metric. |
| No open alert | Check the device ID, exact metric name, enabled flag and threshold. A reading of exactly 80 does not exceed 80. |
