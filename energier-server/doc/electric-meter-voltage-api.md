# Electric meter voltage API

Voltage samples from an electric meter are stored **exactly as the edge device
sends them** and returned exactly as stored. The server performs no scaling,
coefficient, rounding, unit conversion or other calculation.

All values are **volts (V)**. The source of truth is
`energir.electric_meter_voltage_reading`.

## Data model

| Field | Type | Notes |
|---|---|---|
| `id` | long | |
| `meterId` | integer | resolved from `edgeId` + `edgeMeterId` on ingestion |
| `voltageL1` | double | phase L1, exactly as received |
| `voltageL2` | double | phase L2, exactly as received |
| `voltageL3` | double | phase L3, exactly as received |
| `unit` | string | always `V` |
| `createdOn` | instant | reading timestamp; defaults to the server time when omitted |

A meter and timestamp pair is unique. If the edge retries the same sample, the
existing row is returned (idempotent), not duplicated.

## Receiving API — functionality

### Purpose

Records **one voltage sample per request** from an edge device. This is the only
write path for voltage data; the query APIs only read what this endpoint stored.

### Endpoint and authentication

| | |
|---|---|
| Method | `POST` |
| Path | `/api/v1/readings/voltage` |
| Content-Type | `application/json` |
| Auth | `Authorization: Bearer <token>` (same JWT as the other edge endpoints) |
| Success status | `201 Created` |

### Request fields

| Field | Required | Description |
|---|---|---|
| `edgeId` | yes | Edge device identifier registered on the meter |
| `edgeMeterId` | yes | Meter number inside that edge device |
| `voltageL1` | yes | Phase L1 voltage in volts |
| `voltageL2` | yes | Phase L2 voltage in volts |
| `voltageL3` | yes | Phase L3 voltage in volts |
| `createdOn` | no | Reading timestamp; defaults to the server time |

`l1`/`l2`/`l3` and `voltage_l1`/`voltage_l2`/`voltage_l3` are accepted as
aliases for the three phase fields. The canonical names in responses are
`voltageL1`/`voltageL2`/`voltageL3`.

### Processing sequence

1. Authenticate the request.
2. Resolve the electric meter from `(edgeId, edgeMeterId)`. If no meter is
   registered for that pair, return `404`.
3. Validate that all three phase values are present and finite. There is **no
   voltage range check** and no phase correction.
4. Use `createdOn` as received, or the current instant when it is omitted.
5. Check `(meterId, createdOn)`. If a sample already exists, return it as-is and
   do not insert another row.
6. Insert the row with the three values unchanged. The unique constraint on
   `(meter_id, created_on)` is the final guard if two requests race; the loser
   returns the existing row.
7. If a device row exists for `(company, edgeId)`, mark it online and set
   `lastSeen` to now. This is the only side effect.
8. Return `201 Created` with the stored sample.

### Storage semantics

- `voltageL1`, `voltageL2`, `voltageL3` are written as the exact `double` values
  received. No rounding, scaling, coefficient, unit conversion, delta or other
  calculation is applied.
- Voltage data is independent of energy readings, usage and cost. This endpoint
  does not create or modify an energy reading.
- `unit` is not stored; the response always reports `V`.
- There is at most one row per meter and timestamp.

### Retries and idempotency

The edge may safely retry a request after a timeout. The same meter and
timestamp returns the already stored sample (`201`) without duplicating data.
The first stored sample wins; a retry with different values for the same
timestamp does not overwrite it.

### Request example

```json
{
  "edgeId": "edge-1",
  "edgeMeterId": 42,
  "voltageL1": 230.1,
  "voltageL2": 231.4,
  "voltageL3": 229.8,
  "createdOn": "2026-12-01T10:15:30Z"
}
```

```bash
curl -X POST http://localhost:8080/api/v1/readings/voltage \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "edgeId": "edge-1",
    "edgeMeterId": 42,
    "voltageL1": 230.1,
    "voltageL2": 231.4,
    "voltageL3": 229.8,
    "createdOn": "2026-12-01T10:15:30Z"
  }'
```

### Response

```json
{
  "id": 501,
  "meterId": 7,
  "voltageL1": 230.1,
  "voltageL2": 231.4,
  "voltageL3": 229.8,
  "unit": "V",
  "createdOn": "2026-12-01T10:15:30Z"
}
```

| Field | Meaning |
|---|---|
| `id` | stored sample id |
| `meterId` | server meter id resolved from the edge pair |
| `voltageL1/2/3` | the values exactly as stored |
| `unit` | always `V` |
| `createdOn` | stored timestamp |

### Errors

| Status | Cause |
|---|---|
| `400` | a voltage value is missing or not a finite number |
| `401` | missing/expired token |
| `403` | token is valid but the request is not authorized |
| `404` | no meter is registered for `(edgeId, edgeMeterId)` |
| `500` | unexpected server failure |

### What this API does not do

- Does not apply the meter coefficient.
- Does not calculate averages, min/max, deltas or statistics.
- Does not convert units or round values.
- Does not create meters or companies.
- Does not update an existing sample when a duplicate timestamp is retried.

After ingestion, use the query APIs below to read the raw samples.

## Query APIs

Both query endpoints are company-scoped: the meter must belong to the
authenticated user's company, otherwise `404` is returned.

### `GET /api/v1/meters/{meterId}/voltage-readings`

Unpaginated list, useful for a chart or the latest values.

| Query param | Default | Description |
|---|---|---|
| `from` | epoch | ISO-8601 instant, inclusive |
| `to` | now + 1 day | ISO-8601 instant, exclusive |
| `limit` | `100` | 1–1000 |
| `order` | `desc` | `asc` or `desc` by `createdOn`, then `id` |

```json
[
  {
    "id": 501,
    "meterId": 7,
    "voltageL1": 230.1,
    "voltageL2": 231.4,
    "voltageL3": 229.8,
    "unit": "V",
    "createdOn": "2026-12-01T10:15:30Z"
  }
]
```

### `GET /api/v1/meters/{meterId}/voltage-readings/page`

Paginated form for reports and statistics. Same `from`/`to`/`order` parameters
plus:

| Query param | Default | Description |
|---|---|---|
| `page` | `0` | zero-based page number |
| `size` | `100` | 1–1000 |

```json
{
  "content": [
    {
      "id": 501,
      "meterId": 7,
      "voltageL1": 230.1,
      "voltageL2": 231.4,
      "voltageL3": 229.8,
      "unit": "V",
      "createdOn": "2026-12-01T10:15:30Z"
    }
  ],
  "page": 0,
  "size": 100,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

`totalElements`/`totalPages` and the `first`/`last` flags let a report page
through the period and show correct counters. The values themselves are never
aggregated or altered by the server; any min/max/average statistics are computed
by the client from the returned samples.

## Reports and statistics

Use the page endpoint with `from` and `to`:

```
GET /api/v1/meters/7/voltage-readings/page
    ?from=2026-11-01T00:00:00Z
    &to=2026-12-01T00:00:00Z
    &page=0
    &size=500
    &order=asc
```

The content is the raw `voltageL1/2/3` samples in the requested order.
