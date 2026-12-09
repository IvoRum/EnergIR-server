# Solar inverter daily-yield import

`POST /api/v1/solar/import-yield` requires a normal authenticated company session.
The frontend reads only the supported inverter `.xlsx` report, previews all rows,
and asks the user to confirm the report date (suggested from `_DD-MM-YYYY.xlsx`).
The date is not the upload date. The selected company, not the report's plant-name
text, defines the tenant boundary.

```json
{
  "fileName": "Доклад за инвертора_08-12-2026.xlsx",
  "date": "2026-12-08",
  "rows": [{ "deviceName": "Inverter(COM1-14)", "yieldKwh": 59.31, "sourceRow": 3 }]
}
```

- Match active panel names after Unicode NFKC, whitespace normalization and case folding. No fuzzy matching or automatic device creation.
- Import **Добив (kWh)** only; never **Общ добив (kWh)**, capacity or peak power.
- Persist the original numeric yield with `unit=kWh` and the source filename. Do not change the panel's kW output, efficiency, capacity or status.
- Validate all rows before writing. Unknown/ambiguous/archived names, duplicate report names, negative/nonfinite values, invalid/future dates and more than 2000 rows reject the transaction.
- One import key per panel/report date, protected by a unique database constraint and a company-scoped pessimistic lock. The same value is skipped on resubmission (including a renamed file); a different value returns HTTP 409. It never silently overwrites readings.
- Response: `importedCount`, `skippedCount`, and refreshed `panels` for all matched devices.
- The raw original workbook is not stored. `importSource` retains its filename. Imported reading dates/units are immutable; the normal reading editor may correct the yield or delete the reading.

## Schema and deployment

Deploy the backend before enabling the frontend import in the real environment.
Hibernate's configured `ddl-auto=update` adds nullable `unit`, `import_key` (unique),
and `import_source` columns to `energir.solar_reading`. Legacy reading units remain
null and retain their old panel-unit behavior. No historical readings are rewritten.

## Isolated local QA

Use JDK 17 or 21 (not JDK 26 with Gradle 8.7):

```powershell
.\scripts\start-solar-import-qa.ps1
```

This starts the real API on loopback port 8081 with a **separate persistent H2
database** under `%LOCALAPPDATA%/Temp/opencode/solar-import-qa-db`. It ignores
`application-local.yml` and cannot connect to the normal development/production database.

In `v0-edge-interface`:

```powershell
$env:INTERNAL_API_URL = 'http://127.0.0.1:8081'
$env:NEXT_BUILD_DIR = '.next-qa'
npm.cmd run dev -- --hostname 127.0.0.1 --port 3101
# In another terminal:
node tests/solar-yield-import-browser.mjs
```

The browser scenario uses normal registration/login, factory creation and panel
dialogs; imports the original file, reloads the page to verify persistence,
reimports to verify duplicate skipping, and checks conflicts, unknown devices,
wrong extensions/content and the mobile popup. It uses no mocked writes or injected
authentication. It only permits localhost targets. Set `SOLAR_REPORT_PATH` if the
sample is not in the parent workspace directory.

Credentials are generated and saved locally, never committed. The scenario records
the factory code and access details in the workspace's `notes/solar-import-test-factory.md`.
Run with `QA_LOCALE=en` and/or `QA_THEME=dark` for additional UI checks.

Server tests: `gradlew.bat test --tests '*SolarYieldImportTests'` use an explicitly
isolated in-memory H2 database, including tenant separation and atomic validation.
