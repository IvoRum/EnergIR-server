# Individual-meter consumption heatmap

```http
GET /api/v1/meters/7/consumption-heatmap?weekStart=2026-11-30&timeZone=Europe%2FSofia
Authorization: Bearer <JWT>
X-Company-Code: <company code>
```

The meter must belong to the authenticated user's selected company (404
otherwise). `weekStart` is a local calendar date, normally Monday. The response
always covers seven local calendar days. `timeZone` is an IANA zone, defaulting
to `Europe/Sofia`; the UI sends the browser's zone.

```json
{
  "meterId": 7,
  "weekStart": "2026-11-30",
  "timeZone": "Europe/Sofia",
  "unit": "kWh",
  "excludedIntervals": 0,
  "cells": [
    { "date": "2026-11-30", "hour": 0, "kwh": 12.5, "coveragePercent": 100, "estimated": false },
    { "date": "2026-11-30", "hour": 1, "kwh": null, "coveragePercent": 0, "estimated": false }
  ]
}
```

There are **168 cells** in date/hour order, not just the current history page or
the last 30 readings. Active-import consumption is the sum of the **T1 and T2
counter differences**, multiplied by the meter's coefficient and divided by 1000
once to produce kWh. Export, reactive and apparent energy are not included.

## Coverage and allocation

- The first cumulative reading alone is not consumption. A predecessor is needed.
- Intervals at most 60 minutes long are apportioned by elapsed time to each
  overlapping hour. `estimated` indicates a split at an hour or week boundary.
- Partial hours show their observed consumption, not an extrapolation to a full
  hour; `coveragePercent` tells how much of the hour was covered.
- Longer gaps, counter resets and invalid values are excluded, not presented as
  zeros or distributed into an invented work schedule. Their count is returned
  in `excludedIntervals`.
- A measured zero is `kwh: 0`; an unobserved hour is `kwh: null`.
- One sample on either side of the week is included when available, so boundary
  intervals can be clipped correctly. No consumption outside the week is counted.
- The repeated autumn hour is combined into its local date/hour cell; coverage
  uses its full two-hour duration. The missing spring hour remains unobserved.

The frontend shows a relative low-to-high scale for the selected week, distinct
missing-data cells, partial-coverage outlines and tooltips with kWh and coverage.
It supports previous/next weeks and does not infer a production schedule.

For older deployments without this endpoint, the frontend loads every page of
the existing reading-history API for the week plus a one-hour boundary window.
It applies the same hourly allocation and coverage rules to the kWh-normalized
readings. Authoritative usage values already include the meter coefficient and
are never multiplied a second time. Authentication/network failures remain
errors; they never fall back to fictional consumption. Changing weeks/meters
aborts pending history requests.

Demo mode has separate, explicitly labelled synthetic hourly telemetry. It never
calls the server and is never substituted for real meter history.

## Current phase balance

The separate phase-balance chart uses the latest amperage sample of the same
individual meter, displayed on a triangular radar/spider chart (L1/L2/L3). Its
dashed reference triangle represents the mean current:

```text
Iavg = (L1 + L2 + L3) / 3
imbalance (%) = max(abs(L1 - Iavg), abs(L2 - Iavg), abs(L3 - Iavg)) / Iavg * 100
```

All three nonnegative, finite currents are required. The percentage is undefined
when the mean is zero, and no universal alarm threshold is assumed. For
88 / 60 / 89 A the average is 79 A and the imbalance is approximately 24.05%.

## Tests

```text
gradlew test --tests "*ElectricMeterConsumptionHeatmapServiceTests"
```

The service tests use mocked repositories and never connect to a real database.
