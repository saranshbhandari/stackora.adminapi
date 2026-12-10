# Stackora Admin API — Spec for Building a Mirror

> Paste this whole file into your AI with a line like:
> "Build an API that matches this spec exactly, using <your stack>. Keep every path, field name, status code,
> validation rule and side effect."

## 1. Overview

A REST/JSON admin backend for a dashboard ("host") that embeds sub-apps. It manages:

- **Apps**: sub-apps shown in the dashboard, loaded either as an iframe or as a Native Federation remote.
- **Roles**: which apps a role can open, and which feature flags on each app.
- **Users**: which roles a user holds, plus one primary role.
- **User access**: a computed view of the apps and flags a user effectively has.
- **Session**: a dev sign-in that returns a signed JWT the host passes to sub-apps.

The original uses Spring Boot 4 / Java 21 / MongoDB. Defaults: port `8080` (env `PORT`), Mongo URI
`mongodb://localhost:27017/stackora_admin` (env `MONGODB_URI`). Every route is under `/api`. There is
**no authentication** on any endpoint.

General conventions:
- JSON field names are camelCase.
- Timestamps are ISO-8601 UTC strings, e.g. `"2026-11-30T10:15:30.123Z"`.
- Enums are serialized as their names (`"IFRAME"`).
- If a boolean field such as `active` is missing or `null` in a request, it is treated as `false`. Exception: `PATCH /status`, where it is required.
- Each entity's id is a natural key the client chooses. It is stored as the Mongo `_id` and cannot be changed after
  create. On `PUT`, the id in the request body is ignored and the id in the path is used.
- List endpoints return a plain JSON array, unpaginated, sorted case-insensitively by display name.
- CORS on `/api/**`: allowed origins come from config (default `http://localhost:4200`). Allowed methods are
  GET, POST, PUT, PATCH, DELETE and OPTIONS.

---

## 2. MongoDB collections

The database is `stackora_admin` and has three collections. (Spring also writes a `_class` field to every document. A mirror
can leave it out.)

### 2.1 `apps`
```jsonc
{
  "_id": "demo-iframe",                 // appId
  "name": "Demo iFrame App",
  "description": "Sample sub-app ...",  // nullable
  "url": "http://localhost:4200/sample-apps/iframe-demo.html",
  "integrationType": "IFRAME",          // "IFRAME" | "NATIVE_FEDERATION"
  "federation": {                       // null unless NATIVE_FEDERATION
    "exposedModule": "./Component",
    "componentName": "AppComponent"
  },
  "active": true,
  "accessFlags": [
    { "code": "USERDETAILS_READ",  "description": "View user details" },
    { "code": "USERDETAILS_WRITE", "description": "Edit user details" }
  ],
  "icon": {                             // null when no icon; stored inline
    "contentType": "image/svg+xml",
    "data": BinData(0, "...")           // raw bytes, max 256 KB
  },
  "createdAt": ISODate("..."),
  "updatedAt": ISODate("...")
}
```

### 2.2 `roles`
```jsonc
{
  "_id": "VIEWER",                      // roleId
  "roleName": "Viewer",
  "description": "Read-only access",    // nullable
  "active": true,
  "appAccess": [
    { "appId": "demo-iframe", "allFeatures": false, "flags": ["USERDETAILS_READ"] },
    { "appId": "other-app",   "allFeatures": true,  "flags": [] }   // flags always [] when allFeatures
  ],
  "createdAt": ISODate("..."),
  "updatedAt": ISODate("...")
}
```
Queried by `{ "appAccess.appId": <appId> }`.

### 2.3 `users`
```jsonc
{
  "_id": "jdoe",                        // userId
  "userName": "John Doe",
  "email": "jdoe@stackora.local",       // nullable (blank → null)
  "active": true,
  "roleIds": ["VIEWER"],                // ordered, de-duplicated
  "primaryRoleId": "VIEWER",            // null iff roleIds is empty
  "createdAt": ISODate("..."),
  "updatedAt": ISODate("...")
}
```
Queried by `{ "roleIds": <roleId> }`.

