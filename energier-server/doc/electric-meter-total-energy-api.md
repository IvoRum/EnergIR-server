# Electric meter total energy API

`GET /api/v1/meters/total-energy` returns up to three things:

1. **Latest usage snapshot** (the root fields) — the Total Energy card.
2. **Calendar-month totals and cost** (the `monthly` object).
3. **Explicit range totals** (the `period` object) — only when `from` and `to`
   are supplied. This is what the System Overview period selector uses.

Both the monthly and period sections use the same main-meter rule:

1. If the company has a **main electric meter** (and it is not archived), only
   that meter is used.
2. If there is no main meter, every active meter is used and the values are
   summed.
3. A meter's **coefficient is applied** to its usage before summing. For the
   latest snapshot, the root `coefficient` field shows the main meter's
   coefficient (null when summing).

Archived meters are ignored.

## Latest usage (root fields)

This is the value for the Total Energy card: the main meter's latest reading
usage (× coefficient), or the sum of every active meter's latest reading usage.

```json
{
  "source": "main",
  "meterId": 1,
  "meterCount": 1,
  "coefficient": 1.2,
  "lastReadingOn": "2026-11-29T10:00:00Z",
  "usage": {
    "totalActiveEnergyImportTariff1": 1240.0,
    "totalActiveEnergyImportTariff2": 0.0,
    "totalActiveEnergyExportTariff1": 0.0,
    "totalActiveEnergyExportTariff2": 0.0,
    "totalReactiveEnergyImportTariff1": 0.0,
    "totalReactiveEnergyImportTariff2": 0.0,
    "totalReactiveEnergyExportTariff1": 0.0,
    "totalReactiveEnergyExportTariff2": 0.0,
    "totalApparentEnergyTariff1": 0.0,
    "totalApparentEnergyTariff2": 0.0
  },
  "totalActiveImport": 1240.0,
  "totalKwh": 1.24,
  "unit": "kWh",
  "monthly": { "...": "see below" }
}
```

| Field | Meaning |
|---|---|
| `source` | `main` or `sum` |
| `meterId` | the main meter id, or `null` when summing |
| `meterCount` | meters that contributed a latest reading |
| `coefficient` | main meter's coefficient, or `null` when summing |
| `lastReadingOn` | most recent contributing reading |
| `usage` | latest usage in watts, coefficients applied |
| `totalActiveImport` | `usage.totalActiveEnergyImportTariff1 + usage.totalActiveEnergyImportTariff2` |
| `totalKwh` | `totalActiveImport / 1000`, rounded to 3 decimals |

## Monthly totals and cost (`monthly`)

Query params `year` and `month` (both optional, default current month) select
the month for this section only.

For each day of the month the daily total is the main meter's usage (or the sum
of active meters); the daily totals are summed into the monthly total, then
multiplied by that month's electricity unit price.

```json
"monthly": {
  "year": 2026,
  "month": 11,
  "meterCount": 1,
  "lastReadingOn": "2026-11-29T10:00:00Z",
  "daily": [
    {
      "date": "2026-11-01",
      "usage": { "...": "10 usage fields" },
      "totalActiveImport": 12345.6,
      "totalKwh": 12.346
    }
  ],
  "usage": { "...": "monthly totals, 10 fields" },
  "totalActiveImport": 345678.9,
  "totalKwh": 345.679,
  "unitPrice": 0.2500,
  "cost": 86.42
}
```

- Every day of the month is present; days without readings are zero.
- Usage is assigned to the day of the reading that closes the interval.
- `unitPrice` is the `electricity` row for that `(year, month)`; `cost`
  is `monthly.totalKwh × unitPrice` rounded to 2 decimals.
- If no electricity price is configured, `unitPrice` and `cost` are `null`.
- If a main meter exists but has no readings, totals are zero (no fallback to
  summing the other meters).

## Explicit range totals (`period`)

Query params `from` and `to` (ISO-8601 instants) select an explicit
`[from, to)` range. Both are required together. The range may not exceed
3660 days (ten years).

```json
"period": {
  "from": "2026-11-01T00:00:00Z",
  "to": "2026-12-01T00:00:00Z",
  "meterCount": 1,
  "lastReadingOn": "2026-11-29T10:00:00Z",
  "daily": [
    {
      "date": "2026-11-01",
      "usage": { "...": "10 usage fields" },
      "totalActiveImport": 12345.6,
      "totalKwh": 12.346
    }
  ],
  "usage": { "...": "range totals, 10 fields" },
  "totalActiveImport": 345678.9,
  "totalKwh": 345.679
}
```

- Every calendar day covered by the range is present; days without readings
  are zero.
- Usage is assigned to the day of the reading that closes the interval.
- Coefficients are applied exactly like the monthly section.
- The `monthly` object is omitted when a range is requested; `period` is
  omitted when no range is requested.
