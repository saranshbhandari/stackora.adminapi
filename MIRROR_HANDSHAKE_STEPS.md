# Stackora Dashboard ↔ Child-App Handshake — Step-by-Step Prompts

This is how the dashboard (host) gives the signed-in user's info (`userToken`, `userId`, `userName`, roles,
flags) to a child app. It works over two transports:
- **iframe** apps use `window.postMessage`
- **Native Federation** apps get component inputs

It's taken from the real dashboard repo (`stackora.adminui`: `docs/INTEGRATION_CONTRACT.md`,
`src/app/core/app-connection.ts`, `src/app/pages/iframe-host.ts`, `src/app/pages/federated-host.ts`,
`public/sdk/stackora-bridge.js`).

**Where each part lives:**
- **API**: only issues the token (`POST /api/session`, API Step 13) and describes the protocol
  (`GET /api/contract`, API Step 14). Nothing else in the handshake touches the API.
- **Dashboard (frontend)**: Steps H1–H4, H6 and H8.
- **Child apps**: Steps H5 and H7.

Give these to your AI one at a time, after the API steps are done (or at least Step 13).

---

## How it works (paste once, at the start)

> The dashboard hosts child apps. A child app must never receive user info until it says it is ready.
>
> ```
> User signs in on dashboard ──► POST /api/session { userId } ──► { userToken, expiresAt, access }
>                                                                   (dashboard keeps this as "session")
> User opens app X
>   Dashboard loads X (iframe or Native Federation)
>   X ──► APP_READY ──────────────────────────► Dashboard   (checks source, origin, appId)
>   X ◄── USER_CONTEXT { userToken, userId, ... } ◄── Dashboard
>   ...later...
>   X ──► CONTEXT_REQUEST ────────────────────► Dashboard   (e.g. token expired)
>   X ◄── USER_CONTEXT ◄──────────────────────── Dashboard
>   Session refreshed / flags changed:
>   X ◄── CONTEXT_UPDATED  (or ERROR NO_ACCESS if access was removed)
> ```
> Every message in both directions uses the same JSON envelope:
> ```json
> { "protocol": "stackora", "version": 1, "type": "APP_READY",
>   "appId": "demo-iframe", "appName": "Demo iFrame App",
>   "correlationId": "optional; echoed back in the reply", "payload": {} }
> ```
> `appId` and `appName` always identify the child app: the sender for child → host messages, the target for host → child.

---

## Step H1 — Shared contract types (dashboard)

> Create a contract module that exports these:
> - `PROTOCOL = 'stackora'`, `CONTRACT_VERSION = 1`
> - `SubAppMessageType = 'APP_READY' | 'CONTEXT_REQUEST' | 'APP_ERROR' | 'NAVIGATE'` (child → host)
> - `HostMessageType = 'USER_CONTEXT' | 'CONTEXT_UPDATED' | 'ERROR'` (host → child)
> - `StackoraMessage { protocol, version, type, appId, appName, correlationId?, payload? }`
> - `UserContext`:
>   ```ts
>   { userToken: string;          // the JWT from POST /api/session
>     userId: string; userName: string;
>     primaryRole: string | null; // roleId
>     roles: string[];            // the user's ACTIVE roleIds only
>     accessFlags: string[]; }    // flag codes the user holds on THIS app only
>   ```
> - `HostErrorCode = 'UNKNOWN_APP' | 'NO_ACCESS'`
> - `HostBridge { send(message): void; onMessage(listener): () => void /* unsubscribe */ }`
> - `isStackoraMessage(data)`: returns true only if `data` is an object, `protocol === 'stackora'`, and both `type`
>   and `appId` are strings.

---

## Step H2 — Dashboard session (sign-in + storage)

> Add a session store to the dashboard:
> - `signIn(userId)`: call `POST /api/session { userId }` and keep the whole response
>   `{ userToken, expiresAt, access }` as the current session.
> - Save it in `sessionStorage` under key `stackora.session`. When the page loads, restore it only if
>   `expiresAt` is still in the future. If storage isn't available (private mode), keep it in memory only and
>   don't crash.
> - `refresh()`: call `signIn` again for the current user. Call it every time the dashboard page loads, so that
>   admin changes and token expiry are picked up.
> - `signOut()`: clear the session and the storage.
> - Make the session observable (signal/observable), because open child apps must react when it changes (H3).
> - Add a route guard: pages that host apps require a session; otherwise redirect to the login page.

---

## Step H3 — Connection logic (transport-independent)