Relationships: `users.roleIds[]` → `roles._id`, and `roles.appAccess[].appId` → `apps._id`. Flag codes in
`roles.appAccess[].flags[]` → `apps.accessFlags[].code`.

---

## 3. Endpoints

| Method | Path | Success | Body / Response |
| --- | --- | --- | --- |
| GET | `/api/apps` | 200 | `AppResponse[]` sorted by `name` (case-insensitive) |
| POST | `/api/apps` | 201 | `AppRequest` → `AppResponse` |
| GET | `/api/apps/{appId}` | 200 | `AppResponse` |
| PUT | `/api/apps/{appId}` | 200 | `AppRequest` → `AppResponse` (full replace; `appId` in body ignored) |
| PATCH | `/api/apps/{appId}/status` | 200 | `{ "active": true }` → `AppResponse` |
| DELETE | `/api/apps/{appId}` | 204 | — |
| PUT | `/api/apps/{appId}/icon` | 200 | `multipart/form-data`, part name `file` → `AppResponse` |
| DELETE | `/api/apps/{appId}/icon` | 200 | → `AppResponse` (icon removed) |
| GET | `/api/apps/{appId}/icon` | 200 | raw image bytes (see 3.1) |
| GET | `/api/roles` | 200 | `RoleResponse[]` sorted by `roleName` |
| POST | `/api/roles` | 201 | `RoleRequest` → `RoleResponse` |
| GET | `/api/roles/{roleId}` | 200 | `RoleResponse` |
| PUT | `/api/roles/{roleId}` | 200 | `RoleRequest` → `RoleResponse` |
| DELETE | `/api/roles/{roleId}` | 204 | — |
| GET | `/api/users` | 200 | `UserResponse[]` sorted by `userName` |
| POST | `/api/users` | 201 | `UserRequest` → `UserResponse` |
| GET | `/api/users/{userId}` | 200 | `UserResponse` |
| PUT | `/api/users/{userId}` | 200 | `UserRequest` → `UserResponse` |
| DELETE | `/api/users/{userId}` | 204 | — |
| GET | `/api/user-access/{userId}` | 200 | `UserAccessResponse` |
| POST | `/api/session` | 200 | `{ "userId": "admin" }` → `SessionResponse` |
| GET | `/api/contract` | 200 | static JSON (see 7) |

Swagger UI is served at `/swagger-ui.html` (optional for a mirror).

### 3.1 Icon serving
`GET /api/apps/{appId}/icon` returns the stored bytes with these headers:
- `Content-Type: <stored contentType>`
- `Cache-Control: max-age=86400`
- `X-Content-Type-Options: nosniff`
- `Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; sandbox`

It returns 404 if the app has no icon ("Icon for app '<id>' was not found").

---

## 4. Request / response shapes and validation

### AppRequest
| Field | Type | Rules |
| --- | --- | --- |
| `appId` | string | required, max 64, regex `^[a-z0-9][a-z0-9-]*$` ("must be lowercase letters, digits and dashes") |
| `name` | string | required (not blank), max 128; trimmed on save |
| `description` | string? | max 1024 |
| `url` | string | required, max 2048, regex `^(https?://\|/).*` ("must be an absolute http(s) URL or a path starting with /"); trimmed |
| `integrationType` | enum | required: `IFRAME` \| `NATIVE_FEDERATION` |
| `federation` | object? | `{ exposedModule: required ≤128, componentName: required ≤128 }`. Required when `NATIVE_FEDERATION`; **stored as null** for `IFRAME` even if sent |
| `active` | boolean | default false |
| `accessFlags` | `AccessFlag[]`? | null → `[]`; items not null; codes must be unique |

`AccessFlag`: `code` is required, max 64, regex `^[A-Z][A-Z0-9_]*$` ("must be UPPER_SNAKE_CASE, e.g. USERDETAILS_READ").
`description` is optional, max 256.

`AppResponse`: `appId, name, description, url, integrationType, federation, active, accessFlags[], iconUrl,
createdAt, updatedAt`. `iconUrl` is `null` when there is no icon. Otherwise it is `"/api/apps/{appId}/icon?v={updatedAt epoch millis}"`,
which works as a cache-buster. The icon bytes themselves are never included in JSON.

