# Stackora Admin API — Step-by-Step Prompts

Give these to your AI **one at a time**, in order. Each step builds on the previous ones. Don't start the next
step until the current one works and its checks pass. The full reference is in `MIRROR_API_SPEC.md` if you
need to look something up.

---

## Step 0 — Context (paste once, at the start)

> I'm building a REST/JSON API backed by MongoDB, in small steps. I'll give you one requirement at a time.
> Build only what each step asks for, and don't add features from later steps.
>
> These conventions apply to every step:
> - All routes are under `/api`.
> - JSON field names are camelCase. Timestamps are ISO-8601 UTC strings (e.g. `2026-11-30T10:15:30.123Z`).
> - Every entity has a string id that the client chooses. It's stored as Mongo `_id` and can't be changed.
>   On `PUT`, the id in the path wins and any id in the body is ignored.
> - If a boolean like `active` is missing from a request, treat it as `false`.
> - List endpoints return a plain JSON array, sorted case-insensitively by display name.

---

## Step 1 — Project skeleton + error format

> Set up the project:
> - Read the HTTP port from env `PORT` (default `8080`).
> - Read the MongoDB connection from env `MONGODB_URI` (default `mongodb://localhost:27017/stackora_admin`).
> - Enable CORS on `/api/**`: allowed origins come from config (default `http://localhost:4200`), and allowed
>   methods are GET, POST, PUT, PATCH, DELETE and OPTIONS.
>
> Add a global error handler that returns RFC 7807 Problem Details (`Content-Type: application/problem+json`):
> ```json
> { "type": "about:blank", "title": "...", "status": 404, "detail": "...", "instance": "/api/..." }
> ```
> Create four error kinds:
> - NotFound: 404, title `Not found`, detail `"<Entity> '<id>' was not found"`
> - Conflict: 409, title `Conflict`
> - Validation: 400, title `Validation failed`
> - Forbidden: 403, title `Forbidden`
>
> Field-validation failures return 400 with title `Validation failed` and detail `One or more fields are invalid`.
> They also include an `errors` object that maps each field path to its first error message, e.g.
> `{"userId": "must not be blank"}`.

**Check:** the app starts and connects to Mongo. An unknown route doesn't crash the app.

---

## Step 2 — Users (basic CRUD, no roles yet)

> Add a `users` collection and these endpoints:
> - `GET /api/users`: list, sorted by `userName` (case-insensitive)
> - `POST /api/users`: create, returns 201
> - `GET /api/users/{userId}`: read
> - `PUT /api/users/{userId}`: full update
> - `DELETE /api/users/{userId}`: delete, returns 204
>
> Request fields:
> - `userId`: required, max 64, regex `^[A-Za-z0-9._@-]+$`, message
>   `"must not contain spaces; use letters, digits, . _ @ or -"`
> - `userName`: required (not blank), max 128, trimmed before saving
> - `email`: optional, must be a valid email, max 256. Trim it; if it's blank, store `null`.
> - `active`: boolean
>
> Stored document: `{ _id: userId, userName, email, active, createdAt, updatedAt }`.
> Set `createdAt` on create only. Set `updatedAt` on every write.
>
> Response: `{ userId, userName, email, active, createdAt, updatedAt }`.
>
> Errors:
> - Creating a user that already exists returns 409 `"User '<id>' already exists"`.
> - A missing user returns 404 `"User '<id>' was not found"`.
> - Run field validation before the duplicate check.

**Check:** create `jdoe`. Creating it again returns 409. Creating `"j doe"` returns 400 with `errors.userId`.

---

## Step 3 — Roles (basic CRUD, no app access yet)

> Add a `roles` collection with the same five endpoints under `/api/roles`. Sort the list by `roleName`.
>
> Request fields:
> - `roleId`: required, max 64, regex `^[A-Za-z0-9_-]+$`, message
>   `"must not contain spaces; use letters, digits, _ or -"`
> - `roleName`: required, max 128, trimmed
> - `description`: optional, max 1024
> - `active`: boolean
>
> Stored document: `{ _id: roleId, roleName, description, active, createdAt, updatedAt }`.
> Response: `{ roleId, roleName, description, active, createdAt, updatedAt }`.
>
> Errors: a duplicate returns 409 `"Role '<id>' already exists"`. A missing role returns 404 `"Role '<id>' was not found"`.

---

## Step 4 — Assign roles to users

