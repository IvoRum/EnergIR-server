# Electric meter total energy API

`Total Energy` on the dashboard follows the company's main-meter rule:

1. If the company has a **main electric meter** (and it is not archived), the
   total is that meter's latest usage.
2. If there is no main meter, the total is the **sum of every active meter's
   latest usage**.

Archived meters are ignored in both cases. When a meter has a coefficient, its
usage is multiplied by the coefficient before being used in the total.

## `GET /api/v1/meters/total-energy`

Company-scoped and authenticated like the other meter endpoints.

```json
{
  "meterId": 1,
  "source": "main",
  "meterCount": 1,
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
  }
}
```

When no main meter is configured:

```json
{
  "meterId": null,
  "source": "sum",
  "meterCount": 4,
  "lastReadingOn": "2026-11-29T10:00:00Z",
  "usage": {
    "totalActiveEnergyImportTariff1": 3820.0,
    "...": "same 10 fields, summed across meters"
  }
}
```

| Field | Meaning |
|---|---|
| `meterId` | the main meter id, or `null` when the total is a sum |
| `source` | `main` or `sum` |
| `meterCount` | meters that contributed (1 for a main meter, otherwise the number of active meters with a reading) |
| `lastReadingOn` | timestamp of the most recent contributing reading, or `null` |
| `usage` | latest usage snapshot in watts, with coefficients applied |

All values are in **watts**, like the rest of the electric API. Divide by 1000
for kWh. For the "total active import" figure used by the card:

```text
usage.totalActiveEnergyImportTariff1 + usage.totalActiveEnergyImportTariff2
```

A main meter with no readings yet returns `usage` with all zeros and
`meterCount: 0`.
