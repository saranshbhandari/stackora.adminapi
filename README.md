# Stackora Admin API

Spring Boot 4.1.2 / Java 21 / MongoDB API behind the Stackora admin UI. It manages:

- **Apps** — sub-apps onboarded into the dashboard (iframe or Native Federation), with URL, name, stored icon,
  description, active status and any number of access flags (`USERDETAILS_READ`, `USERDETAILS_WRITE`, ...).
- **Roles** — `roleId` (no spaces), name, and per-app access: all features, or selected flags.
- **Users** — `userId`, name, roles and a primary role (one of the user's roles).
- **User access** — the apps (with details) and flags a user effectively holds.

## Run

```bash
# With a real MongoDB
docker compose up -d mongo
./mvnw spring-boot:run

# Without installing anything (in-memory Mongo, data lost on restart)
./mvnw spring-boot:test-run
```

Swagger UI: http://localhost:8080/swagger-ui.html. On an empty database demo data is seeded (app `demo-iframe`,
roles `ADMIN`/`VIEWER`, users `admin`/`jdoe`); disable with `STACKORA_SEED=false`.

| Env var | Default |
| --- | --- |
| `MONGODB_URI` | `mongodb://localhost:27017/stackora_admin` |
| `STACKORA_TOKEN_SECRET` | dev-only value — **override** |
| `STACKORA_DEMO_APP_URL` | `http://localhost:4200/sample-apps/iframe-demo.html` |

## Endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET/POST | `/api/apps` | List / create apps |
| GET/PUT/DELETE | `/api/apps/{appId}` | Read / update / delete (409 while roles grant it) |
| PATCH | `/api/apps/{appId}/status` | `{ "active": true }` |
| PUT/DELETE/GET | `/api/apps/{appId}/icon` | Upload (multipart `file`, png/jpeg/svg/webp/gif, ≤256 KB) / remove / serve icon |
| GET/POST | `/api/roles` | List / create roles |
| GET/PUT/DELETE | `/api/roles/{roleId}` | Read / update / delete (409 while assigned to users) |
| GET/POST | `/api/users` | List / create users |
| GET/PUT/DELETE | `/api/users/{userId}` | Read / update / delete |
| GET | `/api/user-access/{userId}` | Apps + flags the user effectively has |
| POST | `/api/session` | Dev sign-in `{ "userId": "admin" }` → `userToken` + access |
| GET | `/api/contract` | Host ↔ sub-app message contract |

Errors are RFC 7807 problem details; bean-validation failures list fields under `errors`.

### Access rules

A user's access is the union over their **active** roles of the **active** apps those roles grant. A grant with
`allFeatures: true` yields every flag the app defines (including flags added later); otherwise the selected flags.
Inactive users have no access. Removing a flag from an app removes it from every role.

### Auth

There is no authentication yet. `POST /api/session` signs in as any active user and returns an HS256 JWT
(`sub`, `name`, `roles`, `primaryRole`, `apps: {appId: [flags]}`) that the UI hands to sub-apps.
