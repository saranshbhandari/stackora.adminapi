# User & Entitlement Manager UI — Step-by-Step Prompts

Screens for managing apps, roles and users, plus an **Access check** screen that shows what a user can open. They
all sit under one **User & Entitlement Manager** menu, with routes under `/entitlements/...`. The screens are based
on the existing admin UI (`stackora.adminui`).

```
User & Entitlement Manager
├── Apps            /entitlements/apps
├── Roles           /entitlements/roles
├── Users           /entitlements/users
└── Access check    /entitlements/access-check
```

**Scope**
- **No sign-in, no JWT.** API Step 13 is skipped, so the UI has no login page and calls the API directly.
- **No dashboard.** This app only manages apps and access. The dashboard that shows apps to users is a separate
  project. It reads `GET /api/user-access/{userId}` for the user's apps and flags, and follows
  `MIRROR_HANDSHAKE_STEPS.md` to pass user info to child apps.

**API Step 12b must be done first** (`MIRROR_API_STEP_12B.md`). The users and roles lists return
`{ items, page, size, totalItems, totalPages }`, and steps U7–U11 rely on that.

Give these prompts to your AI one at a time, in order.

---

## Step U0 — Context (paste once)

> I'm building an admin UI for an existing REST API, in small steps. Build only what each step asks for.
>
> - **Stack:** Angular (latest, standalone components, signals), Bootstrap 5, ng-bootstrap and bootstrap-icons.
> - **Backend:** all calls go to `/api/...`. In dev, proxy `/api` to `http://localhost:8080` (`proxy.conf.json`).
>   There is no authentication.
> - **Errors:** the API returns RFC 7807 problem details:
>   `{ title, status, detail, errors?: { "<field path>": "<message>" } }`.
> - **Entity ids** (`appId`, `roleId`, `userId`) are chosen by the user on create and can't be edited afterwards.
> - The API's response shapes are listed in step U2. Don't invent fields.

---

## Step U1 — Project skeleton + layout

> Create the Angular app with Bootstrap 5, ng-bootstrap and bootstrap-icons, plus the `/api` dev proxy.
>
> **Layout**
> - A dark top navbar with the brand "Stackora".
> - A left sidebar with one menu group, **User & Entitlement Manager** (icon `bi-shield-lock`). It's collapsible
>   and starts expanded, and it contains these links:
>   - Apps (`/entitlements/apps`, icon `bi-app-indicator`)
>   - Roles (`/entitlements/roles`, icon `bi-person-badge`)
>   - Users (`/entitlements/users`, icon `bi-people`)
>   - Access check (`/entitlements/access-check`, icon `bi-person-check`)
> - Highlight the active link. Keep it highlighted on sub-pages too, so `/entitlements/apps/new` highlights Apps.
>   The group header stays highlighted while any of its pages is open.
> - Define the menu as data (a list of groups, each with a label, an icon and child links), so more groups can be
>   added later without changing the sidebar's template.
> - The main content area is on the right. On a phone, the sidebar collapses behind a menu button in the navbar.
> - Every page starts with a breadcrumb: `User & Entitlement Manager / Apps`, or on forms
>   `User & Entitlement Manager / Apps / New app` or `… / Apps / <appId>`. Each part links back to its page.
>
> **Routes**
> - All pages are children of one parent route, `entitlements`, and every page is lazy-loaded.
> - `/` and `/entitlements` both redirect to `/entitlements/apps`. Unknown routes also redirect there.
> - Child routes: `apps`, `apps/new`, `apps/:appId`, `roles`, `roles/new`, `roles/:roleId`, `users`, `users/new`,
>   `users/:userId` and `access-check`.
> - Give each page a browser title like `Apps · User & Entitlement Manager`.
> - Enable component input binding, so route params and query params arrive as component inputs.
>
> Add a placeholder component for each page for now.

---

## Step U2 — Models + API client + error handling