Icon upload rules: the file is required and must not be empty. Its content type must be one of `image/png, image/jpeg, image/svg+xml,
image/webp, image/gif`, and it can be at most 256 KB. The multipart request limit is 1 MB. Uploading or removing an icon also bumps `updatedAt`.

### RoleRequest
| Field | Type | Rules |
| --- | --- | --- |
| `roleId` | string | required, max 64, regex `^[A-Za-z0-9_-]+$` ("must not contain spaces; use letters, digits, _ or -") |
| `roleName` | string | required, max 128; trimmed |
| `description` | string? | max 1024 |
| `active` | boolean | default false |
| `appAccess` | `AppAccessGrant[]`? | null → `[]`; items not null |

`AppAccessGrant`: `appId` is required (not blank) and `allFeatures` is a boolean. `flags` is a string array with no blank items.
**Normalization:** if `allFeatures` is true or `flags` is null, `flags` becomes `[]`. Otherwise duplicate flags are removed and order is preserved.

`RoleResponse`: `roleId, roleName, description, active, appAccess[], createdAt, updatedAt`.

### UserRequest
| Field | Type | Rules |
| --- | --- | --- |
| `userId` | string | required, max 64, regex `^[A-Za-z0-9._@-]+$` ("must not contain spaces; use letters, digits, . _ @ or -") |
| `userName` | string | required, max 128; trimmed |
| `email` | string? | valid email, max 256; blank → stored as null; trimmed |
| `active` | boolean | default false |
| `roleIds` | string[]? | null → `[]`; de-duplicated (order kept); no blank items |
| `primaryRoleId` | string? | see business rules |

`UserResponse`: `userId, userName, email, active, roleIds[], primaryRoleId, createdAt, updatedAt`.

### UserAccessResponse
```jsonc
{
  "userId": "admin", "userName": "Admin User", "email": "admin@stackora.local", "active": true,
  "primaryRole": { "roleId": "ADMIN", "roleName": "Administrator", "active": true },   // or null
  "roles": [ { "roleId": "ADMIN", "roleName": "Administrator", "active": true }, ... ],  // in user's roleIds order; missing roles skipped
  "apps": [
    {
      "appId": "demo-iframe", "name": "...", "description": "...", "iconUrl": "/api/apps/demo-iframe/icon?v=...",
      "url": "...", "integrationType": "IFRAME", "federation": null,
      "accessFlags": [ { "code": "USERDETAILS_READ", "description": "..." } ],  // full flag objects, in app's flag order
      "grantedVia": ["ADMIN", "VIEWER"]                                          // which of the user's roles grant it
    }
  ]
}
```

### SessionResponse
```jsonc
{ "userToken": "<JWT>", "expiresAt": "2026-11-30T18:00:00Z", "access": <UserAccessResponse> }
```

---

## 5. Business rules (must match)

**Order of checks on create:** bean/field validation (400) first, then the duplicate-id check (409), then business
validation (400). On update, the order is: field validation (400), existence (404), business validation (400).

**Timestamps:** `createdAt` is set once at create. `updatedAt` is set on every write: create, update, status change,
icon upload and icon removal.

### Apps
- Create with an existing `appId` returns 409 `"App '<id>' already exists"`.
- `NATIVE_FEDERATION` without `federation` returns 400 `"federation (exposedModule, componentName) is required for NATIVE_FEDERATION apps"`.
- Duplicate flag code returns 400 `"Duplicate access flag '<code>'"`.
- **Update cascade:** if an update removes flag codes from an app, those codes are also removed from the `flags` of every
  role grant for that app (`roles` where `appAccess.appId == appId`).
- **Delete** returns 409 if any role grants the app: `"App '<id>' is granted by roles [R1, R2]; remove it from those roles first"`.
- `PATCH /status` requires `active` (non-null boolean, otherwise 400) and changes only `active` and `updatedAt`.

