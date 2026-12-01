# KPI UI + target audit — work to be done

This document covers the remaining KPI work across the server and the interface.

The server already has the KPI calculation foundation:

- Fixed Water, Gas and Electricity KPIs
- Client-defined KPI categories in `kpi_category`
- Category → electric-meter assignments in `kpi_category_meter`
- Optional category production denominators in
  `kpi_category_production_group`
- Per-category and per-meter electric breakdowns
- Per-category, per-month targets with append-only history
- Monthly + YTD values and deviations
- Workbook validation example and tests

Commit: `1ab2b6c` — `feat(api): ISO 50001 energy KPIs`

---

## 1. Product requirements

### KPI panels

- Every group gets **its own KPI panel next to it**.
- The same KPI presentation is used on:
  - the Home screen
  - each electric group card
  - the group detail view
  - the electric meter detail view
- All panels must be **consistent**:
  - same values
  - same units
  - same formatting
  - same target/deviation/status logic
  - same target-edit dialog
  - same loading, empty and warning states
- No separate KPI formulas in the frontend. The frontend displays what the API returns.

### Home screen

- Add a dedicated **ISO 50001 KPI section** to the Home screen.
- Show Water, Gas and Electricity KPIs.
- Show them **by month** (12-month series), with the selected month and YTD values.
- Each Home KPI card must open the same target editor as the group/meter panels.

### Targets

- A target can be edited from any KPI panel through a **popup dialog**.
- The dialog must warn the user that changing an already-set target is not recommended.
- The warning should explain that target changes affect ISO 50001 reporting.
- The user must be able to see the **change history** of the target.
- Every target change must be recorded with:
  - old value
  - new value
  - user
  - timestamp
  - category / year / month
  - reason (recommended)
- Do not silently overwrite target history. History is append-only.

---

## 2. Server work

### 2.0 Client-defined KPI category tables

Electric breakdowns are not enum values. They are stored in:

```text
kpi_category
  id, company_id, code, name, unit, archived, created_by, created_on, updated_on

kpi_category_meter
  category_id, meter_id

kpi_category_production_group
  category_id, product_group_id
```

- A category can contain any number of the company's electric meters.
- Empty production-group selection means total production.
- Categories are archived, not deleted.

### 2.1 Target audit trail

Two append-only audit tables:

```text
kpi_target_history              -- fixed WATER / GAS / ELECTRICITY targets
  company_id, kpi_code, target_year, target_month,
  old_value, new_value, old_unit, new_unit,
  change_type, changed_by, changed_at, reason

kpi_category_target_history     -- client-defined category targets
  category_id, target_year, target_month,
  old_value, new_value, old_unit, new_unit,
  change_type, changed_by, changed_at, reason
```

Rules:

- `PUT /api/v1/kpis/targets` audits fixed-metric changes.
- `PUT /api/v1/kpis/categories/{id}/targets` audits category changes.
- No-op updates (same value) do not create a history row.
- First set of a target is `CREATE`.
- Changing a value is `UPDATE`.
- Setting the target to `0` / no target is `CLEAR`.
- Fixed-metric defaults can be materialised with `SEED` and
  `changed_by = "system"`.
- Never delete or rewrite history rows.

Add to `kpi_target`:

- `updated_by`
- `updated_at`

Expose in `KpiTargetResponse`:

- `updatedBy`
- `updatedAt`
- `lastChangedAt`
- `lastChangedBy`
- `changeCount`

Add endpoint:

```http
GET /api/v1/kpis/targets/history?year=2025&code=ELECTRICITY&month=5
```

All filters optional. Results newest first.

### 2.2 Group KPI endpoint

The UI needs a KPI panel next to every electric group, without making one request
per group.

Add a batch endpoint:

```http
GET /api/v1/kpis/electricity/groups?year=2025&month=5
```

Response per group:

```json
{
  "groupId": 12,
  "groupName": "MKP",
  "memberCount": 3,
  "totalEnergyKwh": 48051.968,
  "totalProductionKg": 1734273.4,
  "actual": 0.027707,
  "target": 0.139364,
  "deviation": -0.8012,
  "status": "UNDER_TARGET",
  "categories": [
    {
      "code": "mkp",
      "name": "MKP",
      "categoryId": 4,
      "meterCount": 3,
      "month": { "...": "..." },
      "ytd": { "...": "..." }
    }
  ]
}
```

Rules:

- Include the group itself and all descendant groups, matching the group
  manager's effective member list.
- Deduplicate meters that appear through multiple child groups.
- If all meters in the group share one KPI category, expose one primary KPI.
- If the group contains mixed categories, expose a `categories` breakdown.
- The group panel must not invent a mixed-category target. Use the per-category
  targets.
- Optional single-group endpoint:

```http
GET /api/v1/kpis/electricity/groups/{groupId}?year=2025&month=5
```

### 2.3 Home monthly data

No new endpoint is required.

`GET /api/v1/kpis/energy?year=2025&month=5` already returns:

- Water, Gas and Electricity
- selected-month value
- YTD value
- 12-month `monthly` series
- target, deviation and status

