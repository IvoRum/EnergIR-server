# Optional electric group energy calculation

Default: **disabled**. Only ELECTRIC groups support this feature. Enabling is
explicit per group; names, members, company code and solar availability never
enable it automatically. This changes the group's calculated energy only,
not raw meter/solar records, memberships, company main-meter totals or bills.

## API

All routes require the existing authenticated company membership and respect
`X-Company-Code`. Sources must belong to the same company. Other modules are
rejected even when their numeric group ID exists.

- `GET /api/v1/groups/{id}/energy-calculation`: persisted config and selectable
  electric/solar sources (no credentials or source readings).
- `PUT /api/v1/groups/{id}/energy-calculation`: save `{enabled, terms}`; up to
  32 terms. Each term is `{source, sourceId, operation}`.
- `GET /api/v1/groups/{id}/energy-calculation/usage?from=2026-12-29&to=2026-12-30&zone=Europe/Sofia`:
  total, per-source signed contributions and per-day results in kWh. `to` is
  exclusive; maximum range 366 days. Missing total is `null`, never zero.

Sources: `SOLAR_YIELD`, `ACTIVE_IMPORT`, `ACTIVE_EXPORT`. Operations: `ADD`,
`SUBTRACT`. There is no expression interpreter or executable user input.
The same meter can supply import and export, but the same source/energy pair
cannot be included twice. Ordinary group edits preserve the formula.

## Calculation contract

- Electric energy is the delta of both active tariffs, not cumulative counter
  totals. Use the preceding reading as baseline and apply the meter coefficient
  once, then divide stored Wh by 1000. As in the existing electrical reports,
  intervals are attributed to the date of their ending reading. No interpolation
  or estimated missing consumption is invented.
- Solar energy accepts explicitly labelled Wh/kWh/MWh yields only. W/kW/MW and
  unlabelled legacy values are not assumed to be energy. Instantaneous power is
  never multiplied into daily energy without an integration time series.
- All terms use one range/time zone and a repeatable-read database snapshot.
- When every selected source has values, the response always exposes the sum of
  the displayed components as `totalKwh`, including negative results. If some
  days are missing or no day overlaps all sources, status is `INCOMPLETE` with
  the computed total and coverage warning; missing days are never counted as
  zero. If a whole source has no usable value (no readings, archived, reset or
  invalid data), that component and the total are null. Recorded zero is valid.
- Missing/deleted/archived sources, nonfinite data and electric counter resets
  invalidate the result. A stored formula can still be disabled after a source
  disappears; it does not trap the group in correction mode.
- No changes to historical usage or measurements occur during calculation.
- KPI uses the same formula for a formula-enabled group's monthly/YTD energy and
  for an electric KPI category whose assigned active meters exactly match the
  group's active members (including child groups). Name matching only resolves
  multiple candidate groups. KPI warnings report partial months and negative
  results. The company electricity total and per-meter KPI rows remain raw active
  import; parent groups include a formula child instead of its raw members.

## Schema and installation

The existing Hibernate `ddl-auto=update` adds two nullable columns to
`group_node`. Managed deployments can apply `sql/group-energy-calculation-schema.sql`
instead. Deploy Java and UI together; old clients ignore the optional setting.
No edge/Python changes are needed because the required counters already exist.

The confirmed Markeli installation is company `PE-YEHDKS`, group
`Хладилни камери` (contains meter `Hladilnici`), with solar sources
`Inverter(COM1-13)`, `Inverter(COM1-15)`, `Inverter(COM1-16)`. The explicitly
requested test configuration is:

```
+ solar COM1-13 + solar COM1-15 + solar COM1-16
+ Hladilnici active import - Hladilnici active export
```

These names are configuration data, not matching rules in application code.
Other Markeli groups and every other company remain disabled unless enabled by
a user. Older Markeli solar rows have no explicit energy unit; do not silently
count them. Select a period with labelled yields for all three inverters.

## Validation

`./gradlew test` includes default-off, both tariffs, mixed energy units,
coefficient-once, tenant/module isolation, duplicate rejection, reset/missing
data, partial/complete totals, negative/zero totals, KPI category and group KPI
integration, disabling and unchanged raw records.

The UI browser acceptance test configures the formula entirely through group
settings in an isolated local H2 factory, checks `100+200+300+25-10=615 kWh`,
reload persistence, disabled mode, incomplete dates and mobile operation.
