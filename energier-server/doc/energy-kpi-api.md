# Energy KPI API (ISO 50001)

The KPI dashboard computes energy intensity from the company's own meter
readings and production records.

```text
actual    = energy consumption / production
deviation = (actual - target) / target
```

All KPI values are company-scoped and require the normal Bearer JWT.

## KPI structure

### Top-level metrics

| Code | Energy | Production | Default target |
|---|---|---|---|
| `WATER` | water m³ | total production kg | `0.0047` m³/kg |
| `GAS` | gas m³ | total production kg | `0.05621135469364811` m³/kg |
| `ELECTRICITY` | total electric kWh | total production kg | `0.24` kWh/kg |

Total electricity uses the main electric meter when one is flagged. If there is
no main meter, it is the sum of every active electric meter.

### Per-electric-meter categories

Each electric meter can be assigned one `kpiCategory`. The category decides the
production denominator and target:

| Meter category | Production denominator | Default target |
|---|---|---|
| `ELECTRICITY_MKP` | MKP production | `0.13936410411062536` |
| `ELECTRICITY_UHT` | UHT production | `0.09832340248261807` |
| `ELECTRICITY_PRIEMNO` | total production | no target |
| `ELECTRICITY_ICE_WATER` | total production | `0.07179778305181535` |
| `ELECTRICITY_COLD_ROOMS` | MKP production | `0.044935613151201204` |
| `ELECTRICITY_COMPRESSORS` | total production | `0.055966608238847367` |
| `ELECTRICITY_OTHER` | total production | no target |

`MKP production` = products in product groups tagged `MKP`.  
`UHT production` = products in product groups tagged `UHT`.  
`total production` = every production record, regardless of group.

## Setup

### Assign a KPI category to an electric meter

Create:

```http
POST /api/v1/meters
Content-Type: application/json

{
  "edgeId": "edge-1",
  "edgeMeterId": 42,
  "address": 1,
  "name": "MKP main",
  "manufacturer": "Siemens",
  "model": "PAC3120",
  "main": false,
  "kpiCategory": "ELECTRICITY_MKP"
}
```

Update:

```http
PUT /api/v1/meters/{meterId}
Content-Type: application/json

{ "kpiCategory": "ELECTRICITY_MKP" }
```

Send `"kpiCategory": "NONE"` to clear it. Only `ELECTRICITY_*` codes are
accepted on a meter. A meter without a category still counts in the total
electricity KPI but does not appear in the per-meter breakdown.

### Tag production groups

Use the existing product-group endpoints and send `kpiGroup`:

```http
PUT /api/v1/production/groups/{groupId}
Content-Type: application/json

{ "kpiGroup": "MKP" }
```

Allowed values are `MKP`, `UHT`, and `NONE`. A product belongs to at most one
product group, so the two denominators cannot overlap by accident.

### Targets

Targets are stored per company, KPI code, year and month.

```http
GET /api/v1/kpis/targets?year=2025
```

Returns all categories for all 12 months, merging saved rows with the ISO
defaults. `explicit` is true when the value comes from a saved row.

Bulk upsert:

```http
PUT /api/v1/kpis/targets
Content-Type: application/json

[
  { "code": "ELECTRICITY", "year": 2025, "month": 1, "target": 0.24 },
  { "code": "ELECTRICITY_MKP", "year": 2025, "month": 1, "target": 0.139364 }
]
```

Seed explicit defaults for a year:

```http
POST /api/v1/kpis/targets/defaults?year=2025
```

A target of `0` means "no target". The KPI response then has `target: null`,
`deviation: null`, and status `NO_TARGET`.

## KPI endpoint

```http
GET /api/v1/kpis/energy?year=2025&month=5
```

`year` and `month` default to the current year and month. `month` is 1..12.

The response contains:

- `water`, `gas`, `electricity` — top-level rows
- `electricityCategories` — one row for each of the seven categories, even when
  no meter is assigned
- `electricityMeters` — one row per active electric meter with a `kpiCategory`
- `warnings` — company-level data-quality warnings

Each row has `month` (selected month), `ytd` (January through the selected
month), and a 12-entry `monthly` series.