The Home screen can use this response directly.

### 2.4 Target update API

Existing:

```http
PUT /api/v1/kpis/targets
[{ "code": "ELECTRICITY", "year": 2025, "month": 5, "target": 0.24 }]
```

Update it to:

- record `updated_by` / `updated_at`
- write history rows
- return the changed target cells with audit metadata

Add optional request field:

```json
{ "reason": "Target was corrected after meter calibration" }
```

Recommended: require `reason` when changing an existing target, optional on
first set.

---

## 3. Interface work

### 3.1 Shared KPI components

Create one shared set of components. Every screen must use these, not local
copies.

```text
components/kpi/
  kpi-panel.tsx              // shared panel, variants: compact | card | full
  kpi-monthly-chart.tsx      // 12-month actual vs target
  kpi-target-dialog.tsx      // edit + warning + reason + history
  kpi-target-history.tsx     // append-only change list
  kpi-status-badge.tsx       // consistent status colours/labels
  kpi-empty-state.tsx        // consistent no-data/no-target states
```

Suggested props for `KpiPanel`:

```ts
type KpiPanelVariant = "compact" | "card" | "full"

interface KpiPanelProps {
  value: KpiValue
  variant?: KpiPanelVariant
  showMonthly?: boolean
  showTarget?: boolean
  editableTarget?: boolean
  onEditTarget?: () => void
  onViewMeters?: () => void
}
```

Consistency rules:

- Use the server's `actual`, `target`, `deviation`, `deviationPercent` and
  `status`.
- Format actual to 4–6 decimals; show the unit from the API.
- Status colours:
  - `UNDER_TARGET` → green
  - `OVER_TARGET` → red
  - `ON_TARGET` → neutral/green
  - `NO_TARGET` → neutral
  - `NO_DATA` → muted
  - `NO_PRODUCTION` → warning
  - `INCOMPLETE_PRODUCTION` → warning
- Show `YTD` and `Month` with the same labels everywhere.
- Show `productionByUnit` warnings consistently.
- Do not show a KPI as `0` when the API says `NO_DATA`.

### 3.2 API client and hooks

Create:

```text
lib/services/kpi-service.ts
  getEnergyKpis(year, month)
  getElectricityGroupKpis(year, month)
  getTargets(year)
  updateTargets(cells)
  getTargetHistory(filters)
```

Create:

```text
hooks/use-energy-kpis.ts
hooks/use-group-kpis.ts
```

The hooks should expose loading, error and refresh. Target edits must refresh
both the KPI value and the target history.

### 3.3 Home screen

File: `components/home/main-overview.tsx`

Add a new section after the existing top utility cards:

```text
ISO 50001 KPIs
[ Water KPI card ] [ Gas KPI card ] [ Electricity KPI card ]
[ 12-month monthly chart for the selected metric ]
```

Each card:

- selected month actual
- target
- deviation %
- status badge
- mini monthly bars/line
- pencil icon to edit the target
- “View meter breakdown” link for Electricity

The existing consumption cards stay as they are. The new KPI section shows
intensity (`kWh/kg`, `m³/kg`), not raw consumption.

Month selector:

- one shared year/month selector for the KPI section
- changing it refreshes all three KPI cards
- default to the current month

### 3.4 Group KPI panel

Files:

- `components/groups/group-manager.tsx`
- `components/energy/group-view.tsx`
- `components/energy/group-detail.tsx`

The group manager already has:

- `getStats` for compact group stats
- `renderSummary` for the selected group
- `sidePanel` for a global side panel

Add a new optional prop:

```ts
renderGroupKpi?: (group: ManagedGroup) => ReactNode
```

Render it inside each group card, next to the existing stats / group summary.
On smaller screens it stacks below the group name and stats.

The panel should show:

- group total kWh
- one KPI row if the group has one category
- category rows if the group has mixed categories
- target / deviation / status
- pencil icon to edit the category target
- empty state when the group has no meters or no category

The group detail view should use the same `KpiPanel` in `full` variant.
The group view should use `compact`.

Do not calculate group KPI on the client. Use
`GET /api/v1/kpis/electricity/groups`.

### 3.5 Meter detail

File: `components/energy/meter-detail.tsx`

Add a KPI panel near the top for each client-defined category the meter
belongs to.

If the meter belongs to no category:

- show “No KPI category assigned”
- offer a link to the KPI category manager

### 3.6 Meter detail and category assignment

Files:

- `components/energy/meter-detail.tsx`
- `components/energy/meter-list.tsx`
- `lib/services/kpi-service.ts`

The meter no longer has a fixed `kpiCategory` field. Instead:

- Meter detail shows every client-defined KPI category the meter belongs to.
- Category assignment is managed from the category screen (choose the meters
  that belong to the category), not from a fixed dropdown on the meter.
- A meter may belong to multiple categories.
- Empty assignments are allowed; the meter still counts in total electricity.

### 3.7 KPI category settings

Files:

- new `components/kpi/kpi-category-dialog.tsx`
- new `components/kpi/kpi-category-manager.tsx`
- `lib/services/kpi-service.ts`

