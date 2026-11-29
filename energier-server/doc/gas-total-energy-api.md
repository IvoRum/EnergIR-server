# Gas total energy API

Gas meters record **volumes** (m³). Gas is billed by **energy**, not volume:

```text
energy (MWh) = cubic meters × heatValue
```

The heat value comes from the gas row of `energir.utility_cost` for the same
`(year, month)` and is expressed in MWh/m³. There is no division by 1000.

The monthly cost is:

```text
cost = monthly energy (MWh) × gas unit price
```

Gas utility costs are therefore stored per **MWh**. `GET /api/v1/utility-costs/units`
returns `{ "gas": ["MWh"] }`, and `mW` / `MWh` are both accepted when creating
or updating a gas cost; the canonical stored value is `MWh`.

## `GET /api/v1/gas/total-energy`

| Query param | Required | Description |
|---|---|---|
| `year` | no | calendar year (1900–2100); defaults to the current year |
| `month` | no | 1–12; defaults to the current month |

Company-scoped and authenticated like the other gas endpoints. Archived meters
are ignored.

```json
{
  "year": 2026,
  "month": 11,
  "unit": "MWh",
  "heatValue": 0.0105,
  "meterCount": 2,
  "monthlyTotalCubicMeters": 1234.5,
  "monthlyTotalMwh": 12.962,
  "weeklyUsageMwh": [0.0, 0.0, 0.42, 0.51, 0.38, 0.46, 0.4],
  "weekly": [
    {
      "date": "2026-11-23",
      "cubicMeters": 0.0,
      "mwh": 0.0
    }
  ],
  "unitPrice": 120.0000,
  "cost": 1555.44
}
```

| Field | Meaning |
|---|---|
| `heatValue` | gas row's MWh/m³ value for the month, or `null` when the row/value is missing |
| `monthlyTotalCubicMeters` | sum of all gas readings inside the month |
| `monthlyTotalMwh` | `monthlyTotalCubicMeters × heatValue`, rounded to 3 decimals, or `null` without a heat value |
| `weeklyUsageMwh` | 7 values, oldest first, ending today |
| `weekly` | the same 7 days with dates and m³ volumes |
| `unitPrice` | gas price per MWh for the month, or `null` when no gas cost row exists |
| `cost` | `monthlyTotalMwh × unitPrice`, rounded to 2 decimals, or `null` without price/heat value |

Usage for the last seven days is converted with the selected month's heat value
(the same value used for the monthly total). If the gas cost row has no heat
value, `monthlyTotalMwh`, every `weekly[].mwh` and `cost` are `null`; the volume
totals are still returned.

The total assumes gas meters report **cubic meters**, matching the heat value's
m³ basis. Meters configured with another volume unit are summed as-is.

A gas cost row's price is treated as **per MWh**. Rows created before this change
with a volume unit should be re-entered as `MWh` so the cost is meaningful.
