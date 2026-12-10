# Markeli electric-meter reading import

`POST /api/v1/meters/import-readings` appends absolute counter snapshots from the
partner's `output_markeli*.xlsx` reports. The report has one row per meter and
interval with `Date`, `Time`, `Meter Name`, and five cumulative counters:

| Report column | Stored column | Unit |
| --- | --- | --- |
| Active Energy import | `TotalActiveEnergyImportTariff1` | Wh |
| Active Energy export | `TotalActiveEnergyExportTariff1` | Wh |
| Reactive Energy import | `TotalReactiveEnergyImportTariff1` | Wh (reactive) |
| Reactive Energy export | `TotalReactiveEnergyExportTariff1` | Wh (reactive) |
| Apparent Energy | `TotalApparentEnergyTariff1` | Wh (apparent) |

Tariff 2 fields are zero because this export has one active-import value, not
two tariffs. Values are stored exactly as reported (the UI converts Wh to kWh).
The manual "usage since the last reading" endpoint is not used: importing a
cumulative counter as usage would corrupt every later interval.

```json
{
  "fileName": "output_markeli 10-26(1).xlsx",
  "readings": [{
    "meterName": "TBA 8",
    "timestamp": "2026-10-01T09:50:15.820200",
    "activeImport": 175402749.01960403,
    "activeExport": 26.395586223792634,
    "reactiveImport": 65773775.5246535,
    "reactiveExport": 10211719.571385186,
    "apparent": 202962627.8178001,
    "sourceSheet": "2026-10-01",
    "sourceRow": 2
  }]
}
```

## Semantics

- `timestamp` is a **Sofia wall clock without offset**, exactly as the partner
  exports it. The server parses it as `Europe/Sofia`. The repeated 03:xx hour on
  the October DST change resolves to the earlier `+03:00` occurrence; the
  supplied export has one row per meter in that hour.
- `Meter Name` is matched against active, non-archived electric meters of the
  authenticated company after Unicode NFKC, whitespace collapse and case folding.
  There is no fuzzy matching. Unknown and ambiguous names are reported in
  `unmatchedMeters` and their rows are skipped; matched rows still import.
- The report is **insert-only**. An existing `(meter_id, created_on)` with exactly
  the same five counters is counted as skipped; a different value returns HTTP
  409 and **no row of that file is written**. Nothing is updated or overwritten.
- The whole file is validated before writing. Invalid counters, missing names or
  timestamps, duplicate meter/time inside the file, more than 8000 rows and
  non-`.xlsx` filenames return 400 without writes.
- After inserting, the server recomputes usage intervals for every meter that
  received new readings. Existing intervals are left intact.
- Response: `importedCount`, `skippedCount`, `unmatchedMeters` (name → rows), and
  `matchedMeters` (id, name, imported, skipped).
- The original workbook is not stored; the request is parsed by the browser and
  sent as JSON, one request per selected file.

## Frontend

**Electricity → Add Reading → Import** accepts multiple `.xlsx` files. It matches
all meter names in the selected factory, shows a per-meter row/period summary,
and reports unmatched names before importing. The import is append-only and does
not hide previous readings.

## Local QA

The scenario `tests/meter-reading-import-browser.mjs` registers a **new user**,
creates a **new factory**, creates the 10 Markeli meter names through the normal
UI, imports all five original files (16038 readings), repeats the import (0
inserted, 16038 skipped), verifies old timestamps and values through the API,
blocks a conflicting value, skips an unknown meter, and checks the mobile popup.

```powershell
# backend, isolated persistent H2 (JDK 17/21)
.\scripts\start-solar-import-qa.ps1

# frontend, separate build dir and proxy to the QA API
$env:INTERNAL_API_URL = 'http://127.0.0.1:8081'
$env:NEXT_BUILD_DIR = '.next-qa'
npm.cmd run dev -- --hostname 127.0.0.1 --port 3101

node tests/meter-reading-import-browser.mjs
```

The test account and factory are stored locally under
`%LOCALAPPDATA%/Temp/opencode/markeli-meter-import-qa/` and summarised in the
workspace's `notes/meter-import-test-factory.md`. They are never production
credentials.
