# API Step 12b — Paging and Search for Users and Roles

Adds server-side paging, search and filters to `GET /api/users` and `GET /api/roles`, so they still work when
there are thousands of users or roles. Do this before the admin UI steps; U7, U9, U10 and U11 depend on it.

Give the four prompts (12b-1 to 12b-4) to your AI one at a time.

---

## Response format

Both list endpoints return this wrapper instead of a plain array:

```json
{
  "items": [ ... ],
  "page": 0,
  "size": 20,
  "totalItems": 135,
  "totalPages": 7
}
```

| Field | Meaning |
| --- | --- |
| `items` | The records on this page, each in the existing `UserResponse` / `RoleResponse` shape |
| `page` | The page that was asked for (starts at 0) |
| `size` | The page size actually used (capped at 100) |
| `totalItems` | How many records match the search and filters, across all pages |
| `totalPages` | `ceil(totalItems / size)`; `0` when nothing matches |

### Example: `GET /api/users?search=doe&page=0&size=2`

```json
{
  "items": [
    {
      "userId": "jdoe",
      "userName": "John Doe",
      "email": "jdoe@stackora.local",
      "active": true,
      "roleIds": ["VIEWER"],
      "primaryRoleId": "VIEWER",
      "createdAt": "2026-12-10T09:15:30.123Z",
      "updatedAt": "2026-12-10T09:15:30.123Z"
    },
    {
      "userId": "mdoe",
      "userName": "Mary Doe",
      "email": null,
      "active": false,
      "roleIds": [],
      "primaryRoleId": null,
      "createdAt": "2026-12-10T10:02:11.456Z",
      "updatedAt": "2026-12-10T10:05:47.890Z"
    }
  ],
  "page": 0,
  "size": 2,
  "totalItems": 3,
  "totalPages": 2
}
```

### Example: `GET /api/roles?search=admin`

```json
{
  "items": [
    {
      "roleId": "ADMIN",
      "roleName": "Administrator",
      "description": "Full access to every feature",
      "active": true,
      "appAccess": [ { "appId": "demo-iframe", "allFeatures": true, "flags": [] } ],
      "createdAt": "2026-12-10T09:15:30.123Z",
      "updatedAt": "2026-12-10T09:15:30.123Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### Edge cases

| Request | Result |
| --- | --- |
| Nothing matches | `{ "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }` |
| Page past the end, e.g. `page=5` | `items: []`, and `totalItems` / `totalPages` still show the real totals |
| `size=500` | Treated as `size=100`; the response shows `"size": 100` |
| `page=-1` or `size=0` | 400 problem detail (see below) |

```json
{
  "type": "about:blank",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid",
  "instance": "/api/users",
  "errors": { "page": "must be greater than or equal to 0" }
}
```

### Query parameters

| Parameter | Endpoints | Default | Rules |
| --- | --- | --- | --- |
| `page` | users, roles | `0` | 0-based; negative returns 400 |
| `size` | users, roles | `20` | less than 1 returns 400; above 100 is capped at 100 |
| `search` | users, roles | none | Case-insensitive "contains", regex-escaped. Users: `userId`, `userName`, `email`. Roles: `roleId`, `roleName`, `description` |
| `roleId` | users | none | Only users whose `roleIds` contain it |
| `active` | users | none | `true` or `false`; absent returns both |

Sorting is case-insensitive by `userName` / `roleName`, then by id, so the order between pages is stable.

---

## Step 12b-1 — Page response + paging for users

> Add server-side paging to `GET /api/users`.
>
> 1. Create a generic response type `PageResponse<T>`:
>    ```json
>    { "items": [ ... ], "page": 0, "size": 20, "totalItems": 135, "totalPages": 7 }
>    ```
>    `totalPages` is `ceil(totalItems / size)`, and `0` when there are no items.
> 2. `GET /api/users` now accepts these query parameters:
>    - `page`: 0-based, default `0`. If it's negative, return 400.
>    - `size`: default `20`. If it's less than 1, return 400. If it's above `100`, use `100` (cap it, don't error).
>
>    The 400s use the existing problem-detail format (title `Validation failed`), with the parameter under
>    `errors`, e.g. `{"page": "must be greater than or equal to 0"}`.
> 3. Query Mongo with skip/limit plus a separate count. Don't load all users into memory.
> 4. Sort by `userName` case-insensitively, then by `_id` so the order is stable. Use a Mongo collation with
>    strength 2. If the in-memory test Mongo doesn't support collation, tell me; don't silently drop it.
> 5. Each item in `items` keeps the existing `UserResponse` shape. Don't change any other endpoint.
>
> Tests: with 25 users, `?size=10&page=2` returns 5 items and `totalPages: 3`. A page past the end returns
> `items: []` with the correct totals. `size=500` is capped at 100. `page=-1` returns 400.

---

## Step 12b-2 — Search + filters for users

> Add optional filters to `GET /api/users`, combined with AND:
> - `search`: case-insensitive "contains" match on `_id` (userId), `userName` or `email`, combined with OR.
>   - Trim it. If it's blank, ignore it.
>   - **Escape regex special characters** (e.g. `Pattern.quote`), so `a.b` only matches the literal text
>     "a.b", and `.*` doesn't match everything.
> - `roleId`: only users whose `roleIds` array contains this value.
> - `active`: `true` or `false`. If it's absent, return both.
>
> `totalItems` and `totalPages` must count only the filtered users.
>
> Tests: `search=DOE` finds `jdoe`, and so does `search=stackora.local` (matched in email). `search=.*` matches
> nothing unless a user's text contains ".*". `roleId=VIEWER&active=true` filters correctly. Filters and paging work
> together.

---

## Step 12b-3 — Paging + search for roles

> Apply the same paging to `GET /api/roles`, using the same `PageResponse`, the same `page`/`size` rules and the same
> 400 errors:
> - `search`: case-insensitive "contains" on `_id` (roleId), `roleName` or `description`, regex-escaped.
> - Sort by `roleName` case-insensitively, then by `_id`.
> - Items keep the existing `RoleResponse` shape.
>
> Don't change `GET /api/apps` (it stays a plain array), `GET /api/user-access/{userId}`, the get-by-id endpoints,
> or create, update and delete. Internal code that needs every user or role, such as checking which users have a
> role before deleting it, must keep using its own queries, not the paged endpoint.

---

## Step 12b-4 — Indexes + docs

> 1. Create Mongo indexes at startup (idempotent):
>    - `users.userName`, with collation strength 2 if supported
>    - `users.roleIds`
>    - `roles.roleName`, with collation strength 2 if supported
>    - `roles.appAccess.appId`
> 2. Update the OpenAPI/Swagger docs for both list endpoints: the query parameters, their defaults and limits, and
>    the `PageResponse` shape.
> 3. Update the README's endpoint table.
>
> Check: the app starts twice in a row without index errors. All existing tests still pass.

---

## What to watch for

- **Breaking change.** The user and role list endpoints return `{ items, ... }` instead of a plain array. Anything
  already calling them needs updating; the admin UI steps already expect the new shape.
- **Search must escape special characters.** Otherwise someone can type a regex pattern into search and get
  unexpected or slow results. The `.*` test in 12b-2 catches this.
- **Collation in tests.** The in-memory Mongo used in tests (`mongo-java-server`) may not support collation. If
  your AI reports that, keep collation for real Mongo and skip only the sort-order test in the in-memory run. Don't
  let it replace collation with sorting in Java, which would load every user into memory.
- **Unchanged endpoints.** `GET /api/apps` stays a plain array, and `GET /api/user-access/{userId}` is unchanged.