> Add `roleIds` (string array) and `primaryRoleId` (string) to users, in the request, the stored document and the response.
> - If `roleIds` is null, treat it as `[]`. Remove duplicates but keep the order. Blank items aren't allowed.
> - Any id in `roleIds` that doesn't exist returns 400 `"Unknown roles [X, Y]"`.
> - If `roleIds` is empty: `primaryRoleId` must be null or blank, otherwise 400
>   `"primaryRoleId must be one of the user's roles"`. Store `null`.
> - If `roleIds` isn't empty: `primaryRoleId` is required and must be in `roleIds`, otherwise 400
>   `"primaryRoleId is required and must be one of the user's roles"`.
>
> Change role deletion: if any user has the role in `roleIds`, return 409
> `"Role '<id>' is assigned to users [u1, u2]; unassign it first"`.

**Check:** a user with roles `[VIEWER]` and no primary role gets 400. Deleting `VIEWER` while `jdoe` has it gets 409.

---

## Step 5 — Apps (basic CRUD)

> Add an `apps` collection with the five endpoints under `/api/apps`. Sort the list by `name`.
>
> Request fields:
> - `appId`: required, max 64, regex `^[a-z0-9][a-z0-9-]*$`, message `"must be lowercase letters, digits and dashes"`
> - `name`: required, max 128, trimmed
> - `description`: optional, max 1024
> - `url`: required, max 2048, regex `^(https?://|/).*`, message
>   `"must be an absolute http(s) URL or a path starting with /"`, trimmed
> - `active`: boolean
>
> Stored document: `{ _id: appId, name, description, url, active, createdAt, updatedAt }`.
> The response has the same fields, with `appId` in place of `_id`.
>
> Errors: a duplicate returns 409 `"App '<id>' already exists"`. A missing app returns 404 `"App '<id>' was not found"`.

---

## Step 6 — App integration type

> Add these fields to apps:
> - `integrationType`: required enum, `IFRAME` or `NATIVE_FEDERATION`
> - `federation`: optional object `{ exposedModule, componentName }`. Both are required strings, max 128 each.
>
> Rules:
> - If the type is `NATIVE_FEDERATION` and there's no `federation`, return 400
>   `"federation (exposedModule, componentName) is required for NATIVE_FEDERATION apps"`.
> - If the type is `IFRAME`, store `federation` as `null`, even if the request sent one.

---

## Step 7 — App access flags

> Add `accessFlags` to apps: an array of `{ code, description }`.
> - `code`: required, max 64, regex `^[A-Z][A-Z0-9_]*$`, message `"must be UPPER_SNAKE_CASE, e.g. USERDETAILS_READ"`
> - `description`: optional, max 256
> - If the array is null, store `[]`. Items can't be null.
> - Duplicate codes in the same app return 400 `"Duplicate access flag '<code>'"`.
> - Field errors use indexed paths, e.g. `accessFlags[0].code`.

---

## Step 8 — App status toggle

> Add `PATCH /api/apps/{appId}/status` with body `{ "active": true|false }`.
> - `active` is required here: if it's missing or null, return 400.
> - Change only `active` and `updatedAt`, and return the full app.

---

## Step 9 — Role → app grants

> Add `appAccess` to roles: an array of `{ appId, allFeatures, flags[] }`.
> - `appId` is required (not blank). `allFeatures` is a boolean. `flags` is a string array with no blank items.
> - If `appAccess` is null, use `[]`. Items can't be null.
> - Normalize each grant: if `allFeatures` is true, or `flags` is null, set `flags` to `[]`. Otherwise remove
>   duplicate flags, keeping the order.
>
> Check each grant:
> - If the same `appId` appears twice, return 400 `"App '<appId>' is listed more than once"`.
> - If the app doesn't exist, return 400 `"Unknown app '<appId>'"`.
> - If `allFeatures` is false, every flag must be a code defined on that app. Otherwise return 400
>   `"App '<appId>' does not define flags [X, Y]"`.

---

## Step 10 — Keep apps and roles consistent

> 1. **App delete:** if any role has a grant for this app (Mongo query `{ "appAccess.appId": appId }`), return 409
>    `"App '<id>' is granted by roles [R1, R2]; remove it from those roles first"`.
> 2. **App update cascade:** if an update removes flag codes from an app, remove those codes from `flags`
>    in every role grant for that app. Leave everything else in those roles unchanged.

**Check:** a role grants `demo` with `[A, B]`. Update `demo` so it only defines `A`. The role's grant is now `[A]`.

