# New KPI endpoints

Base path:

```text
/api/v1/kpis/categories
```

All endpoints require `Authorization: Bearer <token>` and are scoped to the
caller's company.

## Categories

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/v1/kpis/categories` | List all KPI categories |
| `POST` | `/api/v1/kpis/categories` | Create a KPI category |
| `GET` | `/api/v1/kpis/categories/{id}` | Get one KPI category |
| `PUT` | `/api/v1/kpis/categories/{id}` | Update a KPI category |
| `DELETE` | `/api/v1/kpis/categories/{id}` | Archive a KPI category |

### Create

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

- `name` required
- `code` optional; generated from the name when omitted
- `unit` optional; defaults to `kWh/kg`
- `meterIds` are electric meters from the same company
- `productionGroupIds` optional; empty means total production

Response:

```json
{
  "id": 4,
  "code": "mkp",
  "name": "MKP",
  "unit": "kWh/kg",
  "archived": false,
  "meterIds": [3, 8],
  "meterNames": ["MKP meter 1", "MKP meter 2"],
  "productionGroupIds": [12, 14],
  "productionGroupNames": ["KM", "Cream"],
  "createdOn": "...",
  "updatedOn": "..."
}
```

### Update

```http
PUT /api/v1/kpis/categories/4
Content-Type: application/json

{
  "name": "MKP",
  "unit": "kWh/kg",
  "archived": false,
  "meterIds": [3, 8, 11],
  "productionGroupIds": [12]
}
```

Omitted fields are unchanged. Sending `meterIds` or `productionGroupIds`
replaces the whole assignment list.

## Category targets

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/v1/kpis/categories/{id}/targets?year=2025` | Get 12 monthly targets |
| `PUT` | `/api/v1/kpis/categories/{id}/targets` | Create/update targets |
| `GET` | `/api/v1/kpis/categories/{id}/targets/history?year=2025&month=5` | Target change history |

### Upsert targets

```http
PUT /api/v1/kpis/categories/4/targets
Content-Type: application/json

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

Response:

```json
[
  {
    "id": 10,
    "categoryId": 4,
    "categoryCode": "mkp",
    "categoryName": "MKP",
    "year": 2025,
    "month": 5,
    "target": 0.14,
    "unit": "kWh/kg",
    "explicit": true,
    "updatedBy": "user@company.com",
    "updatedAt": "...",
    "lastChangedAt": "...",
    "lastChangedBy": "user@company.com",
    "changeCount": 1
  }
]
```

A target of `0` means no target.

### History

```http
GET /api/v1/kpis/categories/4/targets/history?year=2025&month=5
```

```json
[
  {
    "id": 21,
    "categoryId": 4,
    "categoryCode": "mkp",
    "categoryName": "MKP",
    "year": 2025,
    "month": 5,
    "oldValue": null,
    "newValue": 0.14,
    "oldUnit": null,
    "newUnit": "kWh/kg",
    "changeType": "CREATE",
    "changedBy": "user@company.com",
    "changedAt": "...",
    "reason": "Initial target"
  }
]
```

`changeType` is `CREATE`, `UPDATE` or `CLEAR`. History is append-only.