> Create TypeScript models that match the API exactly:
> ```ts
> type IntegrationType = 'IFRAME' | 'NATIVE_FEDERATION';
> interface AccessFlag { code: string; description?: string | null }
> interface FederationConfig { exposedModule: string; componentName: string }
> interface App { appId; name; description?; url; integrationType; federation?: FederationConfig | null;
>                 active: boolean; accessFlags: AccessFlag[]; iconUrl?: string | null; createdAt?; updatedAt? }
> interface AppAccessGrant { appId: string; allFeatures: boolean; flags: string[] }
> interface Role { roleId; roleName; description?; active: boolean; appAccess: AppAccessGrant[]; createdAt?; updatedAt? }
> interface User { userId; userName; email?; active: boolean; roleIds: string[]; primaryRoleId?: string | null;
>                  createdAt?; updatedAt? }
> interface RoleSummary { roleId; roleName; active: boolean }
> interface AccessibleApp { appId; name; description?; iconUrl?; url; integrationType; federation?;
>                           accessFlags: AccessFlag[]; grantedVia: string[] }
> interface UserAccess { userId; userName; email?; active: boolean; primaryRole: RoleSummary | null;
>                        roles: RoleSummary[]; apps: AccessibleApp[] }
> interface Page<T> { items: T[]; page: number; size: number; totalItems: number; totalPages: number }
> interface Problem { title?; status?; detail?; errors?: Record<string, string> }
> ```
> Request types are the entity types without `createdAt`, `updatedAt` and `iconUrl`.
>
> Create these API services. URL-encode every id in a path with `encodeURIComponent`.
> - `AppsApi`: list, get, create, update, `setActive` (`PATCH /api/apps/{id}/status {active}`), delete,
>   `uploadIcon` (`PUT /api/apps/{id}/icon`, FormData with part `file`), `deleteIcon`.
> - `RolesApi`: `list({ search?, page?, size? })` returns `Page<Role>`; plus get, create, update, delete.
> - `UsersApi`: `list({ search?, roleId?, active?, page?, size? })` returns `Page<User>`; plus get, create, update, delete.
> - `UserAccessApi`: `get(userId)` calls `GET /api/user-access/{userId}`.
>
> Error handling:
> - Add an HTTP interceptor that shows every API error as a red toast.
>   - Status 0 shows "Cannot reach the API."
>   - Otherwise show `detail`, followed by `field: message` pairs from `errors` when there are any.
> - Let a request opt out of the toast through an `HttpContext` token (`SILENT_ERRORS`), for screens that show
>   their own error.
> - Add a toast service with `success(msg)` and `error(msg)`. Toasts appear bottom-right and close after 5 seconds.

---

## Step U3 — Shared components

> 1. **`<app-icon [iconUrl] [name] [size]>`**: if `iconUrl` is set, show `<img [src]=iconUrl>` with rounded corners.
>    Otherwise show a grey rounded square containing the uppercase first letter of `name` (`?` if empty). The icon
>    URL is relative (`/api/apps/x/icon?v=...`), so the proxy serves it.
> 2. **Confirm dialog**: a `ConfirmService.confirm(title, message)` that returns `Promise<boolean>`. Build it with an
>    ng-bootstrap modal that has a red "Delete" button and a "Cancel" button.
> 3. **Pager**: `<app-pager [page] [totalPages] (pageChange)>`. Use ng-bootstrap pagination, and hide it when
>    there's only one page.
> 4. **Search box**: a search input that emits its value 300 ms after the user stops typing, ignoring repeats.

---

## Step U4 — Apps list (`/entitlements/apps`)

