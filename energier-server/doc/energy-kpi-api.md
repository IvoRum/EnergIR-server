# Energy KPI API (ISO 50001)

The KPI dashboard computes energy intensity from the company's meter readings
and production records.

```text
actual    = energy consumption / production
deviation = (actual - target) / target
```

All KPI values are company-scoped and require the normal Bearer JWT.

## Fixed and client-defined KPIs

### Fixed company metrics

These three are the same for every company:

| Code | Energy | Production | Default target |
|---|---|---|---|
| `WATER` | water m³ | total production kg | `0.0047` m³/kg |
| `GAS` | gas m³ | total production kg | `0.05621135469364811` m³/kg |
| `ELECTRICITY` | total electric kWh | total production kg | `0.24` kWh/kg |

Total electricity uses the main electric meter when one is flagged. If there is
no main meter, it is the sum of every active electric meter.

### Compressed air (separate Compressors workspace)

The electricity KPI no longer contains `compressorKpi` or a kWh/m³ comparison.
Compressed-air output is a separate KPI in the Compressors workspace:

```text
air KPI       = sum of compressor readings in the period, in m3
monthly target = target m3 for that month
deviation      = air m3 - target m3
```

Main and category KPI endpoints, settings, targets and the response status
values are documented in [compressor-kpi-api.md](compressor-kpi-api.md).

### Client-defined electric categories

Electric breakdowns are **not hardcoded**. The client creates categories and
assigns electric meters to them.

```text
kpi_category
  id, company_id, code, name, unit, archived, created_by, created_on, updated_on

kpi_category_meter
  category_id, meter_id

kpi_category_production_group
  category_id, product_group_id
```

- `code` is a stable slug, unique inside the company.
- A category can contain any number of the company's electric meters.
- The same meter may be assigned to more than one category.
- If `kpi_category_production_group` has rows, the category uses the production
  of those product groups as its denominator.
- If it has no rows, the category uses **total production**.
- Categories are archived, not deleted, so historical targets and KPI history
  remain intact.

## Category management

### List categories

```http
GET /api/v1/kpis/categories
```

Returns each category with `meterIds`, `meterNames`, `productionGroupIds` and
`productionGroupNames`.

### Create a category

```http
POST /api/v1/kpis/categories
Content-Type: application/json

{
  "name": "MKP",
  "code": "mkp",
  "unit": "kWh/kg",
  "meterIds": [3, 8],
  "productionGroupIds": [12, 14]
}
```

- `name` is required.
- `code` is optional; it is generated from the name when omitted.
- `meterIds` must be electric meters belonging to the same company.
- `productionGroupIds` are optional. Empty means total production.
- `unit` defaults to `kWh/kg`.

### Read / update / archive

```http
GET    /api/v1/kpis/categories/{id}
PUT    /api/v1/kpis/categories/{id}
DELETE /api/v1/kpis/categories/{id}
```

`PUT` accepts `name`, `unit`, `archived`, `meterIds` and
`productionGroupIds`. Omitted lists keep the current assignments; sending a
list replaces the whole assignment.

`DELETE` archives the category. Targets and history are retained.

## Targets

### Fixed metrics

Targets are stored per company, metric, year and month.

```http
GET /api/v1/kpis/targets?year=2025
PUT /api/v1/kpis/targets
POST /api/v1/kpis/targets/defaults?year=2025
```

```json
[
  { "code": "ELECTRICITY", "year": 2025, "month": 1, "target": 0.24 },
  { "code": "WATER", "year": 2025, "month": 1, "target": 0.0047 }
]
```

A target of `0` means "no target".

### Client-defined categories

```http
GET /api/v1/kpis/categories/{categoryId}/targets?year=2025
PUT /api/v1/kpis/categories/{categoryId}/targets
GET /api/v1/kpis/categories/{categoryId}/targets/history?year=2025&month=5
```

Bulk upsert:

```json
[
  {
    "year": 2025,
    "month": 5,
    "target": 0.14,
    "unit": "kWh/kg",
    "reason": "Initial target"
  }
]
```

Custom categories have no hidden default target. Until a target is set, the
KPI response has `target: null` and status `NO_TARGET`.

### Target audit trail

Every real target change is append-only:

- Fixed metrics → `kpi_target_history`
- Client categories → `kpi_category_target_history`

Each row records old/new value, old/new unit, `CREATE` / `UPDATE` / `CLEAR` /
`SEED`, user, timestamp and optional reason. No-op updates do not write history.