### Roles
- Create with an existing `roleId` returns 409 `"Role '<id>' already exists"`.
- For each grant:
  - The same `appId` appearing twice returns 400 `"App '<appId>' is listed more than once"`.
  - An unknown app returns 400 `"Unknown app '<appId>'"`.
  - If `allFeatures` is false, every flag must be defined on the app. Otherwise 400 `"App '<appId>' does not define flags [X, Y]"`.
- **Delete** returns 409 if any user has the role: `"Role '<id>' is assigned to users [u1, u2]; unassign it first"`.

### Users
- Create with an existing `userId` returns 409 `"User '<id>' already exists"`.
- Any role id that doesn't exist returns 400 `"Unknown roles [X, Y]"`.
- If `roleIds` is empty, `primaryRoleId` must be null or blank, otherwise 400 `"primaryRoleId must be one of the user's roles"`.
  It is stored as null.
- If `roleIds` is non-empty, `primaryRoleId` must be present and in `roleIds`, otherwise 400
  `"primaryRoleId is required and must be one of the user's roles"`.
- Delete has no reference checks.

### Access resolution (`/api/user-access/{userId}` and session)
1. A missing user returns 404.
2. An **inactive user** gets `apps: []`, but `roles` and `primaryRole` are still returned.
3. Otherwise, walk the user's `roleIds` in order and skip roles that are missing or **inactive**. For each grant, collect per
   app (keeping the order each app was first seen): `grantedVia += roleId`, `allFeatures |= grant.allFeatures`, `flags ∪= grant.flags`.
4. Drop apps that are missing or **inactive**.
5. The effective flags are the app's own `accessFlags` (in the app's order), filtered to all of them if any grant had
   `allFeatures` (this includes flags added to the app later), or to those whose code is in the collected set.
6. Sort the resulting apps by `name`, case-insensitively.

### Session (`POST /api/session`)
- Body: `{ "userId": string (required, not blank) }`. No password is checked; this is a dev-only sign-in.
- An unknown user returns 404. An inactive user returns 403 `"User '<id>' is inactive"`.
- The token is an HS256 JWT. Header: `{"alg":"HS256","typ":"JWT"}`. It is base64url-encoded with no padding and signed with HMAC-SHA256 using
  `STACKORA_TOKEN_SECRET`, which must be **≥ 32 chars** or startup fails. The dev default is
  `dev-only-secret-change-me-0123456789abcdef`.
- Claims, in this order:
  ```jsonc
  { "iss": "stackora-admin", "sub": "<userId>", "name": "<userName>",
    "roles": ["ADMIN","VIEWER"], "primaryRole": "ADMIN",        // or null
    "apps": { "demo-iframe": ["USERDETAILS_READ", ...] },       // appId → effective flag codes
    "iat": <epoch s>, "exp": <iat + 8h> }
  ```
- TTL is configurable (default `8h`), as is the issuer (default `stackora-admin`).

---

## 6. Errors (RFC 7807 Problem Details)

Content type is `application/problem+json`. Shape:
```jsonc
{ "type": "about:blank", "title": "Not found", "status": 404,
  "detail": "App 'x' was not found", "instance": "/api/apps/x" }
```

| Case | Status | title | detail |
| --- | --- | --- | --- |
| Entity missing | 404 | `Not found` | `"<App\|Role\|User> '<id>' was not found"` |
| Duplicate / blocked by reference | 409 | `Conflict` | messages above |
| Business rule | 400 | `Validation failed` | messages above |
| Inactive user sign-in | 403 | `Forbidden` | `"User '<id>' is inactive"` |
| Field validation | 400 | `Validation failed` | `"One or more fields are invalid"` and an extra `errors` object mapping each field path to its first message, e.g. `{"appId":"must be lowercase letters, digits and dashes","accessFlags[0].code":"..."}` |

Standard framework messages are used where no custom message exists, e.g. `"must not be blank"`, `"size must be between 0 and 128"`,
`"must not be null"` and `"must be a well-formed email address"`.

---

## 7. `GET /api/contract` (static JSON)