Category create/edit dialog:

- Name
- Code (optional; generated from name)
- Unit (default `kWh/kg`)
- Electric meters multi-select
- Production groups multi-select (optional; empty = total production)
- Archive action

API:

```http
GET  /api/v1/kpis/categories
POST /api/v1/kpis/categories
PUT  /api/v1/kpis/categories/{id}
DELETE /api/v1/kpis/categories/{id}
```

Do not add a `kpiGroup` selector to product groups. Production denominators are
selected per category with `productionGroupIds`.

### 3.8 Target dialog

File: `components/kpi/kpi-target-dialog.tsx`

Dialog contents:

- Category (read-only)
- Year / month (read-only unless opened from a month picker)
- Current target
- New target
- Unit
- Reason (recommended required for updates)
- Warning block
- “I understand this change will be recorded” checkbox
- Change history list
- Cancel / Save

Warning copy:

> This target has already been set. Changing it after the period has started
> can distort the ISO 50001 report. Every change is recorded with your user and
> timestamp.

Behaviour:

- First set: no scary warning; save normally.
- Existing target: show warning, require confirmation, require a reason.
- Target `0`: treat as “No target”; save with a clear action.
- After save:
  - refresh the KPI panel
  - refresh the target history
  - show a toast: “Target updated and recorded”
- If the target period is already closed, show a stronger warning but do not
  block unless the product owner decides to lock it.

### 3.9 Target history

Show inside the dialog or as a separate expandable section:

```text
Changed at            Changed by       Old       New       Reason
2025-05-12 14:20      user@company     0.24      0.26      Calibration
2025-04-02 09:10      user@company     —         0.24      Initial target
```

- newest first
- never hide or delete entries
- include `CREATE`, `UPDATE`, `CLEAR`, and `SEED` labels
- `SEED` can be collapsed by default

---

## 4. Consistency checklist

- [ ] One `KpiPanel` component used on Home, group cards, group detail and meter detail.
- [ ] One `KpiTargetDialog` used everywhere.
- [ ] One status colour/label mapping.
- [ ] One number/unit formatter.
- [ ] One month/YTD label convention.
- [ ] One empty state for no data.
- [ ] One empty state for no target.
- [ ] One warning style for mixed production units.
- [ ] API values are never recomputed in the frontend.
- [ ] Target edits refresh all visible KPI panels.
- [ ] Group panels use the batch group KPI endpoint, not N+1 calls.
- [ ] All new labels are translated in `lib/i18n`.

---

## 5. QA checklist

### Home

- [ ] Water, Gas and Electricity KPI cards render.
- [ ] 12-month series renders.
- [ ] Changing month updates all three cards.
- [ ] YTD and month values match the API.
- [ ] Target edit works from Home.
- [ ] No-data and no-target states are distinct.

### Groups

- [ ] Every group has its own KPI panel next to it.
- [ ] Child groups are included in the group total.
- [ ] Meters are not double-counted across child groups.
- [ ] A single-category group shows one KPI.
- [ ] A mixed-category group shows category rows.
- [ ] Empty groups show a useful empty state.
- [ ] Group detail uses the same values as the group card.

### Meter detail

- [ ] Meter KPI shows every client-defined category the meter belongs to.
- [ ] Meter without a category shows the assignment prompt.
- [ ] Meter coefficient is reflected in kWh.

### Targets

- [ ] First target save records a `CREATE` history row.
- [ ] Updating a target shows the warning.
- [ ] Confirmation is required.
- [ ] Reason is recorded for updates.
- [ ] History shows old value, new value, user and timestamp.
- [ ] Updating one category does not change another.
- [ ] Target 0 shows “No target” and records `CLEAR`.

### Consistency

- [ ] Home, group and meter panels show the same actual/target/deviation.
- [ ] Same status colours everywhere.
- [ ] Same units and decimals everywhere.
- [ ] Same target dialog everywhere.

---

## 6. Open decisions

1. **Group KPI with mixed categories** — show a category breakdown (recommended)
   rather than forcing one target.
2. **Target edit permissions** — any authenticated company user, or only an
   admin / energy manager? Recommended: restrict to admin/energy manager if roles
   exist.
3. **Target update after the month closes** — warn strongly (recommended) or
   block entirely?
4. **Reason field** — required on every update after the first set
   (recommended), or optional?
5. **Home monthly display** — 12-month chart (recommended) or 6-month/rolling
   window?
6. **Group descendants** — include child groups in the panel (recommended,
   matches the group member count).

---

## 7. Suggested implementation order

1. Server: target history entity/repository/service + audit writes.
2. Server: `GET /api/v1/kpis/targets/history`.
3. Server: batch group KPI endpoint.
4. Interface: `kpi-service.ts` + hooks.
5. Interface: `KpiPanel` + `KpiTargetDialog` + history.
6. Interface: Home KPI section.
7. Interface: group cards + group detail + meter detail.
8. Interface: KPI category manager (create category, choose meters, choose
   production groups) and category display on meter detail.
9. QA and visual consistency pass.