```http
GET /api/v1/kpis/targets/history?year=2025&month=5&code=ELECTRICITY
```

## KPI endpoint

```http
GET /api/v1/kpis/energy?year=2025&month=5
```

`year` and `month` default to the current year and month. `month` is 1..12.

The response contains:

- `water`, `gas`, `electricity` — fixed top-level rows
- `electricityCategories` — **only the client-defined categories**
- `electricityMeters` — one row per assigned meter inside its category
- `warnings` — company-level data-quality warnings

Each row has `month` (selected month), `ytd` (January through the selected
month), and a 12-entry `monthly` series.

```json
{
  "year": 2025,
  "month": 5,
  "water": { "...": "..." },
  "gas": { "...": "..." },
  "electricity": {
    "code": "ELECTRICITY",
    "name": "Electricity",
    "categoryId": null,
    "meterId": null,
    "meterName": null,
    "meterCount": 7,
    "unit": "kWh/kg",
    "month": { "...": "..." },
    "ytd": { "...": "..." },
    "monthly": [ "..." ],
    "warnings": []
  },
  "electricityCategories": [
    {
      "code": "mkp",
      "name": "MKP",
      "categoryId": 4,
      "meterCount": 2,
      "unit": "kWh/kg",
      "month": { "...": "..." },
      "ytd": { "...": "..." },
      "monthly": [ "..." ],
      "warnings": []
    }
  ],
  "electricityMeters": [
    {
      "code": "mkp",
      "name": "MKP meter 1",
      "categoryId": 4,
      "meterId": 3,
      "meterName": "MKP meter 1",
      "meterCount": 1,
      "month": { "...": "..." },
      "ytd": { "...": "..." }
    }
  ],
  "warnings": []
}
```

The number and names of `electricityCategories` are entirely driven by the
client's `kpi_category` rows.

## Calculation rules

- **Monthly** actual = month energy / month production.
- **YTD** actual = January–selected month energy / January–selected month
  production. It is not an average of monthly KPIs.
- The YTD target is the production-weighted average of monthly targets.
- `NO_DATA` — no energy readings in the period.
- `NO_PRODUCTION` — production denominator is zero.
- `INCOMPLETE_PRODUCTION` — some production uses a unit other than kilograms
  or tons. The kg-equivalent production is still used to calculate `actual` and
  `deviation`; the remaining quantities are returned in `productionByUnit` and
  the status flags the data-quality warning.
- `NO_TARGET` — no target set for the category.
- `UNDER_TARGET` / `OVER_TARGET` / `ON_TARGET` compare actual to target.
- Future months have `NO_DATA`; they are not treated as zero consumption.

### Units

- Electric readings use the existing usage deltas and meter coefficient, then
  convert the stored watt-like counter to kWh by dividing by 1000.
- Water is converted to m³ from `cubic_meters`, `liters`, `milliliters` or
  `gallons`.
- Gas is converted to m³ from `cubic_meters`, `cubic_feet` or `mcf`.
- Production is converted to kg from `kilograms` and `tons`. Other units are
  returned in `productionByUnit` but excluded from the kg denominator.

## Group KPI endpoint

```http
GET /api/v1/kpis/electricity/groups?year=2025&month=5
GET /api/v1/kpis/electricity/groups/{groupId}?year=2025&month=5
```

Each group row includes its direct members plus descendant groups, with meters
deduplicated. `categories` contains only client-defined categories that have at
least one assigned meter inside that group.

- One category in the group → top-level actual/target/status mirror it.
- Multiple categories → `status: "MIXED_CATEGORIES"`.
- No categories → `status: "NO_CATEGORIES"`.

## Workbook validation

The 2025 ISO 50001 sheet gives this validation case for January–May:

| Value | Sheet | Expected API |
|---|---:|---:|
| Electricity | 419,598.906 kWh | `electricity.ytd.energy` |
| Production | 2,110,268.4 kg | `electricity.ytd.productionKg` |
| Actual | 0.198836748 | `electricity.ytd.actual` |
| Target | 0.24 | `electricity.ytd.target` |
| Deviation | -17.15% | `electricity.ytd.deviationPercent` |

## Notes

- Archived electric, water and gas meters are excluded.
- Production records are included regardless of whether the product is
  archived.
- Month boundaries use the server's default time zone.
- KPI values are calculated on demand; no snapshot table is used.
- The old fixed electric categories and `kpiCategory` field on meters are gone.
  Electric breakdowns are only the client-defined `kpi_category` rows.
