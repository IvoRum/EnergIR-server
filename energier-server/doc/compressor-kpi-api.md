# Compressed-air KPI API

Compressed-air KPIs live in the **Compressors** workspace and are always visible;
there is no on/off switch. They are separate from electricity/water/gas
intensity KPIs and are never added to production weight.

```text
air output       = sum of active compressor readings in the period (m3)
electricity      = selected electric meter's usage in the same period (kWh)
intensity        = electricity / air output (kWh/m3), null without meter or air
air target       = monthly target in m3
air deviation    = air m3 - target m3
status           = NO_COMPRESSORS | NO_DATA | NO_TARGET | BELOW_TARGET | ON_TARGET
```

The **selected electric meter defaults to the company's main meter**. A specific
active meter can be chosen for the main KPI and independently for each category.
Changing the meter does not change the air total or the m3 target; it changes the
kWh and kWh/m3 figures. Higher air output is positive: output at or above target
is `ON_TARGET`; lower output is `BELOW_TARGET`.

## Read the KPI

```http
GET /api/v1/compressor-kpis?year=2026&month=12
Authorization: Bearer <JWT>
X-Company-Code: PE-ABC123
```

```json
{
  "unit": "m3",
  "main": {
    "code": "COMPRESSED_AIR",
    "name": "Compressed air",
    "categoryId": null,
    "unit": "m3",
    "compressorCount": 2,
    "compressorIds": [1, 2],
    "compressorNames": ["First", "Second"],
    "selectedMeterId": null,
    "electricMeterId": 3,
    "electricMeterName": "Main meter",
    "usingMainMeter": true,
    "month": {
      "airM3": 4000,
      "energyKwh": 1200,
      "intensityKwhPerM3": 0.3,
      "target": 3500,
      "deviation": 500,
      "deviationPercent": 14.29,
      "status": "ON_TARGET"
    },
    "ytd": { "...": "same period shape" },
    "monthly": [{ "month": 1, "value": { "...": "same period shape" } }],
    "warnings": []
  },
  "categories": [],
  "warnings": []
}
```

- `selectedMeterId` is the saved choice; `null` means "use the main meter".
- `electricMeterId`/`electricMeterName` are the resolved meter (main when selected is null).
- `usingMainMeter` tells the UI which label to show.
- `energyKwh` and `intensityKwhPerM3` are `0`/`null` when no meter is available.
- `NO_DATA` means no air readings; `NO_COMPRESSORS` means the selection has no
  active compressors. Missing targets/deviation are explicitly `null`.

## Electric-meter selection

Main KPI:

```http
PUT /api/v1/compressor-kpis/electric-meter
Content-Type: application/json

{ "meterId": 7 }
```

Pass `{ "meterId": null }` to return to the company main meter. The meter must
be active and belong to the selected company. Returns **204**.

Each category:

```http
PUT /api/v1/compressor-kpis/categories/{id}/electric-meter
Content-Type: application/json

{ "meterId": 7 }
```

The category defaults to the main meter until a specific meter is selected.
Changing the meter is independent per category.

## Categories

Categories are stored in `kpi_category` with `kind = COMPRESSED_AIR` and reuse
the existing category target/history tables. `kpi_category_compressor` holds the
compressor selection. They do not appear in the electricity category API.

```http
GET /api/v1/compressor-kpis/categories
POST /api/v1/compressor-kpis/categories
PUT /api/v1/compressor-kpis/categories/{id}
DELETE /api/v1/compressor-kpis/categories/{id}
```

Create/update body:

```json
{
  "name": "Plant air",
  "code": "plant-air",
  "unit": "m3",
  "compressorIds": [1, 2]
}
```

- `code` is optional on create, generated from the name when omitted, and
  immutable after creation.
- `compressorIds` must belong to the selected company. IDs are deduplicated and
  validated before an existing selection is replaced.
- `DELETE` archives; it does not delete the category or its target history.
- Responses include `compressorIds`, `compressorNames`,
  `compressorKpiElectricMeterId` and `compressorKpiElectricMeterName`.

## Targets

Category targets and history reuse the existing KPI category endpoints:

```http
GET /api/v1/kpis/categories/{id}/targets?year=2026
PUT /api/v1/kpis/categories/{id}/targets
GET /api/v1/kpis/categories/{id}/targets/history?year=2026&month=12
```

Main target uses the existing fixed KPI target endpoint with code
`COMPRESSED_AIR`:

```http
PUT /api/v1/kpis/targets
Content-Type: application/json

[{ "code": "COMPRESSED_AIR", "year": 2026, "month": 12, "target": 3500, "unit": "m3", "reason": "Meter calibration" }]
```

Targets are monthly m3 and recorded in append-only history. They never use the
electricity kWh/kg target.

## Tests

```text
gradlew test --tests "*CompressorKpi*Tests"
```

The integration test uses an isolated in-memory H2 database; it never reads the
developer or production database.