> Table columns:
> - **App**: icon (32px), name, and appId in small grey text
> - **Integration**: a badge reading "iFrame" or "Native Federation"
> - **URL**: shortened
> - **Flags**: one monospace badge per flag code, with the description as a tooltip
> - **Status**: a toggle switch that calls `setActive`, then shows the toast "<name> activated" or "<name> deactivated"
> - **Actions**: Edit (goes to `/entitlements/apps/{appId}`) and Delete
>
> Above the table, add a title, a client-side search box (matching name or appId) and a "New app" button that goes
> to `/entitlements/apps/new`.
>
> Delete asks for confirmation ("Delete <name> (<appId>)?"), then calls the API.
> - On success, show a toast and reload the list.
> - If a role still grants the app, the API returns **409**, and the interceptor toasts its message (e.g. "App 'x'
>   is granted by roles [ADMIN]; remove it from those roles first"). Don't remove the row in that case.
>
> Show an empty row "No apps yet." when the list is empty. Apps are few, so the API returns a plain array and
> there's no paging.

---

## Step U5 — App form (`/entitlements/apps/new` and `/entitlements/apps/:appId`)

> Use a reactive form with two cards.
>
> **Details card**
> - **App ID**: required, max 64, pattern `^[a-z0-9][a-z0-9-]*$`. Disabled in edit mode.
> - **Name**: required, max 128.
> - **Description**: optional, textarea.
> - **Integration**: two toggle buttons, "iFrame" and "Native Federation".
> - **URL**: required, pattern `^(https?://|/).+`.
>   - Its label reads "App URL" for iFrame and "Remote entry URL" for Native Federation.
>   - Help text for iFrame: "Page loaded in the iframe."
>   - Help text for Native Federation: "URL of the remote's remoteEntry.json."
> - **Exposed module** (default `./Component`) and **Component export name**: required, but only shown and
>   validated for Native Federation.
> - **Active**: a switch, on by default.
>
> **Access flags card**
> - An "Add flag" button adds a row with **code** and **description** inputs and a remove (×) button.
> - Code: required, max 64, pattern `^[A-Z][A-Z0-9_]*$`, shown in a monospace font. The description is optional.
> - In edit mode, add a hint: "Removing a flag also removes it from every role that grants it."
>
> **Saving**
> - Mark all fields as touched. If anything is invalid, toast "Please fix the highlighted fields." and stop.
> - Build the request:
>   - Send `federation: null` for iFrame apps.
>   - Send `null` for an empty description.
>   - Trim the URL and the flag codes.
> - Call create or update. On success, toast "Saved <name>" and navigate to `/entitlements/apps`.
> - On error, keep the form as it is and show the API's field errors under the matching inputs (e.g.
>   `accessFlags[0].code`). The toast still appears.
>
> In edit mode, load the app and fill in the form, including one flag row per existing flag.

---

## Step U6 — App icon upload (inside the app form)

> Add a third card, "Icon", on the right side of the form:
> - **Preview**: show the current icon with `<app-icon>` at 96px, or a preview of the newly picked file.
> - **File input**: accepts `image/png, image/jpeg, image/svg+xml, image/webp, image/gif`.
>   - If the picked file isn't one of those types, toast "Icon must be a PNG, JPEG, SVG, WebP or GIF image." and
>     clear the input.
>   - If it's larger than 256 KB, toast "Icon must be at most 256 KB." and clear the input.
> - **Remove**: if the app already has an icon and no new file is picked, show a "Remove current icon" link. It
>   toggles to "Keep current icon".
> - **On save**: save the app first (create or update), then upload the new file, or call `deleteIcon` if
>   "remove" was chosen. Free preview object URLs when they're replaced.
>
> The API returns a new `iconUrl` (with a new `?v=`), so the list shows the new icon straight away.

---

## Step U7 — Roles list (`/entitlements/roles`)

> Columns:
> - **Role**: roleName, and roleId in monospace
> - **Description**
> - **App access**: for each grant, the app's icon and name, plus "All features" or "N flags". Look up app names
>   from `AppsApi.list()`.
> - **Status**: an Active/Inactive badge
> - **Actions**: Edit and Delete
>
> Use **server-side** search and paging: call `RolesApi.list({ search, page, size: 20 })`, put a search box above
> the table and the pager below it.
>
> Delete asks for confirmation. A **409** (role assigned to users) is shown by the interceptor's toast. Add a
> "New role" button.

---

## Step U8 — Role form (`/entitlements/roles/new` and `/entitlements/roles/:roleId`)

> **Role card**
> - **Role ID**: required, max 64, pattern `^[A-Za-z0-9_-]+$`, monospace font, placeholder `SUPPORT_AGENT`. Disabled
>   in edit mode.
> - **Role name**: required, max 128.
> - **Description**: optional.
> - **Active**: a switch.
>
> **App access card**: one row per app from `AppsApi.list()`.
> - Each row has a switch for "grant this app", the app's icon, its name and appId, and an "Inactive" badge if the
>   app is inactive.
> - When the switch is on, show two toggle buttons, **All features** (the default) and **Selected features**.
> - **All features** shows the hint "Grants every flag of this app, including flags added later."
> - **Selected features** shows one checkbox per flag defined on the app, with the description as a tooltip. If
>   the app has no flags, show "This app defines no flags."
>
> Keep the grants in a signal shaped `{ [appId]: { allFeatures, flags: Set<string> } }`.
>
> On save, build `appAccess` from the apps whose switch is on. Each grant is
> `{ appId, allFeatures, flags: allFeatures ? [] : [...flags] }`. Then create or update, toast "Saved <roleName>"
> and go back to the list. In edit mode, load the role and its apps together and fill in the grants.