> Create an `AppConnection` class for ONE hosted child app. It knows nothing about iframes or federation.
> Its constructor takes:
> - `app`: the `AccessibleApp` from `session.access.apps`
> - `post(message)`: a function that sends a message to the child
> - `events`: `{ ready(), error(message), navigate(path) }`
> - `session`: the current session
>
> It keeps a flag `ready = false`.
>
> `receive(message)` handles a message that has already passed the transport checks:
> 1. If `message.appId !== app.appId`, send `ERROR`
>    `{ code: 'UNKNOWN_APP', message: "This frame hosts '<app.appId>', not '<message.appId>'" }` and stop.
> 2. `APP_READY`: set `ready = true`, call `events.ready()`, and send `USER_CONTEXT` with `context()`.
> 3. `CONTEXT_REQUEST`: if ready, send `USER_CONTEXT`. If not ready, **ignore it**.
> 4. `APP_ERROR`: call `events.error(payload.message ?? 'Unknown error')`.
> 5. `NAVIGATE`: if `payload.path` is a string that starts with `/` and does not start with `//`, call
>    `events.navigate(path)`. Otherwise ignore it.
>
> `updateSession(session)`: store the new session, then find this app in `session.access.apps`.
> - If it's not there and `ready` is true, send `ERROR { code: 'NO_ACCESS', message: 'Access to this app was revoked' }`.
> - If it is there, update `app` (flags may have changed), and if `ready` is true, send `CONTEXT_UPDATED` with `context()`.
>
> `context()` returns:
> - `userToken`: the session's `userToken`
> - `userId`, `userName`: from `access`
> - `primaryRole`: `access.primaryRole?.roleId ?? null`
> - `roles`: `access.roles`, keeping only active ones, mapped to `roleId`
> - `accessFlags`: `app.accessFlags` mapped to `code`
>
> Every message it sends uses the envelope with `appId`/`appName` set to the hosted app. It copies the incoming
> `correlationId` when replying.
>
> Write unit tests for every rule above.

---

## Step H4 — iframe transport (dashboard side)

> Create an iframe host component that takes `app` and `events`:
> - Render `<iframe [src]="app.url">` with
>   `sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-downloads allow-modals"` and
>   `referrerpolicy="strict-origin"`.
> - Work out `appOrigin = new URL(app.url, window.location.href).origin`.
> - Listen to `window` `message` events, and **ignore** any event unless all of these hold:
>   - `event.source === iframe.contentWindow`
>   - `event.origin === appOrigin`
>   - `isStackoraMessage(event.data)`
>   - a session exists
> - On the first valid message, create the `AppConnection`. Its `post` must be
>   `iframe.contentWindow.postMessage(msg, appOrigin)`, and **never** use `'*'`. Then pass every valid message to
>   `connection.receive`.
> - When the session changes, call `connection.updateSession(session)`.
> - Remove the listener when the component is destroyed.
> - Don't reload the iframe when the session refreshes. Only reload it when the URL string itself changes.

---

## Step H5 — Child-app SDK for iframe apps (`/sdk/stackora-bridge.js`)

> Write a plain-JS script (no build step) served by the dashboard at `/sdk/stackora-bridge.js`. It defines
> `window.StackoraBridge = { connect, PROTOCOL, VERSION }`.
>
> `connect({ appId, appName, hostOrigin?, appVersion?, onContext?, onError?, timeoutMs? })` returns a Promise of `UserContext`:
> - If `appId` or `appName` is missing, reject with `'StackoraBridge.connect requires appId and appName'`.
> - If `window.parent === window`, reject with `'Not running inside the Stackora host'`.
> - `hostOrigin` defaults to the origin of `document.referrer`. `timeoutMs` defaults to `10000`.
> - Immediately post `APP_READY { appVersion }` to `window.parent`, targeting `hostOrigin`. Fall back to `'*'` only if
>   the origin is unknown; that's acceptable because APP_READY carries no secrets.
> - Give every outgoing message a random `correlationId`.
> - Accept an incoming message only if all of these hold:
>   - `event.source === window.parent`
>   - `event.origin === hostOrigin` (when known; otherwise remember the first origin seen)
>   - `protocol === 'stackora'`
>   - `appId === options.appId`
> - On `USER_CONTEXT` or `CONTEXT_UPDATED`: call `onContext(payload, msg)`. The first one resolves the promise.
> - On `ERROR`: call `onError(payload, msg)`. If the promise hasn't settled yet, reject it with `payload.message`.
> - If no context arrives within `timeoutMs`, reject with `'No USER_CONTEXT from host within <n> ms'`.
>
> Also attach these helpers to the returned promise:
> - `requestContext()`: sends `CONTEXT_REQUEST`
> - `reportError(msg)`: sends `APP_ERROR { message }`
> - `navigate(path)`: sends `NAVIGATE { path }`
> - `onMessage(listener)`: returns an unsubscribe function
>
> Add a sample child page `public/sample-apps/iframe-demo.html` that loads the SDK, calls
> `connect({ appId: 'demo-iframe', appName: 'Demo iFrame App', hostOrigin: window.location.origin, ... })` and
> shows the context it receives. This is the URL the API seeds for `demo-iframe`.

