# Solar battery API

Solar batteries are part of the solar module. A battery can be connected to
**many solar arrays** (the existing `SolarPanel` rows), and one array can have
many batteries.

## Data model

`energir.solar_battery` stores the battery. `energir.solar_battery_array` is the
many-to-many join (`battery_id`, `panel_id`).

| Field | Type | Notes |
|---|---|---|
| `id` | integer | |
| `name` | string | required |
| `description` | string | |
| `location` | string | |
| `manufacturer` | string | |
| `model` | string | |
| `capacity` | number | kWh |
| `currentCharge` | number | kWh currently stored |
| `stateOfCharge` | number | 0–100 %; derived from charge/capacity when omitted |
| `status` | string | `charging`, `discharging`, `idle`, `offline` |
| `installDate` | string | `yyyy-MM-dd` |
| `lastUpdated` | string | human readable, e.g. `5 min ago` |
| `archived` | boolean | soft delete |
| `arrayIds` | integer[] | solar array (panel) ids |
| `arrayNames` | string[] | matching array names |

Battery capacity is always reported in `kWh`.

## Group visibility

Batteries have **no separate group membership**. They follow their arrays:

1. An array (solar panel) is placed in a solar group (legacy `solar_group` or the
   shared `group_node` SOLAR tree).
2. Every battery connected to that array is included in the array's response.
3. Therefore the group view shows the batteries directly under the array.

`GET /api/v1/solar` and `GET /api/v1/solar/{panelId}` now include a `batteries`
array on every panel/array:

```json
{
  "id": 3,
  "name": "Roof array",
  "groupId": 1,
  "batteries": [
    {
      "id": 7,
      "name": "Battery A",
      "capacity": 10.0,
      "currentCharge": 6.4,
      "stateOfCharge": 64.0,
      "unit": "kWh",
      "status": "discharging",
      "arrayIds": [3, 5],
      "arrayNames": ["Roof array", "Carport array"],
      "lastUpdated": "3 min ago"
    }
  ]
}
```

If one battery is connected to several arrays in the same group, it appears
under each array. A group-level total should **dedupe by battery id**; a
per-array view should show it normally.

Archived batteries are omitted from the panel/array response. The battery list
can include them with `?archived=true`.

## Endpoints

All endpoints are company-scoped and authenticated.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/solar/batteries` | List batteries; optional `archived=true`, `arrayId=<panelId>` |
| `GET` | `/api/v1/solar/batteries/{id}` | One battery |
| `POST` | `/api/v1/solar/batteries` | Create; body may include `arrayIds` |
| `PUT` | `/api/v1/solar/batteries/{id}` | Partial update; `arrayIds` replaces the connections |
| `DELETE` | `/api/v1/solar/batteries/{id}` | Delete the battery (join rows are removed) |
| `PUT` | `/api/v1/solar/batteries/{id}/archive` | Archive |
| `PUT` | `/api/v1/solar/batteries/{id}/unarchive` | Restore |
| `PUT` | `/api/v1/solar/batteries/{id}/arrays/{panelId}` | Connect to one array (idempotent) |
| `DELETE` | `/api/v1/solar/batteries/{id}/arrays/{panelId}` | Disconnect from one array (idempotent) |

### Create

```json
{
  "name": "Battery A",
  "description": "Main storage",
  "location": "Utility room",
  "manufacturer": "QA",
  "model": "B-10",
  "capacity": 10,
  "currentCharge": 6.4,
  "status": "discharging",
  "installDate": "2026-11-20",
  "arrayIds": [3, 5]
}
```

`stateOfCharge` is optional; when omitted it is calculated as
`currentCharge / capacity * 100`. `currentCharge` cannot exceed `capacity` when
capacity is greater than zero.

### Update

Partial body; omitted fields keep their value. Send `"arrayIds": []` to
disconnect the battery from every array.

### Delete an array

Deleting a solar array removes it from every battery's `arrayIds` first, so the
battery itself and its other array connections survive.
