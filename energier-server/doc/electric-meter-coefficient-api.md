# Electric meter coefficient API

Each electric meter can have an optional **coefficient** that is applied to the
usage the server returns. It is a plain multiplier (for example a transformer
or CT ratio): when a coefficient is set, every usage value sent to the client is

```text
reported usage = calculated usage × coefficient
```

`coefficient` is `null` by default. When it is null, usage is returned unchanged
(the equation above is not applied).

## What the coefficient affects

| Response field | Multiplied? |
|---|---|
| `usage.*` on reading responses (`GET /api/v1/meters/{id}/readings`, `latestReading`) | yes |
| `usage.*` in `GET /api/v1/reports` energy readings | yes |
| `dailyAverage` and `weeklyConsumption[].consumption` on `GET /api/v1/meters` | yes |
| Cumulative reading counters (`totalActiveEnergyImportTariff1`, …) | no |

Usage rows are still stored raw in `energir.electric_meter_energy_usage_data`.
The coefficient is applied when the value is rendered, so changing or removing
it immediately changes the numbers returned for existing readings.

Multiplied values are rounded to 6 decimals.

`GET /api/v1/meters` and `GET /api/v1/meters/{id}` now include the coefficient:

```json
{
  "id": 1,
  "name": "Main Meter",
  "coefficient": 1.2,
  "...": "…"
}
```

## Endpoints

All endpoints are scoped to the authenticated user's company. They all return
the full updated meter object.

### `POST /api/v1/meters/{id}/coefficient`

Adds a coefficient (also works if one is already stored, replacing it).

```bash
curl -X POST http://localhost:8080/api/v1/meters/1/coefficient \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"coefficient": 1.2}'
```

### `PUT /api/v1/meters/{id}/coefficient`

Edits the coefficient. Same body and response as `POST`.

```json
{ "coefficient": 40 }
```

### `DELETE /api/v1/meters/{id}/coefficient`

Removes the coefficient (sets it back to null). Usage is then returned
unchanged. Responds `200` with the updated meter.

## Validation

- `coefficient` is required and must be a finite number **greater than zero**;
  anything else returns `400 Bad Request`.
- Unknown meter ids (or meters of another company) return `404`.

## Editing a reading with a coefficient set

Usage validation on
`PUT /api/v1/meters/{meterId}/readings/{readingId}` uses the same multiplier:

```text
expected usage = max(0, new reading - previous reading) × coefficient
```

So the client should submit the coefficient-adjusted usage it is shown, not the
raw counter difference. When the meter has no coefficient this is the same rule
as before.