**Check:** open the demo app in the dashboard. It shows the user's id, name, roles and flags. Its badge
switches to "Connected".

---

## Step H6 — Native Federation transport (dashboard side)

> Create a federated host component that takes `app` and `events`:
> 1. Show "Loading <name>…" while it loads. If `app.federation` or the session is missing, fail with
>    `'Missing federation settings'`.
> 2. `loadRemoteModule({ remoteEntry: app.url, exposedModule: app.federation.exposedModule })`, then take the export
>    named `app.federation.componentName`. If it isn't a component, fail with
>    `"'<componentName>' is not exported by <exposedModule>"`.
> 3. Build a `HostBridge`:
>    - `send(msg)`: if `isStackoraMessage(msg)`, call `connection.receive(msg)`
>    - `onMessage(listener)`: add it to a listener set and return a function that removes it
> 4. Create the `AppConnection`. Its `post` calls every listener in the set.
> 5. Render the component. Only set inputs the component actually declares (check its inputs first):
>    - `hostBridge` = the bridge
>    - `hostContext` = `connection.context()`. Set it immediately, so NF apps get context **without** having to
>      send APP_READY.
> 6. When the session changes, call `connection.updateSession(session)` and set `hostContext` again.
> 7. On any load error, show a red alert "<name> could not be loaded." with the message.
> 8. On destroy, clear the listeners and destroy the component.

---

## Step H7 — Native Federation child app (child side)

> In the child app, expose a **standalone** component (e.g. `./Component` → `AppComponent`) and share Angular as a
> singleton (`shareAll`). The component should:
> ```ts
> readonly hostContext = input<UserContext>();
> readonly hostBridge  = input<HostBridge>();
>
> ngOnInit() {
>   this.hostBridge()?.onMessage((msg) => {
>     if (msg.type === 'USER_CONTEXT' || msg.type === 'CONTEXT_UPDATED') { /* use msg.payload */ }
>     if (msg.type === 'ERROR') { /* UNKNOWN_APP or NO_ACCESS */ }
>   });
>   this.hostBridge()?.send({ protocol: 'stackora', version: 1, type: 'APP_READY', appId: 'crm', appName: 'CRM' });
> }
> ```
> `appId` must match the `appId` the app is registered with in the API. In the API, register it with
> `integrationType: NATIVE_FEDERATION`, `url` = its `remoteEntry.json`, and
> `federation: { exposedModule: './Component', componentName: 'AppComponent' }`.

---

## Step H8 — App host page (dashboard)

> Add the route `/apps/:appId`. It finds the app in `session.access.apps`:
> - **Not found** (no access, or the app is inactive): show "You do not have access to <appId>, or it is inactive."
>   with a link back to the dashboard.
> - **Found**:
>   - Show the icon, name and appId.
>   - Show a badge: grey "Waiting for APP_READY", which turns green "Connected" when `events.ready()` fires.
>   - Render `IframeHost` if the type is `IFRAME`, otherwise `FederatedHost`.
> - `events.error(msg)`: show a dismissible red banner "<name> reported an error: <msg>".
> - `events.navigate(path)`: navigate the dashboard router to `path`.

---

## Step H9 — Security review (optional)

> Check the handshake against these rules:
> - No user info is sent to an iframe before it sends `APP_READY`, and nothing is ever posted with `'*'` from the host.
> - The host ignores messages from any window other than the hosted iframe, and from any origin other than the
>   app URL's origin.
> - Messages with a different `appId` get `ERROR UNKNOWN_APP`.
> - `CONTEXT_REQUEST` before `APP_READY` is ignored.
> - `NAVIGATE` only allows in-host paths (`/x`). It rejects `//evil.com` and absolute URLs.
> - Removing a user's access to an open app sends `ERROR NO_ACCESS`.
> - `accessFlags` in the context are only this app's flags, not the whole token's `apps` map.
