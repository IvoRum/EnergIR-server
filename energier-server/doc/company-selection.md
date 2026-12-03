# Company selection after login

A user may have multiple memberships in `user_company`. The web interface shows
one company's data at a time; it does not merge companies or grant new access.

## Login flow

1. Authenticate with `POST /api/vi/auth/authenticate` (the existing `vi` spelling).
2. The web client clears any previous company selection and opens `/select-company`.
3. Fetch `GET /api/v1/companies` with the user's Bearer JWT. This endpoint lists
   only that user's memberships and does not require a selected company.
4. With exactly one membership, the client selects it automatically. With
   multiple memberships, show the company names/codes and require the user to
   choose one. The list supports searching by name or code.
5. Store that selection in tab-local `sessionStorage` and enter the dashboard.
   Every company-scoped API request includes:

   ```http
   Authorization: Bearer <user JWT>
   X-Company-Code: PE-ABC123
   ```

The server validates the selected code against the authenticated user's current
memberships on every request. It does not trust a company ID/code just because
the browser supplied it, and it never silently chooses the first of multiple
companies. Existing controllers share this behavior through
`CompanyService.requireCompanyId`.

| Request | Result |
| --- | --- |
| Valid selection belonging to the caller | Use that company for reads and writes. |
| Selected code not belonging to the caller | `403 Forbidden`, with a readable message. |
| No selection, multiple memberships | `400 Bad Request`: select a company using `X-Company-Code`. |
| No selection, exactly one membership | Use the only company (legacy/edge compatibility). |
| No memberships | Company list is empty; scoped data requests return `403`. |

Authentication responses retain `companyId`, `companyCode` and `companyName`
for clients with **exactly one** membership. These fields are null when there
are zero or multiple memberships. The web interface verifies the full company
list instead of using these fields as a default selection.

## Session behavior

- Every successful new login requires resolving memberships again. A previously
  selected company, including one from another account, is never reused.
- Refreshing the dashboard keeps the current tab's selected company.
- Logout/expired-session cleanup clears the selected company.
- Login and company-selection redirects use `replace`, keeping the login screen
  out of the signed-in Back/Forward history.
- A company-list error shows retry/sign-out controls, not a misleading company
  creation form. Users with no memberships retain the existing onboarding flow.

## Memberships and deployment

The existing `user_company` table already supports multiple rows per user, with
a unique `(user_id, company_id)` pair. No schema migration is required for this
feature. Existing membership provisioning/access rules are unchanged; selecting
a company cannot join a company or grant access to it.

Deploy the server and web changes together (server first). Keep unattended edge
accounts scoped to one company if their clients do not send `X-Company-Code`.
No live memberships or company data are changed by this implementation.

## Isolated tests

With JDK 21:

```text
gradlew test --tests "*CompanySelection*Tests"
```

The tests cover all/only membership listing, single-company compatibility,
multi-company login, required selection, unauthorized selections, and real
JWT-authenticated read/write isolation through the API. Database integration
tests explicitly use in-memory H2, not `application-local.yml` or a live server.