This describes the message protocol between the host and its sub-apps. The API only serves this description;
the handshake itself runs in the dashboard and child apps. See `MIRROR_HANDSHAKE_STEPS.md` for the full
behaviour. Return it as is:
```json
{
  "protocol": "stackora",
  "version": 1,
  "envelope": {
    "protocol": "always \"stackora\"",
    "version": "contract version, currently 1",
    "type": "message type",
    "appId": "id of the sub-app sending or receiving the message",
    "appName": "display name of that sub-app",
    "correlationId": "optional; echoed back in replies",
    "payload": "type-specific body"
  },
  "subAppToHost": [
    { "type": "APP_READY", "payload": "{ appVersion? }", "description": "Sent once the sub-app can receive messages. Host answers with USER_CONTEXT." },
    { "type": "CONTEXT_REQUEST", "payload": "{}", "description": "Ask the host to re-send USER_CONTEXT, e.g. after a token expired." },
    { "type": "APP_ERROR", "payload": "{ message }", "description": "Sub-app reports a fatal error; host shows it to the user." },
    { "type": "NAVIGATE", "payload": "{ path }", "description": "Optional: ask the host to navigate (e.g. /dashboard)." }
  ],
  "hostToSubApp": [
    { "type": "USER_CONTEXT", "payload": "{ userToken, userId, userName, primaryRole, roles[], accessFlags[] }", "description": "Reply to APP_READY / CONTEXT_REQUEST. accessFlags are this app's flags only." },
    { "type": "CONTEXT_UPDATED", "payload": "same as USER_CONTEXT", "description": "Pushed when the signed-in user or their token changes." },
    { "type": "ERROR", "payload": "{ code: UNKNOWN_APP | NO_ACCESS, message }", "description": "The host refuses to hand out context." }
  ],
  "transports": {
    "IFRAME": "window.postMessage; host checks event.source and event.origin against the app URL and replies with targetOrigin set to the app origin",
    "NATIVE_FEDERATION": "host renders the exposed component and sets inputs hostContext (USER_CONTEXT payload) and hostBridge ({ send(msg), onMessage(cb) })"
  }
}
```

---

## 8. Seed data (only when the `apps` collection is empty; disable with `STACKORA_SEED=false`)

- **App** `demo-iframe`: name "Demo iFrame App", description "Sample sub-app that displays the user context it receives from the host.",
  url `STACKORA_DEMO_APP_URL` (default `http://localhost:4200/sample-apps/iframe-demo.html`), `IFRAME`, active.
  Flags: `USERDETAILS_READ` "View user details", `USERDETAILS_WRITE` "Edit user details", `REPORTS_VIEW` "View reports".
  Icon is an SVG (`image/svg+xml`):
  ```svg
  <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
    <rect width="64" height="64" rx="14" fill="#0d6efd"/>
    <path d="M18 22h28v4H18zm0 8h28v4H18zm0 8h18v4H18z" fill="#fff"/>
  </svg>
  ```
- **Roles**: `ADMIN` "Administrator" ("Full access to every feature", active, `demo-iframe` allFeatures).
  `VIEWER` "Viewer" ("Read-only access", active, `demo-iframe` flags `[USERDETAILS_READ]`).
- **Users**: `admin` "Admin User" `admin@stackora.local`, active, roles `[ADMIN, VIEWER]`, primary `ADMIN`.
  `jdoe` "John Doe" `jdoe@stackora.local`, active, roles `[VIEWER]`, primary `VIEWER`.

## 9. Config / env vars

| Env var | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | HTTP port |
| `MONGODB_URI` | `mongodb://localhost:27017/stackora_admin` | database |
| `STACKORA_TOKEN_SECRET` | `dev-only-secret-change-me-0123456789abcdef` | JWT HMAC key (≥ 32 chars) |
| `STACKORA_SEED` | `true` | seed demo data on empty DB |
| `STACKORA_DEMO_APP_URL` | `http://localhost:4200/sample-apps/iframe-demo.html` | seed app URL |
| CORS origins (config) | `http://localhost:4200` | allowed origins for `/api/**` |