---

## Step 11 — App icons

> Store the app icon inside the app document as `icon: { contentType, data: <binary> }`, or `null` if there's no icon.
> - `PUT /api/apps/{appId}/icon`: a `multipart/form-data` upload with part name `file`.
>   - The file is required and can't be empty, otherwise 400 `"Icon file is required"`.
>   - The content type must be one of `image/png, image/jpeg, image/svg+xml, image/webp, image/gif`, otherwise 400
>     `"Icon must be one of [...]"`.
>   - Max 256 KB, otherwise 400 `"Icon must be at most 256 KB"`. Limit the whole request to 1 MB.
>   - Set `updatedAt`. Return the app.
> - `DELETE /api/apps/{appId}/icon`: remove the icon, set `updatedAt`, and return the app.
> - `GET /api/apps/{appId}/icon`: return the raw bytes. If there's no icon, return 404 `"Icon for app '<id>' was not found"`.
>   Response headers:
>   - `Content-Type: <stored type>`
>   - `Cache-Control: max-age=86400`
>   - `X-Content-Type-Options: nosniff`
>   - `Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; sandbox`
>
> Never put the icon bytes in JSON. Instead, add `iconUrl` to the app response:
> `"/api/apps/{appId}/icon?v={updatedAt as epoch millis}"`, or `null` if there's no icon.

---

## Step 12 — Effective user access

> Add `GET /api/user-access/{userId}`. A missing user returns 404.
>
> Response:
> ```jsonc
> {
>   "userId", "userName", "email", "active",
>   "primaryRole": { "roleId", "roleName", "active" } | null,
>   "roles": [ { "roleId", "roleName", "active" } ],   // in the user's roleIds order; skip roles that no longer exist
>   "apps": [ { "appId", "name", "description", "iconUrl", "url", "integrationType", "federation",
>               "accessFlags": [ { "code", "description" } ], "grantedVia": ["ROLE_A"] } ]
> }
> ```
> How to work out `apps`:
> 1. If the user is inactive, return `apps: []`. `roles` and `primaryRole` are still returned.
> 2. Go through the user's `roleIds` in order, and skip roles that are missing or **inactive**. For each grant, collect
>    per app, keeping the order each app was first seen:
>    - add the role id to `grantedVia`
>    - set `allFeatures` to true if any grant had it
>    - add the grant's `flags` to the collected set
> 3. Drop apps that are missing or **inactive**.
> 4. `accessFlags`: take the app's own flags, in the app's order. If `allFeatures`, keep all of them; otherwise keep
>    only the ones whose code is in the collected set.
> 5. Sort the apps by `name`, case-insensitively.

**Check:** user with roles ADMIN (allFeatures on demo) and VIEWER (`[USERDETAILS_READ]` on demo). The result has
one app with all of demo's flags and `grantedVia: ["ADMIN","VIEWER"]`.

---

## Step 13 — Dev sign-in + JWT

> Add `POST /api/session` with body `{ "userId": "..." }`. `userId` is required and can't be blank. No password is
> checked; this is dev-only.
> - A missing user returns 404. An inactive user returns 403 `"User '<id>' is inactive"`.
> - Response: `{ "userToken": "<jwt>", "expiresAt": "<ISO>", "access": <the Step 12 response> }`.
>
> The JWT uses HS256:
> - Header `{"alg":"HS256","typ":"JWT"}`, base64url-encoded without padding.
> - Signed with HMAC-SHA256 using env `STACKORA_TOKEN_SECRET`, default `dev-only-secret-change-me-0123456789abcdef`.
>   If the secret is shorter than 32 characters, the app must refuse to start.
> - Claims, in this order:
>   - `iss`: config value, default `stackora-admin`
>   - `sub`: userId
>   - `name`: userName
>   - `roles`: [roleIds]
>   - `primaryRole`: roleId or null
>   - `apps`: `{ appId: [effective flag codes] }`
>   - `iat`
>   - `exp`: `iat` + TTL (configurable, default 8h)

---

## Step 14 — Contract endpoint

> Add `GET /api/contract`, which returns this static JSON exactly:
> *(copy the JSON block from section 7 of `MIRROR_API_SPEC.md`)*

---

## Step 15 — Demo seed data