```json
{
  "year": 2025,
  "month": 5,
  "monthFrom": "...",
  "monthTo": "...",
  "ytdFrom": "...",
  "ytdTo": "...",
  "water": { "...": "..." },
  "gas": { "...": "..." },
  "electricity": {
    "code": "ELECTRICITY",
    "name": "Electricity",
    "meterId": null,
    "meterName": null,
    "meterCount": 7,
    "unit": "kWh/kg",
    "month": {
      "energy": 64407.392,
      "energyUnit": "kWh",
      "productionKg": 306851.64,
      "productionByUnit": { "kilograms": 306851.64 },
      "productionComplete": true,
      "actual": 0.209898,
      "target": 0.24,
      "deviation": -0.125427,
      "deviationPercent": -12.54,
      "status": "UNDER_TARGET"
    },
    "ytd": {
      "energy": 419598.906,
      "energyUnit": "kWh",
      "productionKg": 2110268.4,
      "productionByUnit": { "kilograms": 2110268.4 },
      "productionComplete": true,
      "actual": 0.198837,
      "target": 0.24,
      "deviation": -0.171514,
      "deviationPercent": -17.15,
      "status": "UNDER_TARGET"
    },
    "monthly": [
      { "month": 1, "value": { "...": "..." } }
    ],
    "warnings": []
  },
  "electricityCategories": [
    {
      "code": "ELECTRICITY_MKP",
      "name": "Electricity - MKP",
      "meterCount": 1,
      "month": { "...": "..." },
      "ytd": { "...": "..." }
    }
  ],
  "electricityMeters": [
    {
      "code": "ELECTRICITY_MKP",
      "name": "MKP main",
      "meterId": 3,
      "meterName": "MKP main",
      "meterCount": 1,
      "month": { "...": "..." },
      "ytd": { "...": "..." }
    }
  ],
  "warnings": []
}
```

Convenience endpoint for only the electric meter rows:

```http
GET /api/v1/kpis/electricity/meters?year=2025&month=5
```

## Calculation rules

- **Monthly** actual uses that month's energy divided by that month's
  production.
- **YTD** actual uses the sum of energy from January through the selected month
  divided by the sum of production over the same months. It is not the average
  of the monthly KPIs.
- The YTD target is the production-weighted average of the monthly targets. For
  a constant target this is simply the same target.
- `NO_DATA` means no energy readings in the period.
- `NO_PRODUCTION` means the production denominator is zero.
- `INCOMPLETE_PRODUCTION` means some production in the denominator uses a unit
  other than kilograms or tons. The kg-only total and the raw `productionByUnit`
  breakdown are still returned, but no mixed-unit KPI is calculated.
- `NO_TARGET` means the category has no target (target 0 or missing).
- `UNDER_TARGET` / `OVER_TARGET` / `ON_TARGET` compare actual to target.
- Future months in the yearly series have `NO_DATA`; they are not shown as zero
  consumption.

### Units

- Electric readings are cumulative counters; the existing usage deltas are
  used, including the meter coefficient, then converted from the stored
  watt-like value to kWh by dividing by 1000.
- Water readings are converted to m³ from `cubic_meters`, `liters`,
  `milliliters`, or `gallons`. Unknown units are excluded and reported in
  `warnings`.
- Gas readings are converted to m³ from `cubic_meters`, `cubic_feet`, or `mcf`.
  `therms` are energy, not volume, so they are excluded and reported.
- Production is converted to kg from `kilograms` and `tons`. Other units are
  returned in `productionByUnit` but excluded from the kg denominator; the
  period is marked `productionComplete: false`.

### Total electricity vs meter breakdown

When a main meter exists, the `ELECTRICITY` row uses the main meter's readings.
The per-meter rows still show every assigned meter, and the response adds a
warning when the main meter total differs from the sum of the active meters.
Without a main meter, the total is the sum of the active meters.

## Workbook validation

The 2025 ISO 50001 sheet gives this validation case for January–May:

| Value | Sheet | Expected API |
|---|---:|---:|
| Electricity | 419,598.906 kWh | `ytd.energy` |
| Production | 2,110,268.4 kg | `ytd.productionKg` |
| Actual | 0.198836748 | `ytd.actual` |
| Target | 0.24 | `ytd.target` |
| Deviation | -17.15% | `ytd.deviationPercent` |

The monthly values from the sheet can be used in tests for the selected month.

## Notes

- Archived electric, water and gas meters are excluded.
- Production records are included regardless of whether the product is archived.
- Product units other than kg/tons are deliberately not mixed into the kg KPI.
- Month boundaries use the server's default time zone, matching the existing
  total-energy endpoints.
- KPI values are calculated on demand from readings and production records;
  there is no monthly snapshot table in this version.