---

## Step U9 — Users list (`/entitlements/users`)

> Columns:
> - **User**: userName, with `userId · email` in small grey text below
> - **Roles**: one badge per role, showing the role name
> - **Primary role**: a blue badge
> - **Status**: an Active/Inactive badge
> - **Actions**:
>   - **Check access**: an icon button that goes to `/entitlements/access-check?userId=<id>`
>   - **Edit**
>   - **Delete**: asks for confirmation
>
> Use **server-side** search, filters and paging. Call `UsersApi.list({ search, roleId, active, page, size: 20 })`
> with:
> - a search box that matches userId, userName and email
> - a role filter dropdown, filled from `RolesApi.list({ size: 100 })`
> - a status filter: All / Active / Inactive
>
> Keep `search`, `roleId`, `active` and `page` in the URL query string, so a refresh or a back navigation keeps
> them. To show role names, look up the role ids in the current page with the roles already loaded, and fall back
> to the raw id.

---

## Step U10 — User form (`/entitlements/users/new` and `/entitlements/users/:userId`)

> **User card**
> - **User ID**: required, max 64, pattern `^[A-Za-z0-9._@-]+$`. Disabled in edit mode.
> - **User name**: required, max 128.
> - **Email**: optional, must be a valid email.
> - **Active**: a switch.
>
> **Roles card**
> - **User roles**: a type-ahead multi-select.
>   - As the user types, call `RolesApi.list({ search, size: 10 })`.
>   - Selected roles appear as removable badges showing the role name. Inactive roles show an "Inactive" badge in
>     the suggestions.
> - **Primary role**: a select that lists only the selected roles.
>   - When exactly one role is selected, it becomes primary automatically.
>   - If the primary role is removed from the selection, clear the primary role.
>   - If roles are selected but no primary is chosen, mark the field invalid with "Pick one of the user's roles as
>     primary."
>
> On save, send the request `{ userId, userName, email: email || null, active, roleIds,
> primaryRoleId: roleIds.length ? primaryRoleId : null }`. Then toast "Saved <userName>" and go back to the list.
> In edit mode, load the user and fetch its roles' names so the badges show names, not ids.

---

## Step U11 — Access check (`/entitlements/access-check`)

> The goal of this page is to pick a user and see exactly which apps and flags they effectively have.
>
> **Search form**
> - A "User" type-ahead input. As the user types, call `UsersApi.list({ search, size: 10 })` and show
>   `userName (userId)` suggestions. Typing a raw userId and pressing Enter must also work.
> - A **Validate** button that shows a spinner while loading.
> - Store the chosen user in the URL as `?userId=`. If the page opens with `?userId=` (e.g. from the users list),
>   run the check immediately.
> - Call `UserAccessApi.get(userId)` with `SILENT_ERRORS`, because this page shows its own errors:
>   - **404**: a yellow alert, "No user with ID <id>."
>   - **Other errors**: a red alert with the error message.
>
> **Result: summary card**
> - userName, with `userId · email` below it
> - **Status**: an Active/Inactive badge
> - **Primary role**: a badge reading "<roleName> (<roleId>)", or "—" if there is none
> - **Roles**: one badge per role. Inactive roles get a grey badge with " (inactive)" and the tooltip
>   "Inactive role: grants nothing".
>
> If the user is inactive, add a grey alert: "This user is inactive, so no apps are accessible."
>
> **Result: "Accessible apps (N)" table**
> - **App**: icon, name and appId
> - **Integration**: a badge
> - **URL**
> - **Access flags**: monospace badges with the description as a tooltip, or "App access only, no flags" when there
>   are none
> - **Granted via**: one badge per role id
> - When there are no apps, show "No accessible apps."
>
> Finally, add a "Show raw response" button that toggles a dark `<pre>` block with the JSON.

---

## Step U12 — Polish + tests (optional)

> - Add a loading spinner on every list while it loads, and disable submit buttons while saving.
> - Navigating to an id that doesn't exist (404) shows an alert with a link back to the list.
> - Add unit tests for:
>   - the error interceptor (the toast text it builds from a problem detail)
>   - the user form's primary-role rules
>   - the role form's `appAccess` building
>   - the access-check page's 404 and inactive-user states
> - Check that every page works at phone width.