> When the app starts and the `apps` collection is empty, seed the demo data below. Skip seeding when env
> `STACKORA_SEED=false`.
> - **App** `demo-iframe`:
>   - name "Demo iFrame App"
>   - description "Sample sub-app that displays the user context it receives from the host."
>   - url from env `STACKORA_DEMO_APP_URL` (default `http://localhost:4200/sample-apps/iframe-demo.html`)
>   - `IFRAME`, active
>   - flags: `USERDETAILS_READ` "View user details", `USERDETAILS_WRITE` "Edit user details", `REPORTS_VIEW` "View reports"
>   - SVG icon (`image/svg+xml`):
>     `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="14" fill="#0d6efd"/><path d="M18 22h28v4H18zm0 8h28v4H18zm0 8h18v4H18z" fill="#fff"/></svg>`
> - **Roles**:
>   - `ADMIN` "Administrator", "Full access to every feature", active, grant `demo-iframe` with allFeatures
>   - `VIEWER` "Viewer", "Read-only access", active, grant `demo-iframe` with flags `[USERDETAILS_READ]`
> - **Users**:
>   - `admin` "Admin User" `admin@stackora.local`, active, roles `[ADMIN, VIEWER]`, primary `ADMIN`
>   - `jdoe` "John Doe" `jdoe@stackora.local`, active, roles `[VIEWER]`, primary `VIEWER`

---

## Step 16 — Final review (optional)

> Review the whole API against these rules and fix any gaps:
> - Check order on create: field validation (400), then duplicate check (409), then business rules (400).
> - Check order on update: field validation, then 404, then business rules.
> - `updatedAt` changes on create, update, status change, icon upload and icon removal. `createdAt` never changes.
> - All three list endpoints are sorted case-insensitively by display name.
> - Every error uses the Problem Details format from Step 1.





12b-1: Page response + paging for users

Add server-side paging to GET /api/users.

Create a generic response type PageResponse<T>:
{ "items": [ ... ], "page": 0, "size": 20, "totalItems": 135, "totalPages": 7 }

totalPages is ceil(totalItems / size), and 0 when there are no items.

GET /api/users now accepts these query parameters:
page: 0-based, default 0. If it's negative, return 400.
size: default 20. If it's less than 1, return 400. If it's above 100, use 100 (cap it, don't error).

The 400s use the existing problem-detail format (title Validation failed), with the parameter under
errors, e.g. {"page": "must be greater than or equal to 0"}.

Query Mongo with skip/limit plus a separate count. Don't load all users into memory.
Sort by userName case-insensitively, then by _id so the order is stable. Use a Mongo collation with
strength 2. If the in-memory test Mongo doesn't support collation, tell me; don't silently drop it.
Each item in items keeps the existing UserResponse shape. Don't change any other endpoint.

Tests: with 25 users, ?size=10&page=2 returns 5 items and totalPages: 3. A page past the end returns
items: [] with the correct totals. size=500 is capped at 100. page=-1 returns 400.

12b-2: Search + filters for users

Add optional filters to GET /api/users, combined with AND:

search: case-insensitive "contains" match on _id (userId), userName or email, combined with OR.
Trim it. If it's blank, ignore it.
Escape regex special characters (e.g. Pattern.quote), so a.b only matches the literal text
"a.b", and .* doesn't match everything.
roleId: only users whose roleIds array contains this value.
active: true or false. If it's absent, return both.

totalItems and totalPages must count only the filtered users.

Tests: search=DOE finds jdoe, and so does search=stackora.local (matched in email). search=.* matches
nothing unless a user's text contains ".*". roleId=VIEWER&active=true filters correctly. Filters and paging work
together.

12b-3: Paging + search for roles

Apply the same paging to GET /api/roles, using the same PageResponse, the same page/size rules and the same
400 errors:

search: case-insensitive "contains" on _id (roleId), roleName or description, regex-escaped.
Sort by roleName case-insensitively, then by _id.
Items keep the existing RoleResponse shape.

Don't change GET /api/apps (it stays a plain array), GET /api/user-access/{userId}, the get-by-id endpoints,
or create, update and delete. Internal code that needs every user or role, such as checking which users have a
role before deleting it, must keep using its own queries, not the paged endpoint.

12b-4: Indexes + docs

Create Mongo indexes at startup (idempotent):
users.userName, with collation strength 2 if supported
users.roleIds
roles.roleName, with collation strength 2 if supported
roles.appAccess.appId
Update the OpenAPI/Swagger docs for both list endpoints: the query parameters, their defaults and limits, and
the PageResponse shape.
Update the README's endpoint table.

Check: the app starts twice in a row without index errors. All existing tests still pass.
