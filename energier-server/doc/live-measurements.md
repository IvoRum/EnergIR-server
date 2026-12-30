# Live electrical measurement API

This is a request/reply queue over the edge's existing outbound authenticated
connection. It does not expose an edge port and never calls an arbitrary URL.
All operations resolve the authenticated user's company using `CompanyService`
and the existing optional `X-Company-Code` selection. The edge account needs
access to the meter's company, as for historical sync.

| Operation | Route | Response |
| --- | --- | --- |
| Request a fresh reading | `POST /api/v1/meters/{meterId}/live-measurements` | 202, command |
| Poll that request | `GET /api/v1/meters/{meterId}/live-measurements/{id}` | 200, command |
| Edge claims one request | `POST /api/v1/live-measurements/edge/{edgeId}/claim` | 200, command, or 204 |
| Edge submits result | `PUT /api/v1/live-measurements/edge/{edgeId}/{id}` | 200, completed/failed command |

Command fields: `id` (UUID), `meterId`, `edgeMeterId` (local primary key, not
Modbus address), `address`, `status`, `requestedOn`, `expiresOn`, `measurement`,
`error`. Status is PENDING → READING → COMPLETED/FAILED, or TIMEOUT for an open
request older than 60 seconds. Only COMPLETED carries a measurement. Dates use
the application's standard Instant serialization (epoch seconds or ISO).

Completion body:

```json
{
  "edgeMeterId": 42,
  "measurement": {
    "measuredOn": "2026-12-30T08:00:01Z",
    "completedOn": "2026-12-30T08:00:02Z",
    "voltageL1L2": 400.25, "voltageL2L3": 399.5, "voltageL3L1": 401.75,
    "currentL1": 10.5, "currentL2": 20.25, "currentL3": 30.75, "currentN": 1.25,
    "activePowerL1Kw": 1.5, "activePowerL2Kw": 2.5, "activePowerL3Kw": -0.5,
    "totalActivePowerKw": 3.5, "totalPowerFactor": 0.95,
    "averageImportPowerKw": 12.5
  }
}
```

Alternatively send `{"edgeMeterId":42,"error":"METER_READ_FAILED"}`. Error
text is sanitised. All numeric snapshot fields and both timestamps are required.
Reject missing/nonfinite values, negative RMS current/voltage, PF outside [-1,1],
measurements predating the request or in the future (5-second skew allowance).
Keep both clocks NTP-synchronised. Negative active power and measured zero work.

Power is **already kW**, converted once on the Python edge. Do not divide again
and do not apply the historical usage coefficient. Reg. 69 is the meter's total
PF, not an arithmetic phase average or necessarily displacement cos φ. Reg. 501
is cumulated average import power, not instantaneous power.

Meter row locks coalesce concurrent open requests; queue row locks serialize
claims and completions. A completed result cannot be overwritten. Requests and
polling are tenant/meter scoped; completion also verifies edge/local meter IDs.
Inactive/archived meters cannot start a reading. Expired commands cannot be
claimed or completed. No consumption/history records are created or changed.

## Deployment

Deploy Java first, Python second, interface last. The existing Hibernate
`ddl-auto=update` creates `live_measurement_request` with its queue indexes and
meter FK (cascade on meter deletion). If schema updates are managed separately,
create the matching entity table/indexes before enabling the feature. Retain
requests according to the installation's normal database retention policy.
Historical sync and existing endpoints are unchanged.

Tests: `./gradlew test` (Java 17/21). `LiveMeasurementTests` covers the HTTP
contract, tenant/meter/edge isolation, invalid and stale samples, expiration,
no duplicate coefficient/kW conversion, failure, refresh and deletion.
