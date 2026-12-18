# Devices, readings and alerts

[Quick start](../README.md) · [User guide](user-guide.md) · [Architecture](architecture.md)

The API evaluates each reading before responding. Operators poll `GET /api/alerts` for open alerts and past incidents. The application does not send external notifications.

## Domain model

| Concept | Meaning | Warehouse example |
| --- | --- | --- |
| Device | A registered physical unit with a name, type, location, optional attributes and status | Warehouse-A Temp Sensor in Building 3 |
| Metric | One numeric observation from one device at a particular time | `temperature = 87.3` at 10:15 UTC |
| Rule | An enabled or disabled comparison for one device and metric name | Open a HIGH alert when temperature exceeds 80 |
| Alert | One continuous incident for a rule, with the original trigger value and severity | Open at 10:15, recovered at 10:16 |

Each device can report several metrics. Several rules may watch the same metric independently. The sender's token identifies the device. A reading only affects enabled rules on that device with the exact, case-sensitive metric name.

See the [database diagram](architecture.md#database-relationships) for the primary keys and the links between these four tables.

## Alert lifecycle

With `temperature GREATER_THAN 80`, a reading of exactly 80 closes an open alert. All times are UTC.

| Time | Reading | Effect | Active alerts |
| --- | ---: | --- | ---: |
| 10:14 | 75 | No incident | 0 |
| 10:15 | 87.3 | Open A with trigger value 87.3 | 1 |
| 10:15:30 | 91 | Keep A open with its original value | 1 |
| 10:16 | 80 | Close A | 0 |
| 10:17 | 85 | Open B and retain A in history | 1 |

`LESS_THAN` is also strict. `EQUALS` compares numeric values, so 80 and 80.0 match. Values and thresholds support up to 18 integer digits and 9 fractional digits. Available severities are LOW, MEDIUM, HIGH and CRITICAL.

## Retries and configuration changes

- **Ordering.** Each device and metric has an independent timeline. Retrying the latest timestamp and value succeeds without another write. A conflicting value at that time or an older reading returns 409.
- **Clock skew.** The API accepts timestamps up to 30 seconds ahead of the server and keeps the device’s original time. Anything further ahead returns 400. If a device adjusts its clock backwards, older readings still return 409.
- **Rule edits.** Changing a threshold, operator or severity affects evaluation on the next reading. The severity and value of an existing incident stay as recorded. Enabling a rule does not replay previous readings.
- **Closing incidents.** Recovery uses measurement time. Disabling a rule, changing its metric, deleting it or deactivating its device closes outstanding alerts at server time or the alert’s opening time, whichever is later. Deleted rules disappear from management endpoints while their alerts remain readable.
- **Deactivation.** A new device is ACTIVE. Deactivation is idempotent. An INACTIVE device stays visible and retains its history. Further submissions return 409. There is no automatic inactivity timer or reactivation endpoint.
