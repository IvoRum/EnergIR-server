# Electric meter total energy API

`Total Energy` is the consumption for a **calendar month**, calculated day by
day:

1. For each day, the daily total is the **main electric meter's** usage if the
   company has a main meter (and it is not archived).
2. If there is no main meter, the daily total is the **sum of every active
   meter's** usage for that day.
3. The daily totals are summed into the monthly total.
4. The monthly total (active import, kWh) is multiplied by the electricity
   unit price for that month, from `energir.utility_cost`.

Usage is assigned to the day of the reading that closes the interval, matching
`weeklyConsumption`. Archived meters are ignored. A meter's coefficient is
applied before the total is built.

If a main meter exists but has no readings in the month, the total is zero — the
server does **not** fall back to summing the other meters.

## `GET /api/v1/meters/total-energy`

| Query param | Required | Description |
|---|---|---|
| `year` | no | calendar year (1900–2100); defaults to the current year |
| `month` | no | 1–12; defaults to the current month |

Company-scoped and authenticated like the other meter endpoints.

```json
{
  "year": 2026,
  "month": 11,
  "source": "main",
  "meterId": 1,
  "meterCount": 1,
  "lastReadingOn": "2026-11-29T10:00:00Z",
  "daily": [
    {
      "date": "2026-11-01",
      "totalActiveImport": 12345.6,
      "totalKwh": 12.346,
      "usage": {
        "totalActiveEnergyImportTariff1": 12345.6,
        "totalActiveEnergyImportTariff2": 0.0,
        "totalActiveEnergyExportTariff1": 0.0,
        "totalActiveEnergyExportTariff2": 0.0,
        "totalReactiveEnergyImportTariff1": 0.0,
        "totalReactiveEnergyImportTariff2": 0.0,
        "totalReactiveEnergyExportTariff1": 0.0,
        "totalReactiveEnergyExportTariff2": 0.0,
        "totalApparentEnergyTariff1": 0.0,
        "totalApparentEnergyTariff2": 0.0
      }
    }
  ],
  "usage": {
    "totalActiveEnergyImportTariff1": 345678.9,
    "totalActiveEnergyImportTariff2": 0.0,
    "...": "same 10 fields, summed over the month"
  },
  "totalActiveImport": 345678.9,
  "totalKwh": 345.679,
  "unit": "kWh",
  "unitPrice": 0.2500,
  "cost": 86.42
}
```

| Field | Meaning |
|---|---|
| `source` | `main` or `sum` (which rule produced the daily totals) |
| `meterId` | the main meter id, or `null` for a sum |
| `meterCount` | meters that contributed readings this month |
| `lastReadingOn` | most recent contributing reading, or `null` |
| `daily` | one entry per calendar day; days without readings are all zeros |
| `usage` | monthly usage in watt-like stored units, with coefficients applied |
| `totalActiveImport` | `usage.totalActiveEnergyImportTariff1 + usage.totalActiveEnergyImportTariff2` in watts |
| `totalKwh` | `totalActiveImport / 1000`, rounded to 3 decimals |
| `unit` | always `kWh` |
| `unitPrice` | electricity price per kWh for the month, or `null` if no cost row exists |
| `cost` | `totalKwh × unitPrice`, rounded to 2 decimals, or `null` without a price |

The unit price is the `electricity` row for the same `(year, month)` created via
`/api/v1/utility-costs`. If it is missing, energy is still returned and the
cost fields stay `null` instead of failing the request.

Daily and monthly `usage` values are in the same watt-like units as the rest of
the electric API; use `totalKwh` (or `totalActiveImport / 1000`) for display.
