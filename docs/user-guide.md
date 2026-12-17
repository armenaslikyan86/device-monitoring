# From a new device to a closed alert

[Quick start](../README.md) · [Product context](product-context.md) · [Architecture](architecture.md)

Use Docker and a browser to register a temperature sensor, set a threshold and watch it recover. The example uses the live API and saves data. For an automatic run that leaves no data behind, use `docker compose run --rm --build demo` instead.

## 1. Start the API

Open a terminal in the directory containing `compose.yaml`. Start Docker first. Use the commands for your shell.

**macOS or Linux with Bash or Zsh**

```sh
export OPERATOR_TOKEN="$(openssl rand -hex 32)"
docker compose up --build -d api
docker compose logs -f api
```

**Windows PowerShell**

```powershell
$env:OPERATOR_TOKEN = [guid]::NewGuid().ToString("N")
docker compose up --build -d api
docker compose logs -f api
```

When the logs show `Started MonitoringApplication`, press Ctrl+C to stop following the logs. The container keeps running. Keep this terminal open for the next step.

## 2. Authorize the operator

1. Open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html). The machine-readable [OpenAPI schema](http://127.0.0.1:8080/v3/api-docs) is also available.
2. Copy the operator token from that terminal. On macOS use `printf %s "$OPERATOR_TOKEN" | pbcopy`. On Windows use `Set-Clipboard -Value $env:OPERATOR_TOKEN`. On Linux with Wayland use `printf %s "$OPERATOR_TOKEN" | wl-copy`, or display it privately with `echo "$OPERATOR_TOKEN"` and copy the value.
3. Click **Authorize** at the top. Under **operator**, paste just the token, click **Authorize**, then **Close**. Leave **device** empty for now.

Use disposable credentials for a screen share. Swagger displays request headers and the registration response can contain a secret. Do not share those sections. Reloading the page clears Swagger authorization.

## 3. Register a device

Expand **Devices → POST /api/devices**. Click **Try it out**, keep the prefilled Warehouse-A Temp Sensor example and click **Execute**. Use this same pattern for each operation below. If **Execute** is already available, the operation is editable.

Under **Server response**, check for **201**. Save both values from the actual response, without the quotation marks.

| Value | Where it goes |
| --- | --- |
| `device.id` | The `deviceId` field in rule and history requests |
| `deviceToken` | The **device** authorization field for sending readings |

Registration returns the token once. If you lose it during a demo, register a fresh device and use its new ID and token together.

## 4. Create the rule

Open **Alert rules → POST /api/devices/{deviceId}/rules**. Enter the device ID and use the prefilled body.

```json
{
  "metricName": "temperature",
  "operator": "GREATER_THAN",
  "threshold": 80.0,
  "severity": "HIGH",
  "enabled": true
}
```

Expect **201**. The returned `id` identifies the rule. Creating a rule alone does not open an alert.

## 5. Trigger the alert

Open **Authorize** again. Under **device**, paste the `deviceToken`, click **Authorize**, then **Close**. Keep the operator authorized too. Swagger selects the correct token for each operation.

Run **Metrics → POST /api/metrics** with the example below. The token tells the server which device sent the reading.

```json
{"metricName":"temperature","value":87.3,"timestamp":"2026-03-20T10:15:00Z"}
```

Expect **204** with an empty body. Open **Alerts → GET /api/alerts**, enter the device ID, choose **OPEN** and execute. Expect **200** with one HIGH alert, a trigger value of 87.3 and a null `closedAt`. Note its `id`.

## 6. Confirm recovery

Return to **POST /api/metrics**. Replace the body with the following reading and execute again. Both the value and timestamp change.

```json
{"metricName":"temperature","value":75.0,"timestamp":"2026-03-20T10:15:30Z"}
```

Expect **204**. Repeat **GET /api/alerts** with the same device ID. **OPEN** should return `[]`. **CLOSED** should return the same alert ID with `closedAt` set to 10:15:30 UTC. The trigger value stays at 87.3. Use **GET /api/devices/{deviceId}/metrics** to see both measurements.

### Check the logs

With the API running, open a second terminal in the project folder and run `docker compose logs --tail=30 -f api`. Look for two lines like these, shown here with shortened IDs.

```text
event=alert_opened deviceId=d1 ruleId=r1 alertId=a1 severity=HIGH
event=alert_closed deviceId=d1 ruleId=r1 alertId=a1
```

The same `alertId` appears when a reading opens an alert and when another reading closes it. Compare it with the ID in **GET /api/alerts**. The log timestamp is when the server processed the change. The API shows the measurement times. Press Ctrl+C to stop following logs.

## 7. Finish or try another scenario

To reopen an alert, send a new breach with a later timestamp. To edit the rule, use **PUT /api/devices/{deviceId}/rules/{id}** with the device and rule IDs and the complete rule body. Set `enabled` to false to stop evaluation. Deactivate the device only after the walkthrough, as it cannot resume sending readings.

Close the Swagger tab, clear your clipboard and run `docker compose down`. Saved data stays in the named volume. Clear the terminal credential with `unset OPERATOR_TOKEN` in Bash or Zsh, or `Remove-Item Env:OPERATOR_TOKEN` in PowerShell.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Swagger does not load | Run `docker compose ps` and `docker compose logs api`. Check the operator token was set before startup and port 8080 is free. |
| 400 | Use one of the sample bodies, a timestamp in the past and the exact enum spelling. |
| 401 | Authorize again with the raw token. Omit the word `Bearer`. A new operator token requires recreating the API container. |
| 403 | Verify which token you pasted. Only the device can submit metrics. All reads and management calls use the operator token. |
| 404 | Check that the rule belongs to the device and the correct IDs are in the path. |
| 409 | Check for an inactive device or a conflicting or older reading. Use a later measurement time that is still in the past. |
| No open alert | Check the device ID, exact metric name, enabled flag and threshold. A reading of exactly 80 does not exceed 80. |
