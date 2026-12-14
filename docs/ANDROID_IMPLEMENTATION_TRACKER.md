# SmartHome IoT Android Application — Architecture & Implementation Tracker

> **Project:** HUST IT4735 Smart Home IoT System (Group 9 — ESP32, ThingsBoard Cloud, Spring Boot 3 BFF, Android Kotlin/Jetpack Compose)
> **Android Module Path:** `android/` (`applicationId` / `namespace`: `vn.edu.hust.smarthome`)
> **Active Git Branch:** `feat/android-smarthome-app` (branched from `origin/main` at `30de5c282fa08c251aba9e87b9522f9eef92c1f3`)
> **Live Production HTTPS Backend (Default):** **`https://api.taika.id.vn`** (`TLSv1.3` Cloudflare + Let's Encrypt `ISRG Root X1`/`X2`, OpenAPI 3.1.0 at `/v3/api-docs`, prefix `/smarthome/api/v1`; internal Tailscale `http://100.72.238.14:8090` preserved as fallback)
> **Document Policy:** Strictly evidence-first (**`13 / 13 LIVE_TESTED_PASS`** across all 12 OpenAPI REST endpoints + `/actuator/health`, **`21 / 21` Unit Tests `PASS`**). Zero passwords, JWT access tokens, or refresh tokens are stored in this document or repository.

---

## 1. Master Implementation Plan & Engineering Breakdown

### 1.1. Phased Delivery Roadmap (Phases 0–7)

| Phase | Milestone | Scope & Deliverables | Current Status |
| :--- | :--- | :--- | :--- |
| **Phase 0** | **Safe Git Backup & GitHub Sync** | Preserve local pre-sync commit on backup branch, fetch/prune `origin`, align local `main` to `origin/main`, create `feat/android-smarthome-app` without touching ignored local metadata or running `git push`. | **DONE (`VERIFIED`)** |
| **Phase 1** | **Repository & Domain Audit** | Audit `README.md`, `docs/*`, `contracts/*`, ESP32 ThingsBoard firmware (`node-a`, `node-b`), and Spring Boot 3 BFF source (`backend/`) to reconcile legacy draft docs with actual `30de5c2` code. | **DONE (`VERIFIED`)** |
| **Phase 2** | **Live Backend OpenAPI & Runtime Audit** | Download `/v3/api-docs` (`12,162` bytes), verify all 12 REST endpoints + `/actuator/health`, verify JWT claims, Refresh Token Rotation & Family Reuse Revocation, RBAC, and wire error envelopes. | **DONE (`VERIFIED`)** |
| **Phase 3** | **Android Scaffold, Env Config & TLS Security** | Create `android/` Gradle `8.11.1` / AGP `8.9.2` / Kotlin `2.2.20` (`compileSdk = 35`, `minSdk = 26`), centralized `AppEnvironment` / `EndpointSettings`, `BuildConfig` URL wiring, dynamic host interceptor, and strict `network_security_config.xml`. | **DONE (`VERIFIED`)** |
| **Phase 4** | **Keystore Auth, Single-Flight Refresh & Data Layer** | Implement origin-bound Keystore `EncryptedSessionTokenStore` (`.commit()` + memory cache), redacting debug logger, single-flight `TokenAuthenticator`, `snake_case` DTOs + `camelCase` query params, null-safe Node A/Node B mappers, and repositories. | **DONE (`VERIFIED`)** |
| **Phase 5** | **Material 3 Teal-Slate UI & Honest IoT Screens** | Implement WCAG AA light/dark theme, adaptive `NavigationBar`/`NavigationRail`, Splash/Session Gate, Auth, Home Dashboard, Houses & Rooms (`ROLE_ADMIN` & `ROLE_USER` modes), Devices List (live search/filters), Device Detail (`Canvas` chart), and Profile/Env Settings. | **DONE (`VERIFIED`)** |
| **Phase 6** | **Unit Tests, APK Build & BlueStacks Live E2E** | Run `gradlew testDebugUnitTest assembleDebug` under JDK 21 (`21/21` unit tests `PASS`), install on isolated BlueStacks target (`127.0.0.1:5556`), and verify all `13/13` live endpoints + regression journeys (`0` crashes/ANRs/secret leaks across `24,111` cumulative Logcat lines). | **DONE (`VERIFIED`)** |
| **Phase 7** | **Independent Security & Contract Gate Review** | Independent read-only audit across **Gate A** (`PASS`), **Gate B** (`PASS`), and **Gate C** (`PASS`) with `0` open `P0`/`P1`/`P2` findings. | **DONE (`VERIFIED`)** |
| **Phase 8** | **Official HTTPS (`api.taika.id.vn`) Cutover & 2-Role Consumer Model** | Set **`https://api.taika.id.vn`** (`TLSv1.3`) as out-of-the-box `PRODUCTION` default, simplify consumer roles to **`Chủ nhà`** vs **`Thành viên`**, and separate ThingsBoard provisioning forms from the consumer UI. | **DONE (`VERIFIED`)** |
| **Phase 9** | **Right-Sized 3-Tab Authentic Server UI (`HANDOFF` §4 & `README` §2)** | Trim navigation to **3 essential tabs** (`Tổng quan` • `Thiết bị` • `Tài khoản`), enforce **100% authentic live server data by default** (`demoSimulationEnabled = false`, `5s` polling), defer unimplemented `setThresholds` & 7-day history cleanly, and render disabled pending controls awaiting Backend ThingsBoard RPC API. | **DONE (`VERIFIED`)** |

### 1.2. Zero-Collision Module & File Ownership Matrix

| Engineering Stream | Exclusive File & Package Ownership | Responsibility Boundary |
| :--- | :--- | :--- |
| **Repo & Architecture (`repo-arch`)** | Phase 0 Git operations; `docs/ANDROID_IMPLEMENTATION_TRACKER.md` | Safe Git backup/sync, monorepo & firmware/backend source audit, API/architecture documentation, evidence tracking. |
| **Backend API Audit (`backend-api`)** | Scratch OpenAPI & curl verification harness (outside `e:\IoT`) | Live `/v3/api-docs` extraction, runtime contract probing, JWT/refresh rotation verification, error schema cataloging. |
| **Android Core/Data (`android-app`)** | `android/{.gitignore,settings.gradle.kts,build.gradle.kts,gradle.properties,local.properties,gradlew*,gradle/**}`, `android/app/{build.gradle.kts,proguard-rules.pro}`, `AndroidManifest.xml`, `res/xml/network_security_config.xml`, `res/values/{strings,themes}.xml`, `SmartHomeApplication.kt`, `MainActivity.kt`, `vn.edu.hust.smarthome.{core,data,domain}/**`, `app/src/test/**` | Gradle/SDK build wiring, `EnvironmentConfig`, `NetworkSecurityConfig`, Keystore token storage, OkHttp/Retrofit, single-flight `TokenAuthenticator`, repositories, and JUnit4 + `MockWebServer` unit tests. |
| **Android UI/UX (`android-ui`)** | `android/app/src/main/res/values/ui_strings.xml`, `android/app/src/main/java/vn/edu/hust/smarthome/ui/{theme,components,navigation,screens}/**` | Material 3 Teal-Slate theme, reusable state scaffolds, responsive navigation shell, pure Compose `Canvas` telemetry charts, ViewModels, and API-truthful screens consuming `AppContainer`. |
| **Emulator & QA (`qa-emulator`)** | Detached BlueStacks `Rvc64` (`127.0.0.1:5556`) runtime & E2E artifacts | Toolchain/SDK discovery, emulator isolation (protecting OFF-LIMITS MuMu instances), guest-to-Tailscale reachability, live APK E2E verification & screenshots. |
| **Security Reviewer (`reviewer`)** | Strictly READ-ONLY across all repository files | Independent Gate A / Gate B / Gate C code, contract, security, and runtime evidence sign-off. |

### 1.3. Phase 0 Git Backup & Synchronization Receipts (`VERIFIED`)

- **Official Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git`
- **Pre-Sync Safety Backup:** Local `main` had 1 unpushed firmware commit (`a041c63631d4d11c2ca5829ca887440e358ff5f2` — `fix(node-a): synchronize DHT scheduler with physical read timing`) ahead of stale `origin/main` (`a9bed2d`). Preserved permanently on local branch **`backup/pre-android-sync-20261214`** (`a041c63631d4d11c2ca5829ca887440e358ff5f2`).
- **Untouched Local/Ignored Files:** `.ai-team/`, `.pio-home/`, `AGENTS.md`, `firmware/node-environment/.pio/`, `firmware/node-security/.pio/` remained intact; zero stashes existed; zero destructive commands (`git clean`, force-push, or `git push`) were executed.
- **Remote Branch Inventory (`git fetch origin --prune`):**
  - `origin/main` -> **`30de5c282fa08c251aba9e87b9522f9eef92c1f3`** (`Merge branch 'main' of https://github.com/phamhungcrab/IoT`, +14 commits adding ThingsBoard firmware integration and Spring Boot 3 backend)
  - `origin/feat/node-a-thingsboard` -> `ad6ef81` (ancestor of `origin/main`, merged via PR #4 `a23f954`)
  - `origin/backend` -> `7b55c51` (initial single-module Spring Boot scaffold; superseded by multi-module `backend/` commit `c99fbb3` on `origin/main`)
  - `origin/hoang` -> `1cd0a8c` (`docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx`, ancestor of `origin/main`)
  - `origin/docs/2-project-readme` -> `46dc82c` (`README.md`, ancestor of `origin/main`)
- **Active Branch Verification:** Local `main` fast-aligned to `origin/main` (`30de5c282fa08c251aba9e87b9522f9eef92c1f3`), and feature branch **`feat/android-smarthome-app`** created cleanly at `30de5c282fa08c251aba9e87b9522f9eef92c1f3`.

---

## 2. Repository vs Live Backend Reality Analysis

### 2.1. Architecture Evolution Across Repository Checkpoints

Auditing the repository history alongside the live Tailscale deployment (`http://100.72.238.14:8090`) reveals three distinct architectural checkpoints:

1. **Checkpoint A — Legacy Custom MQTT Specification (`<= a9bed2d`):**
   - Documented in [README.md](../README.md), [PLAN_PHAN_CUNG_FIRMWARE.md](PLAN_PHAN_CUNG_FIRMWARE.md), [mqtt-v1.md](../contracts/mqtt-v1.md), and Sections 1–9 of [HANDOFF_BACKEND_ANDROID.md](HANDOFF_BACKEND_ANDROID.md).
   - Proposed standalone **Eclipse Mosquitto + X.509 mTLS + Node.js/Express + 12 custom `smarthome/v1/{device_id}/...` topics**. Those sections are marked `LEGACY / REFERENCE` for domain semantics (hysteresis rules, sensor fault null-safety, SG90 door model safety, offline edge autonomy).
2. **Checkpoint B — ThingsBoard Migration Draft (`d3038d8`..`a9bed2d`):**
   - Documented in [thingsboard-v1.md](../contracts/thingsboard-v1.md) and Section 10 of [HANDOFF_BACKEND_ANDROID.md](HANDOFF_BACKEND_ANDROID.md) (`TB-DEC-01`..`TB-DEC-09`).
3. **Checkpoint C — Active Implemented Stack on `origin/main` (`30de5c2`) & Live Server:**
   - **ESP32 Firmware (`0daaebf`..`e3db1d2`):** Both `firmware/node-environment` (`node-a`) and `firmware/node-security` (`node-b`) implement **ThingsBoard Cloud MQTT v1** (`mqtt.thingsboard.cloud:8883` over TLS with pinned Root CA, SNTP UTC sync, NVS one-shot Device Provisioning, `v1/devices/me/telemetry`, `v1/devices/me/attributes`, and two-way RPC `v1/devices/me/rpc/request/+`).
   - **Spring Boot 3 Backend BFF (`c99fbb3` in `backend/`):** Multi-module Java Spring Boot 3 service (`backend/common`, `backend/core`, port `8090`, global Jackson `SNAKE_CASE`, `Asia/Ho_Chi_Minh`, `vi`/`en` i18n) backed by **PostgreSQL 17** (Flyway migrations `V1`/`V2`), **Apache Kafka** (`smarthome.tb.telemetry`, `smarthome.tb.lifecycle`, `smarthome.security.alerts`), and ThingsBoard Cloud integration (`TB_CLOUD_BASE_URL`).

```mermaid
flowchart LR
    subgraph Edge["ESP32 Edge Nodes (Local Rules + TLS 8883)"]
        NA["Node A (Environment)<br/>DHT11/DHT22 + BH1750/LDR<br/>LED + 12V Fan (D4184)"]
        NB["Node B (Security)<br/>PIR + Home/Away Switch<br/>Buzzer + SG90 Door Model"]
    end

    subgraph Cloud["ThingsBoard Cloud"]
        TB["mqtt.thingsboard.cloud:8883<br/>Provisioning, Telemetry, Attributes, RPC"]
    end

    subgraph BFF["Spring Boot 3 Backend BFF (:8090)"]
        KF["Apache Kafka<br/>tb.telemetry / tb.lifecycle / security.alerts"]
        API["smarthome-core REST API v1<br/>/smarthome/api/v1/{auth,devices}<br/>+ /actuator/health"]
        PG[("PostgreSQL 17<br/>11 Flyway V1/V2 Tables")]
    end

    subgraph Mobile["Android App (vn.edu.hust.smarthome)"]
        APP["Kotlin + Jetpack Compose M3<br/>Keystore JWT + Single-Flight Refresh"]
    end

    NA <-->|"MQTTS 8883"| TB
    NB <-->|"MQTTS 8883"| TB
    TB -->|"Webhook / Kafka Ingest"| KF
    KF --> API
    API <--> PG
    APP <-->|"HTTP Tailscale (Dev/Test)<br/>HTTPS DNS (Production)"| API
```

### 2.2. PostgreSQL Schema (11 Tables) vs Exposed Backend REST API v1

Flyway migration [V1__init_sql_schema.sql](../backend/core/src/main/resources/db/migration/V1__init_sql_schema.sql) defines **11 tables**, whereas Backend v1 (`c99fbb3` & live `/v3/api-docs`) currently exposes **2 REST controllers (`AuthController`, `DeviceController` = 12 endpoints) + 1 Actuator health endpoint**:

| PostgreSQL Table (`V1`) | Exposed in Backend REST v1? | How Android v1 Consumes / Handles This Domain |
| :--- | :--- | :--- |
| `users` | **YES** (`AuthController`) | `POST /auth/register`, `POST /auth/login`, `GET /auth/me`, `PUT /auth/change-password`. |
| `refresh_tokens` | **YES** (`AuthController`) | `POST /auth/refresh` (with rotation & family reuse revocation), `POST /auth/logout`. |
| `homes` | **EMBEDDED READ-ONLY** | Returned inside `UserProfileResponse.homes` (`home_id`, `home_name`, `home_role`). Standalone `/smarthome/api/v1/homes` is **unmapped** (`HTTP 500` `NoResourceFoundException` if probed). |
| `home_members` | **EMBEDDED READ-ONLY** | Enforced server-side by `HomePermissionService` (`OWNER`, `ADMIN`, `MEMBER`) and exposed per user in `UserProfileResponse.homes`. No member-invitation endpoint exists yet in v1. |
| `rooms` | **EMBEDDED READ-ONLY** | Returned on each `DeviceResponse` (`room_id`, `room_name`) and validated on `POST`/`PUT`/`PATCH /devices`. Android derives per-home Room filter chips & counts from device payloads and marks standalone Room CRUD as pending Backend v2. |
| `devices` | **YES** (`DeviceController`) | Full paginated/filtered query (`GET /devices`), detail (`GET /devices/{deviceId}`), and RBAC-gated CRUD (`POST`, `PUT`, `PATCH`, `DELETE`) with `client_attributes` JSONB. |
| `device_latest_state` | **EMBEDDED READ-ONLY** | Joined automatically into `DeviceResponse.latest_telemetry` (`JSONB`) and `DeviceResponse.last_telemetry_ts`. |
| `telemetry_records` | **NOT EXPOSED IN REST v1** | DB table & batch repository exist, but `/smarthome/api/v1/telemetry` is unmapped. Android renders a real **live session trend chart** (`Canvas`) from samples observed during the active app session and honestly badges 7-day historical DB queries as pending Backend REST v2. |
| `control_logs` | **NOT EXPOSED IN REST v1** | DB table & ThingsBoard RPC timeout config (`1800ms`) exist, but no downlink actuation endpoint exists in v1 (`PUT`/`PATCH /devices/{id}` edit metadata only). Android renders actuator states (`lamp_on`, `fan_on`, `mode`, `security_mode`, `alarm_on`, `servo_angle`) strictly as **read-only reported telemetry** with zero fake hardware toggles. |
| `automation_configs` | **NOT EXPOSED IN REST v1** | Seeded per home in `DataInitializer` (`temp: 28..30°C`, `light: 100..150 lux`, `5s`), no REST endpoint in v1; omitted from interactive editing per UI Honesty Rule. |
| `security_alerts` | **NOT EXPOSED IN REST v1** | DB table exists, no REST endpoint in v1; Node B security status (`alarm_on`, `motion_detected`, `event_type`, `trigger_source`) is surfaced directly from `DeviceResponse.latest_telemetry`. |

### 2.3. OpenAPI (`/v3/api-docs`) vs Live Runtime Discrepancies Caught in Wave 1

1. **`POST /auth/register` Status Code:** OpenAPI declares `"200"`, but `AuthController.register()` actually returns **`HTTP 201 Created`** (`code: 201`). Retrofit handles any `2xx` response cleanly.
2. **Mixed Naming Convention (`snake_case` Body vs `camelCase` Query/Path):** Global Jackson `PropertyNamingStrategies.SNAKE_CASE` serializes 100% of JSON request/response bodies in `snake_case`, whereas Spring MVC `@RequestParam` / `@PathVariable` parameters on `DeviceController` use **`camelCase`** (`deviceId`, `homeId`, `roomId`, `deviceType`, `connectionStatus`, `keyword`, `page`, `size`, `sort`).
3. **Flat `Pageable` Query Binding:** SpringDoc renders unannotated `Pageable` as a nested `pageable` query object in `/v3/api-docs`, but live runtime verification confirmed standard flat query parameters (`?page=0&size=20&sort=createdAt,desc`) bind directly.
4. **Null-Field Omission in `ApiResponse<T>`:** `@JsonInclude(NON_NULL)` omits `error` and `trace_id` on `2xx` responses and omits `message` on `4xx/5xx` responses (`data` is `null` via `@JsonInclude(ALWAYS)`). Kotlin `kotlinx.serialization` DTOs must declare default `= null` values with `ignoreUnknownKeys = true` and `explicitNulls = false`.
5. **Dynamic JSON Maps (`client_attributes`, `latest_telemetry`):** SpringDoc types `Map<String, Object>` as `additionalProperties: { type: object }`, while runtime values are primitives (`Double`, `Int`, `Boolean`, `String`) or `null`. Android parses these safely as `JsonObject?` without assuming nested JSON objects.

---

## 3. Complete Live API Integration Matrix

All 12 OpenAPI endpoints under `/smarthome/api/v1` plus `/actuator/health` were audited against live server `http://100.72.238.14:8090`:

| # | Tag | HTTP Method & Path | Auth & RBAC Rule | Query / Path (`camelCase`) & Request Body (`snake_case`) | Response (`ApiResponse<T>`) & Error Statuses | Android Screen / Layer Mapping | Live Audit Classification |
| :-: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **1** | Auth | `POST /smarthome/api/v1/auth/register` | Public | Body `RegisterRequest`: `username` (`3..50`, `^[a-zA-Z0-9._-]+$`), `email` (`<=120`), `password` (`8..100`), `full_name` (`1..120`) | **`201`** `ApiResponse<AuthTokenResponse>` (`ROLE_USER`, `homes=[]`); `400` validation; `409` duplicate username/email | `RegisterScreen` -> `AuthRepository.register` | **`LIVE_TESTED_PASS`** (`201`, `400`, `409` verified) |
| **2** | Auth | `POST /smarthome/api/v1/auth/login` | Public | Body `LoginRequest`: `username_or_email` (non-blank; aliases `username`, `email`), `password` (non-blank) | **`200`** `ApiResponse<AuthTokenResponse>`; `400` validation; `401` invalid credentials / disabled | `LoginScreen` -> `AuthRepository.login` | **`LIVE_TESTED_PASS`** (`200` username & email, `400`, `401` verified) |
| **3** | Auth | `POST /smarthome/api/v1/auth/refresh` | Public (Refresh Token) | Body `RefreshTokenRequest`: `refresh_token` (non-blank) | **`200`** `ApiResponse<AuthTokenResponse>` (rotates access + refresh tokens); `401` expired/invalid/replayed | `TokenAuthenticator` (single-flight background refresh) | **`LIVE_TESTED_PASS`** (`200` rotation & `401` family revocation verified) |
| **4** | Auth | `POST /smarthome/api/v1/auth/logout` | `Bearer JWT` | Optional Body `LogoutRequest`: `refresh_token: String?`, `logout_all: Boolean?` | **`200`** `ApiResponse<Unit>` (`data: null`); `401` unauthenticated | `ProfileScreen` -> `AuthRepository.logout` (wipes Keystore) | **`LIVE_TESTED_PASS`** (`200` single & `logout_all=true`, post-logout `401` verified) |
| **5** | Auth | `GET /smarthome/api/v1/auth/me` | `Bearer JWT` | None | **`200`** `ApiResponse<UserProfileResponse>` (with `homes` memberships); `401` missing/expired JWT | `Splash/SessionGate`, `DashboardScreen`, `ProfileScreen` | **`LIVE_TESTED_PASS`** (`200` & `401` verified) |
| **6** | Auth | `PUT /smarthome/api/v1/auth/change-password` | `Bearer JWT` | Body `ChangePasswordRequest`: `current_password` (non-blank), `new_password` (`8..100`) | **`200`** `ApiResponse<Unit>` (revokes all refresh tokens); `400` wrong current password / validation; `401` | `ProfileScreen` (Change Password dialog -> clean re-login) | **`LIVE_TESTED_PASS`** (`200`, `400`, refresh revocation verified) |
| **7** | Devices | `GET /smarthome/api/v1/devices` | `Bearer JWT` (`ROLE_ADMIN` or Home member) | Query: `homeId: Long?`, `roomId: Long?`, `deviceType: ENVIRONMENT\|SECURITY?`, `connectionStatus: ONLINE\|OFFLINE?`, `keyword: String?`, `page: Int=0`, `size: Int=20`, `sort: String="createdAt,desc"` | **`200`** `ApiResponse<PageResponse<DeviceResponse>>` (empty page if `homes=[]` & `homeId=null`); `400` bad enum; `401`; `403` unauthorized `homeId` | `DashboardScreen`, `HousesRoomsScreen`, `DeviceListScreen` | **`LIVE_TESTED_PASS`** (`200` populated `node-a`/`node-b` & empty page, filters, `400` enum, `403` `homeId=1` verified) |
| **8** | Devices | `GET /smarthome/api/v1/devices/{deviceId}` | `Bearer JWT` (`ROLE_ADMIN` or Home member) | Path: `deviceId: String` | **`200`** `ApiResponse<DeviceResponse>`; `401`; `403` forbidden home; `404` not found | `DeviceDetailScreen` -> `DeviceRepository.getDeviceDetail` | **`LIVE_TESTED_PASS`** (`200` read-only on `node-a` & `node-b` + temp device, `404` envelope verified) |
| **9** | Devices | `POST /smarthome/api/v1/devices` | `Bearer JWT` (`ROLE_ADMIN`, Home `OWNER` or `ADMIN`) | Body `CreateDeviceRequest`: `id` (`2..64`, `^[a-zA-Z0-9_-]+$`), `home_id: Long`, `room_id: Long?`, `name` (`1..120`), `tb_device_id` (`1..64`), `tb_device_name` (`1..100`), `device_type` (`ENVIRONMENT\|SECURITY`) | **`201`** `ApiResponse<DeviceResponse>`; `400` validation / room mismatch; `403` RBAC; `404` home/room missing; `409` duplicate ID/TB ID | `DeviceListScreen` (`+ Add Device` dialog, gated by `canCreateOrEditDevice`) | **`LIVE_TESTED_PASS`** (`201 Created` verified live on BlueStacks as `ROLE_ADMIN` on temporary `qa-android-temp-01`/`02`; `400`/`404` also verified) |
| **10** | Devices | `PUT /smarthome/api/v1/devices/{deviceId}` | `Bearer JWT` (`ROLE_ADMIN`, Home `OWNER` or `ADMIN`) | Path `deviceId`; Body `UpdateDeviceRequest`: `room_id: Long?`, `name` (`1..120`), `tb_device_id` (`1..64`), `tb_device_name` (`1..100`), `device_type` | **`200`** `ApiResponse<DeviceResponse>`; `400`; `403` RBAC; `404`; `409` duplicate TB ID/name | `DeviceDetailScreen` (`Edit Device` dialog, RBAC-gated) | **`LIVE_TESTED_PASS`** (`200 OK` full metadata update verified live on BlueStacks on temporary `qa-android-temp-01`; `node-a`/`node-b` untouched) |
| **11** | Devices | `PATCH /smarthome/api/v1/devices/{deviceId}` | `Bearer JWT` (`ROLE_ADMIN`, Home `OWNER` or `ADMIN`) | Path `deviceId`; Body `PatchDeviceRequest` (all optional): `room_id: Long?`, `clear_room: Boolean?`, `name`, `tb_device_id`, `tb_device_name`, `device_type` | **`200`** `ApiResponse<DeviceResponse>`; `400`; `403` RBAC; `404`; `409` | `DeviceDetailScreen` (Quick Room Reassign / Clear Room sheet, RBAC-gated) | **`LIVE_TESTED_PASS`** (`200 OK` with `{"clear_room":true}` -> `room_id: null` verified live on BlueStacks on `qa-android-temp-01`; `node-a`/`node-b` untouched) |
| **12** | Devices | `DELETE /smarthome/api/v1/devices/{deviceId}` | `Bearer JWT` (`ROLE_ADMIN` or Home **`OWNER`** only) | Path `deviceId: String` | **`200`** `ApiResponse<Unit>` (`data: null`); `403` RBAC (`ADMIN`/`MEMBER` rejected); `404` | `DeviceDetailScreen` (Confirmed Delete dialog, gated by `canDeleteDevice`) | **`LIVE_TESTED_PASS`** (`200 OK` deletion + automatic list reload to `2/2` verified live on `qa-android-temp-01`/`02`; `node-a`/`node-b` `100%` intact) |
| **13** | Actuator | `GET /actuator/health` | Public (Non-Swagger) | None | **`200`** Raw JSON `{"groups":["liveness","readiness"],"status":"UP"}` | `LoginScreen` & `ProfileScreen` (`EnvironmentRepository.checkServerHealth`) | **`LIVE_TESTED_PASS`** (`200 OK` reachability & latency probe) |

### 3.1. Wire Envelope & Error Reference (`snake_case`)

- **Standard Envelope (`ApiResponse<T>`):**
  ```json
  {
    "success": true,
    "message": "Đăng nhập thành công",
    "code": 200,
    "data": { "...": "..." },
    "timestamp": "2026-12-14T00:38:00Z"
  }
  ```
- **Error Envelope (`400` / `401` / `403` / `404` / `409` / `500`):**
  ```json
  {
    "success": false,
    "code": 400,
    "data": null,
    "error": "Sai định dạng: username: must contain only letters, digits, '.', '_', or '-'; password: size must be between 8 and 100",
    "trace_id": "optional-otel-trace-id",
    "timestamp": "2026-12-14T00:38:05Z"
  }
  ```
- **Observability Headers & Localization:** Responses carry `X-Request-Id` (UUID) and `X-Trace-Id` (32-char hex). Backend resolves `vi` (default fallback for `Asia/Ho_Chi_Minh`) or `en` via `Accept-Language` header or `?lang=vi|en`.

---

## 4. Android Architecture & Key Technical Decisions

### 4.1. Layered MVVM + Clean Repository Structure (`vn.edu.hust.smarthome`)

- **`core/config`**: `AppEnvironment` (`DEVELOPMENT`, `TESTING`, `PRODUCTION`) and `EndpointSettings` (`activeOriginUrl`, `apiBaseUrl`, `healthUrl`, `isHttps`).
- **`core/result`**: Strongly typed `NetworkResult<T>` (`Success<T>`, `Error(AppError, canRetry)`) and exhaustive `AppError` hierarchy (`Offline`, `Timeout`, `InvalidCredentials`, `Unauthorized`, `Forbidden`, `NotFound`, `Conflict`, `ValidationError(userMessage, fieldErrors)`, `ServerError(statusCode, userMessage, traceId)`, `Unknown`).
- **`core/di`**: `AppContainer` wired in `SmartHomeApplication` and passed into `MainActivity` -> `SmartHomeApp(appContainer)` (zero heavy annotation-processing codegen required; 100% deterministic unit testability).
- **`data/`**:
  - `local/`: Keystore-backed `SessionTokenStore` and `EnvironmentPreferences`.
  - `remote/`: Dynamic host-rewrite interceptor, `AuthInterceptor`, `RedactingLoggingInterceptor`, single-flight `TokenAuthenticator`, `AuthApiService`, `DeviceApiService`, `snake_case` `@Serializable` DTOs, and safe error/telemetry mappers.
  - `repository/`: `AuthRepositoryImpl`, `DeviceRepositoryImpl` (including in-memory `StateFlow<List<TelemetrySamplePoint>>` session ring-buffer per device for live trend charting), and `EnvironmentRepositoryImpl`.
- **`domain/`**: Pure Kotlin models (`UserProfile`, `HomeMembership`, `SessionState`, `SmartDevice`, `EnvironmentTelemetry`, `SecurityTelemetry`, `DeviceAttributes`, `TelemetrySamplePoint`, `DerivedRoomSummary`, `PagedResult`) and repository interfaces.
- **`ui/`**: Material 3 Teal-Slate theme (`theme/`), state & domain widgets (`components/`), adaptive navigation (`navigation/`), and feature ViewModels + screens (`screens/{auth,dashboard,houses,devices,detail,profile}/`).

### 4.2. Keystore Token Encryption, Cross-Origin Isolation & Single-Flight Refresh Rotation

1. **Android Keystore Persistence, Memory Caching & Durable `.commit()`:** Access tokens (`HS512` JWT, `900s` TTL, claims `sub`, `uid`, `role`, `typ`, `iat`, `exp`), opaque 43-char URL-safe refresh tokens, and canonical `originUrl` are encrypted via Android Keystore (`EncryptedSharedPreferences` / AES-256-GCM). `EncryptedSessionTokenStore` caches the decoded `StoredSessionSnapshot` in memory after initial load (avoiding per-request Keystore Binder contention), persists rotated token writes via synchronous `.commit()` so single-use refresh tokens survive abrupt process death, dispatches `selectHome()` updates off the Main thread (`ioDispatcher`), and recovers gracefully from `GeneralSecurityException` corruption to `SessionState.Unauthenticated`.
2. **Cross-Origin Token Isolation:** Every persisted session is bound to its canonical `originUrl`. Both `AuthHeaderInterceptor` and `TokenAuthenticator` verify `isSessionOriginPermitted(...)` against the request origin and active `EndpointSettings`, blocking cross-host `Authorization: Bearer` or `refresh_token` leakage. Switching `activeOriginUrl` in Environment Settings automatically wipes `SessionTokenStore`, clears in-memory telemetry chart samples (`DeviceRepository.clearSessionSamples()`), and resets `SessionState` for clean re-authentication on the new server.
3. **Preventing Refresh Token Family Revocation Storms (`AuthService.java:90-94`):**
   - Both source inspection and live QA testing proved that `POST /smarthome/api/v1/auth/refresh` enforces **strict Refresh Token Rotation with Reuse Detection**: if `RT_1` rotates to `RT_2` and a concurrent request replays `RT_1`, the backend revokes **every refresh token belonging to that user** (`revokeAllByUserId`).
   - `TokenAuthenticator` prevents this by acquiring a single-flight lock, comparing the failed request's `Authorization: Bearer <token>` against the latest token in `SessionTokenStore` (immediately retrying with the new token if another thread already refreshed), executing at most one refresh network call (`MAX_AUTH_ATTEMPTS = 2`), atomically persisting both rotated `access_token` and `refresh_token`, preserving authoritative refresh-revocation `expiryReason` across unwinding `401` responses, and bypassing refresh on `/auth/login`, `/auth/register`, `/auth/refresh`, and `/auth/logout` (preventing expired-JWT logout from minting an unrevoked `RT_2`).
4. **Stateless JWT Logout, Password Change & Sample Buffer Hygiene:** Because `PUT /auth/change-password` and `POST /auth/logout` revoke refresh tokens in PostgreSQL while stateless access JWTs remain valid until `exp`, `AuthRepository` immediately clears local Keystore credentials + `DeviceRepository` session telemetry buffers on logout, session expiry, password change, and origin switch.

### 4.3. Firmware-Accurate Null-Safe Telemetry & Strict UI Honesty

Cross-referencing [firmware/node-environment/src/thingsboard_client.cpp](../firmware/node-environment/src/thingsboard_client.cpp) and [firmware/node-security/src/thingsboard_client.cpp](../firmware/node-security/src/thingsboard_client.cpp) with [HANDOFF_BACKEND_ANDROID.md](HANDOFF_BACKEND_ANDROID.md) §4:

- **Node A (`DeviceType.ENVIRONMENT`):**
  - Firmware **omits** `temperature_c` and `humidity_pct` when `!telemetry.temp_hum_valid` and **omits** `light_lux` when `!telemetry.light_valid` (or reports `light_raw` `0..4095` when `light_sensor == "LDR_SIM"`).
  - Android **never coerces `null` or missing keys to `0.0°C`, `0%`, or `0 lux`**. Missing sensor readings render explicitly as `"N/A (Sensor Fault)"` alongside `sensor_health` (`OK` / `DEGRADED` / `FAULT`) and hardware source badges (`DHT11` real vs `DHT22` Wokwi sim; `BH1750` vs `LDR_SIM`).
  - `mode` (`"AUTO"` / `"MANUAL"`, fallback `"device_mode"`), `lamp_on`, and `fan_on` (12V mini fan via D4184 MOSFET) are displayed as **read-only reported state**.
- **Node B (`DeviceType.SECURITY`):**
  - Displays `security_mode` (`"HOME"` / `"AWAY"`), `motion_detected` (PIR HC-SR501 — reed switch was officially removed by Group 9), `alarm_on`, `event_type`, and `trigger_source` (`edge_rule`, `pir`, `mqtt_command`, `switch`).
  - `servo_angle` is explicitly labeled **"Mô hình cửa SG90 (SG90 Door Model — Not a security lock)"** per safety specification.
- **Offline Edge-Rule Notice & Stale Detection:**
  - Devices mark `isTelemetryStale = true` when `last_telemetry_ts` / `last_seen_at` exceeds the freshness threshold, and offline banners remind users that ESP32 local edge rules (`AUTO` hysteresis & `AWAY` PIR alarm) continue operating autonomously during network outages.
- **Newly Self-Registered `ROLE_USER` (`homes = []`) UX:**
  - Because `POST /auth/register` creates a `ROLE_USER` with zero `home_members` rows and Backend v1 has no `/homes` creation endpoint yet, `DashboardScreen` renders an explicit, helpful **"Chưa được gán vào Nhà (Home) nào"** onboarding card showing the user's `id`, `username`, and a `Refresh Profile` action (so once an Admin/Owner assigns the user in DB/Backend, tapping Refresh loads their Home, Rooms, and Devices immediately).

### 4.4. Right-Sized 3-Tab Authentic Server UI & `README.md` §2 / `HANDOFF` §4 Alignment

1. **Strictly Three Essential Tabs (`Tổng quan` • `Thiết bị` • `Tài khoản`):**
   - Navigation is right-sized to the core consumer workflow (`Tổng quan`, `Thiết bị`, `Tài khoản`, plus `Nhà & Phòng` sub-screen and `Chi tiết thiết bị`), removing standalone simulation screens/tickers so the app contains zero bloat and zero synthetic waveform generators.
2. **100% Authentic Live Server Data By Default (`demoSimulationEnabled = false`):**
   - `DeviceRepositoryImpl` defaults `_demoSimulationEnabled = MutableStateFlow(false)` (and resets it to `false` in `clearSessionSamples()`), guaranteeing every screen always displays authentic live server state from `https://api.taika.id.vn` (`ONLINE` vs `OFFLINE`, real `latest_telemetry` or `--` / `"Chưa có số liệu cảm biến"`, `lightRaw` fallback `"${lightRaw} mức sáng"` when `lightLux == null` per `PROP-07`, and `5s` live server polling on `Tổng quan` & `Chi tiết thiết bị` matching ESP32's 5s ThingsBoard publish cadence).
3. **`README.md` §2 Role Split (`Chủ nhà` vs `Thành viên`) & ThingsBoard Provisioning Separation:**
   - `AuthModels.kt` maps `canControlBasicEnvironment(homeId)` (both `Thành viên` and `Chủ nhà` view/control Environment lamp, fan, and `AUTO`/`MANUAL` mode once Backend RPC opens) and `canControlHomeownerSecurity(homeId)` (only `Chủ nhà` manages `Home/Away` security mode, `Mô hình cửa`, alarm, and live `PATCH /smarthome/api/v1/devices/{deviceId}` `"Đổi tên & Chuyển phòng"`). Raw ThingsBoard UUID provisioning forms remain separated from the consumer app.
4. **Clean 3-Card `Chi tiết thiết bị` & Deferred Unfinished Backend APIs (*"những thứ nào chưa có thì để sau"*):**
   - **Card 1 — `Số liệu & Trạng thái hiện tại`:** Live 5s-polled sensor/status grid, conditional in-session `TelemetrySessionChart` whenever real numeric samples arrive, and honest deferred caption `"Biểu đồ lịch sử 7 ngày sẽ hiển thị khi máy chủ mở API lịch sử."` (unimplemented `setThresholds` sliders removed/deferred).
   - **Card 2 — `Điều khiển thiết bị`:** Firmware-aligned preview controls (`setMode`, `setLamp`, `setFan` for Environment; `setSecurityMode`, `Mô hình cửa` `0°/45°/90°`, `Tắt còi` for Security) rendered explicitly disabled (`enabled = false`) beneath `"Đang chờ máy chủ mở API điều khiển thiết bị"`, while preserving the `DeviceControlCommand` seam in `DeviceRepository` (`"Tính năng gửi lệnh điều khiển đang chờ máy chủ mở kết nối ThingsBoard."`).
   - **Card 3 — `Quản lý & Thông tin`:** Connection status, room, device ID, friendly timestamps, and active `"Đổi tên & Chuyển phòng"` for `Chủ nhà`.

---

## 5. Official `https://api.taika.id.vn` HTTPS Configuration & Fallback Guide

The official public HTTPS domain **`https://api.taika.id.vn`** (Cloudflare `TLSv1.3` `TLS_AES_256_GCM_SHA384`, Let's Encrypt `CN=taika.id.vn` -> `YE2` -> `ISRG Root X1`/`X2`, verified natively against Android 11 API 30 Conscrypt System TrustStore and confirmed 100% OpenAPI-identical & shared-DB with `100.72.238.14:8090`) is now the **out-of-the-box `AppEnvironment.PRODUCTION` default**. Zero client-side Tailscale setup is required.

### 5.1. Active Default & Runtime Server Switching (`Cài đặt máy chủ`)

1. **Out-of-the-Box Default (`AppEnvironment.PRODUCTION` -> `https://api.taika.id.vn`):**
   - `DEFAULT_PROD_ORIGIN_URL` in `android/app/build.gradle.kts` and `EnvironmentPreferencesStore` (`v2` schema migration) default directly to **`Máy chủ chính thức` (`https://api.taika.id.vn`)** (`apiBaseUrl = "https://api.taika.id.vn/smarthome/api/v1/"`, `healthUrl = "https://api.taika.id.vn/actuator/health"`).
2. **Runtime Fallback / Custom HTTPS Switch (`Cài đặt máy chủ` — Zero Rebuild):**
   - Open **`Cài đặt máy chủ`** (*Tùy chọn kết nối nâng cao* — accessible from the top-right gear icon on the Login screen and collapsed by default at the bottom of **`Tài khoản`**):
     - **`Máy chủ chính thức`** (`PRODUCTION`): defaults to `https://api.taika.id.vn` and strictly rejects any non-`https://` override.
     - **`Máy chủ nội bộ (Dự phòng)`** (`DEVELOPMENT`): preserves internal Tailscale `http://100.72.238.14:8090` as a fallback during local network maintenance.
   - Tap **`Kiểm tra kết nối`** (`/actuator/health`) to verify TLS handshake & round-trip latency (`Kết nối ổn định (<ms> ms)`), then tap **`Lưu cài đặt`**. Cross-origin token isolation automatically clears tokens from the old origin when switching hosts.
3. **Network Security Config (`res/xml/network_security_config.xml`):**
   - `<base-config cleartextTrafficPermitted="false">` enforces HTTPS + standard Android system CA `TrustManager` + RFC 2818 hostname verification globally (covering `https://api.taika.id.vn`).
   - `<domain-config cleartextTrafficPermitted="true">` scopes HTTP cleartext strictly to `100.72.238.14`, `10.0.2.2`, `127.0.0.1`, and `localhost` (`includeSubdomains="false"`), with zero custom `X509TrustManager` or `HostnameVerifier` bypasses.

### 5.2. Demo & Backend Team Coordination Guide (Home Assignment & Backend REST v2)

1. **Assigning an Account to the Seeded `"Nhà Nhóm 9 - HUST"` Home for Live Hardware Demos:**
   - Self-registered accounts (`POST /smarthome/api/v1/auth/register`) start as `ROLE_USER` with `homes = []`. The Home Dashboard displays the account's `User ID` and `Username` alongside a **`Làm mới hồ sơ`** (`GET /auth/me`) button, while the Devices screen executes live `GET /devices` search/filter queries cleanly.
   - To view and manage the seeded `"Nhà Nhóm 9 - HUST"` home (`Phòng Khách` -> `node-a` `ENVIRONMENT`; `Cửa Ra Vào` -> `node-b` `SECURITY`) from [DataInitializer.java](../backend/core/src/main/java/vn/edu/hust/smarthome/config/DataInitializer.java):
     - **Option 1 (Database Membership Grant by Backend Admin):** Insert a row in PostgreSQL `home_members` (`home_id = 1`, `user_id = <registered_user_id>`, `home_role = 'OWNER' | 'ADMIN' | 'MEMBER'`, `joined_at = NOW()`), then tap **`Làm mới hồ sơ`** in the Android app — the Home switcher, derived Room chips, live Node A/Node B telemetry cards, session `Canvas` trend charts, and role-gated Device CRUD unlock immediately without reinstalling.
     - **Option 2 (Pre-Seeded Demo / Admin Roles):** Sign in with an authorized team demo account configured on the backend server (`OWNER`/`ADMIN` enables Device `POST`/`PUT`/`PATCH`; `OWNER`/`ROLE_ADMIN` additionally enables `DELETE`; `MEMBER` enforces read-only view; `ROLE_ADMIN` unlocks the `"Tất cả Nhà"` global filter across all homes).
2. **Backend REST v2 Coordination Roadmap:**
   - The Android domain/UI layers are cleanly structured to bind to future Backend v2 controllers once exposed over existing Flyway `V1` tables:
     - `/smarthome/api/v1/homes` & `/rooms` CRUD + member invitation (`homes`, `home_members`, `rooms`);
     - `/smarthome/api/v1/devices/{deviceId}/telemetry` 7-day time-range queries (`telemetry_records`);
     - `/smarthome/api/v1/devices/{deviceId}/commands` two-way ThingsBoard RPC downlink actuation with `pending` -> `applied`/`rejected`/`expired` ack lifecycle (`control_logs`, `automation_configs`);
     - `/smarthome/api/v1/alerts` & WebSocket/SSE push (`security_alerts`).

---

## 6. Build, Local SDK/JDK Pinning & BlueStacks Run Guide

### 6.1. Workstation Toolchain Pinning (`VERIFIED`)

Wave 1 environment inspection identified two Java/SDK nuances on this Windows workstation that are explicitly pinned so command-line and Android Studio builds succeed deterministically:

1. **JDK 21 Pinning (Avoiding Java 23 / Java 25 Gradle ASM Incompatibility):**
   - System `PATH` resolves Java `25` and user `JAVA_HOME` points to `jdk-23`, whereas AGP `8.9.2` / Gradle `8.11.1` requires **JDK 17–21**.
   - `android/gradle.properties` pins Android Studio's bundled OpenJDK `21.0.9` JBR:
     ```properties
     org.gradle.java.home=C:/Program Files/Android/Android Studio/jbr
     ```
2. **Android SDK (`compileSdk = 35`) Pinning:**
   - Two SDK installations exist on disk: `C:\Android\Sdk` (`android-30`, `android-34` only) and `C:\Users\HUNG PHAM\AppData\Local\Android\Sdk` (contains **`platforms\android-35`** and **`build-tools\35.0.0`**).
   - Gitignored `android/local.properties` pins the API 35 SDK root:
     ```properties
     sdk.dir=C\:\\Users\\HUNG PHAM\\AppData\\Local\\Android\\Sdk
     ```

### 6.2. Build & Unit Test Commands (PowerShell)

```powershell
Set-Location E:\IoT\android
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run full JUnit4 + MockWebServer unit test suite and assemble debug APK
.\gradlew.bat testDebugUnitTest assembleDebug --stacktrace
```

- **Output APK Path:** `E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk`

### 6.3. Isolated BlueStacks (`127.0.0.1:5556`) Deployment & Safety Rules

- **Strict Emulator Isolation:**
  - **ACTIVE TARGET:** **BlueStacks 5 (`Rvc64`)** -> ADB serial **`127.0.0.1:5556`** (Android 11 / API 30, `SM-S901E`, `1080x2340` @ `450` dpi). Direct guest NAT routing to Tailscale `http://100.72.238.14:8090/v3/api-docs` was verified live (`HTTP 200`, `12,162` bytes).
  - **OFF-LIMITS (DO NOT TOUCH):** MuMu hypervisor serials (`emulator-5554`, `127.0.0.1:5555`, `127.0.0.1:7555`, `127.0.0.1:16384`) belong to a separate workload and must never be targeted.
  - **ADB Binary Safety:** Always use Android SDK `adb.exe` (`protocol 1.0.41`, e.g., `C:\Users\HUNG PHAM\AppData\Local\Android\Sdk\platform-tools\adb.exe`) and **never** invoke `HD-Adb.exe` (`protocol 1.0.36`, which kills the ADB server).

```powershell
$adb = "C:\Users\HUNG PHAM\AppData\Local\Android\Sdk\platform-tools\adb.exe"

# Verify BlueStacks target connection
& $adb connect 127.0.0.1:5556
& $adb -s 127.0.0.1:5556 get-state

# Install & launch SmartHome IoT debug APK exclusively on BlueStacks
& $adb -s 127.0.0.1:5556 install -r E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk
& $adb -s 127.0.0.1:5556 shell am start -n vn.edu.hust.smarthome/.MainActivity

# Stream app-scoped logs (Authorization headers & auth secrets are redacted by RedactingLoggingInterceptor)
& $adb -s 127.0.0.1:5556 logcat --pid=$(& $adb -s 127.0.0.1:5556 shell pidof -s vn.edu.hust.smarthome)
```

---

## 7. Verified Test, E2E & Security Audit Receipts

### 7.1. Final Gradle Build & Unit Test Suite Receipts (`PASS`)

- **Working Directory:** `E:\IoT\android`
- **Pinned Toolchain:** OpenJDK `21.0.9` (`C:\Program Files\Android\Android Studio\jbr`), Android SDK `35` (`%LOCALAPPDATA%\Android\Sdk`), Gradle `8.11.1`, AGP `8.9.2`, Kotlin `2.2.20`
- **Executed Command:** `.\gradlew.bat testDebugUnitTest assembleDebug --stacktrace`
- **Exit Code:** **`0` (`BUILD SUCCESSFUL`)**
- **Debug APK Artifact (Wave 9B Right-Sized 3-Tab Live-Server Build):** `E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk` (**`20,601,031` bytes**, ~`19.65 MiB`, built `2026-12-14 18:37:01 +07:00`)

| JUnit4 + `MockWebServer` Test Suite | Executed | Passed | Failed | Errors | Verified Coverage Scope |
| :--- | :-: | :-: | :-: | :-: | :--- |
| `vn.edu.hust.smarthome.DtoAndTelemetryMapperTest` | 6 | **6** | 0 | 0 | `snake_case` DTOs, `ApiResponse<T>` null-key omission, Node A/Node B missing/null sensor fault safety (`null` never coerced to `0.0`), stale timestamp detection |
| `vn.edu.hust.smarthome.ApiErrorMapperTest` | 4 | **4** | 0 | 0 | `400` `"Sai định dạng: field: msg"` parser, `401`/`403`/`404`/`409`/`500`, offline & timeout mapping |
| `vn.edu.hust.smarthome.EnvironmentConfigAndSecurityTest` | 4 | **4** | 0 | 0 | Out-of-the-box `https://api.taika.id.vn` `PRODUCTION` default & HTTPS enforcement, single-latency `"UP"` health check, cross-origin switch token/sample wipe & Bearer isolation, truncated raw-JWT log scrubbing |
| `vn.edu.hust.smarthome.RepositoryContractTest` | 4 | **4** | 0 | 0 | `camelCase` `/devices` query params, `201` auth/device flows, `demoSimulationEnabled == false` out-of-the-box authentic server state, `README` §2 role helpers, and pending ThingsBoard RPC guard |
| `vn.edu.hust.smarthome.TokenAuthenticatorConcurrencyTest` | 3 | **3** | 0 | 0 | 8-way concurrent `401` single-flight refresh rotation (1 `/auth/refresh` call), family-revocation session wipe preserving `expiryReason`, `/auth/logout` `401` skipping refresh |
| **Total** | **21** | **21** | **0** | **0** | **`100% PASS` (`0` skipped, `0.854s` test runtime)** |

### 7.2. Bugs Caught & Consumer UX Improvements Applied Across Waves

| ID | Source Wave | Severity | Finding Summary | Verified Fix & Code Location |
| :--- | :--- | :-: | :--- | :--- |
| **BUG-01** | Wave 2B Unit Test | `P1` | Unwinding original `401` response in `ApiErrorMapper` overwrote `TokenAuthenticator`'s specific refresh-revocation `expiryReason` (`"Refresh token đã bị thu hồi"`). | `AuthRepositoryImpl.handleSessionExpired` preserves an already-set `SessionState.Unauthenticated.expiryReason`. |
| **BUG-02** | Wave 3B Review (`#1`) | `P1` | Switching `EndpointSettings` to a new server origin retained the previous server's tokens and `UserProfile`, risking cross-origin Bearer/refresh leakage. | Bound `StoredSessionSnapshot` to canonical `originUrl`, blocked cross-origin auth in `AuthHeaderInterceptor`/`TokenAuthenticator`, and wiped tokens + telemetry samples on origin change. |
| **BUG-03** | Wave 3B Review (`#2`) | `P1` | `selectHome()` executed Keystore AES-GCM Binder I/O synchronously on `Dispatchers.Main`, while `writeSnapshot()` used async `.apply()` for single-use rotated refresh tokens. | Cached `StoredSessionSnapshot` in memory inside `EncryptedSessionTokenStore`, switched token writes/clears to synchronous `.commit()`, and dispatched `selectHome()` persistence on `ioDispatcher`. |
| **BUG-04** | Wave 3B Review (`#3`) | `P1` | `ROLE_ADMIN` `"Tất cả Nhà"` (`selectedHomeId = null`) snapped back to `homes.first().homeId`, and `HomesRoomsScreen` showed a `ROLE_USER` empty-home prompt for seeded `admin` (`homes = []`). | Preserved `selectedHomeId = null` whenever `user.isSystemAdmin` across ViewModels/store and added a dedicated `ROLE_ADMIN` Global System Access card on `HomesRoomsScreen`. |
| **BUG-05** | Wave 3A BlueStacks (`QA-1`) | `P1` | `DevicesViewModel`/`DevicesScreen` short-circuited `GET /devices` and hid Search + `FilterChip` controls when `user.homes` was empty. | Removed early short-circuit so `GET /smarthome/api/v1/devices` executes live with `homeId = null` and keeps Search + type/status filter chips interactive above the contextual empty card. |
| **BUG-06** | Wave 3B (`#4`) & `QA-3` | `P2` | Server health badge duplicated latency (`"Server UP (746ms) (746 ms)"`). | Normalized `EnvironmentRepositoryImpl` `statusText` to `"UP"`, rendering single latency `"Kết nối ổn định (<ms> ms)"`. |
| **BUG-07** | Wave 3A BlueStacks (`QA-2`) | `P2` | Tapping `Mặc định` after selecting an unapplied `PRODUCTION` draft chip left `PRODUCTION` visually highlighted when stored settings were already default. | Reset `draftEnvironment` to the default environment alongside `draftOriginOverride = ""` in `EnvironmentConfigSection.kt`. |
| **BUG-08** | Wave 3B Review (`#5`) | `P2` | Rapid filter/home switching did not cancel prior in-flight load coroutines. | Tracked and cancelled `loadJob` / `loadMoreJob` / `loadRoomsJob` before new loads across all list/dashboard/detail ViewModels. |
| **BUG-09** | Wave 3B Review (`#6`) | `P2` | Expired `access_token` during `POST /auth/logout` triggered `TokenAuthenticator` refresh, minting an unrevoked `RT_2` server-side. | Excluded `/auth/logout` in `TokenAuthenticator.authenticate()` (`0` refresh calls on logout `401`, full local wipe guaranteed). |
| **BUG-10** | Wave 3B Review (`#7`) | `P2` | In-memory `sessionSamplesByDevice` trend buffer persisted across user logout/re-login in the same process. | Added `DeviceRepository.clearSessionSamples()` invoked on logout, session expiry, password change, and origin switch. |
| **BUG-11** | Wave 3B Review (`#8`) | `P2` | `BuildConfig.DEFAULT_*_ORIGIN_URL` constants were unwired, and `>16 KiB` truncated JSON peek bodies needed a raw-JWT fallback scrubber. | Wired `BuildConfig` URLs into `AppEnvironment` and added `RAW_JWT_FALLBACK_REGEX` (`eyJ...` -> `<REDACTED>`) plus `"current_password"`/`"new_password"` scrubbing in `RedactingLoggingInterceptor`. |
| **BUG-12** | Wave 5A BlueStacks (`QA-4`) | `P2` | `NodeAEnvironmentCard` header `Row` lacked `Modifier.weight(1f)` on title `Text`, compressing `SensorHealthBadge` vertically into an `18px` column on portrait screens. | Added `Modifier.weight(1f)` + `Spacer(SpacingTokens.xs)` in `DeviceDetailScreen.kt` (plus `TopAppBar` ellipsis & weighted right-aligned `KeyValueRow`), rendering `SensorHealthBadge` horizontally on one line. |
| **BUG-13** | Wave 5A BlueStacks (`QA-5`) | `P2` | Navigating back from `DeviceDetailScreen` after `PUT`/`PATCH`/`DELETE` showed cached pre-mutation device list until manual Refresh, and `ROLE_ADMIN` `+ Add Device` required typing `Home ID` manually. | Wired `devicesMutationVersion` (`rememberSaveable(userKey)`) across `SmartHomeApp.kt` & list/dashboard/homes ViewModels for automatic cross-screen reload without duplicate initial fetches. |
| **UX-14** | Wave 6 User Feedback | `P1` | User-facing UI exposed developer/protocol jargon (`JWT`, `Keystore`, `DNS HTTPS`, `Tailscale`, `ROLE_USER`, HTTP verbs/paths, `homes = []`, `clear_room`, raw ISO timestamps). | Overhauled all screens + `core/data` fallback strings, added `ConsumerFormatters.kt` (`dd/MM/yyyy` & `dd/MM/yyyy • HH:mm`), hid `ROLE_USER` badge, translated all roles/statuses to natural consumer Vietnamese, and collapsed `Cài đặt máy chủ` by default (`UI_JARGON_HIT_COUNT = 0`). |
| **BUG-15** | Wave 8B Review (`P1-1`/`P2-2`) | `P1` | `executeControlCommand` could mutate local demo overlays when simulation was OFF. | Guarded `DeviceRepositoryImpl.executeControlCommand` inside `synchronized(engineLock)` to reject actuation cleanly when `!_demoSimulationEnabled.value` (`0` overlay/feed mutations). |
| **UX-16** | Wave 8B/8C (`P2-1` & `#84`) | `P2` | Trigger source `"homeowner_app"` fell back to English `"homeowner app"`, and 3 compact labels wrapped/truncated on narrow portrait cards. | Localized `"homeowner_app" -> "Ứng dụng Chủ nhà"` in `ConsumerFormatters.kt` and polished compact labels (`"Tự làm mới"`, `"Nhiệt độ"`, `"Tắt còi"`). |
| **UX-17** | Wave 9 User Scope Right-Sizing | `P1` | Right-size app strictly to real repo requirements (`README.md` §2 & `HANDOFF` §4.1–4.3), deferring unfinished Backend APIs without synthetic simulation clutter. | Simplified navigation to **3 tabs** (`Tổng quan` • `Thiết bị` • `Tài khoản`), removed `RealtimeScreen`/`RealtimeViewModel`, defaulted `demoSimulationEnabled = false` (`100%` authentic server data + `5s` polling), deferred unimplemented `setThresholds` & 7-day history, and organized `DeviceDetailScreen` into 3 clean cards with disabled pending controls awaiting Backend ThingsBoard RPC API. |

### 7.3. Live BlueStacks (`-s 127.0.0.1:5556`) E2E, Regression & Secret-Hygiene Receipts (`100% PASS`)

- **Target Isolation:** Exclusively **BlueStacks `Rvc64` (`-s 127.0.0.1:5556`)** via Android SDK `adb.exe` (`protocol 1.0.41`). OFF-LIMITS MuMu instances (`emulator-5554`, `127.0.0.1:5555`, `127.0.0.1:7555`, `127.0.0.1:16384`) were completely untouched.
- **Logcat Crash, ANR & Secret-Hygiene Audit (`24,111` cumulative lines = `20,800` Waves 3–6 + `1,691` Wave 8C + `729` Wave 8D + `891` Wave 9C):**
  - **`0`** `FATAL EXCEPTION`, **`0`** `AndroidRuntime` errors, **`0`** `ANR in vn.edu.hust.smarthome`.
  - **`0`** raw passwords (`password`, `current_password`, `new_password`, including `owner` & `ROLE_ADMIN` logins), **`0`** raw `eyJ...` JWT access tokens, **`0`** unredacted `Authorization: Bearer` headers, and **`0`** raw `refresh_token` strings (`SmartHomeHttp` logged `<REDACTED>` on every sensitive header and JSON field).

| E2E / Regression Flow | Live Action Executed on BlueStacks (`127.0.0.1:5556`) | Observed Backend / UI Result | Verdict |
| :--- | :--- | :--- | :-: |
| **E2E-01: Cold Launch & Health Probe** | Cold start `vn.edu.hust.smarthome/.MainActivity` & open Pre-Login Server Config sheet | `GET /actuator/health` -> `200 UP`, single-latency indicator rendered cleanly. | **PASS** |
| **E2E-02: `401` Invalid Login Handling** | Submit masked invalid login (`qa_invalid_probe_401`) | `POST /smarthome/api/v1/auth/login` -> `401` (`107ms`); localized Vietnamese error card displayed, `0` crashes. | **PASS** |
| **E2E-03: Live `201` Registration & Onboarding** | Register QA user (`POST /auth/register`, masked password fields) | `201 Created` (`253ms`) -> Home Dashboard rendered consumer onboarding welcome card with `Mã tài khoản` and working `Tải lại` (`GET /auth/me` -> `200`, `39ms`). | **PASS** |
| **E2E-04: Houses/Rooms & Live Devices Search/Filters** | Navigate to **Nhà & Phòng** and **Thiết bị**; toggle `Môi trường` + `Đang hoạt động` chips & search `node-a` | Clean consumer `Ngôi nhà của tôi` view; live `GET /devices?deviceType=ENVIRONMENT&connectionStatus=ONLINE&keyword=node-a&page=0&size=20&sort=createdAt,desc` -> `200 OK` (`74ms`) with interactive `Xóa bộ lọc`. | **PASS** |
| **E2E-05: `PRODUCTION` HTTPS Guard & `Mặc định` Reset** | Select `Máy chủ chính thức` (`PRODUCTION`) with HTTP URL; test `Mặc định` reset | HTTP URL rejected (`"Máy chủ chính thức yêu cầu địa chỉ bắt đầu bằng https://"` + Save disabled); `Mặc định` snapped chip back to default immediately. | **PASS** |
| **E2E-06: Cold-Boot Keystore Restore** | Force-stop app (`am force-stop vn.edu.hust.smarthome`) & relaunch fresh process | Keystore AES-256-GCM session decrypted and verified via `GET /auth/me` (`200 OK`, `89ms`), landing directly on authenticated Home Dashboard. | **PASS** |
| **E2E-07: Password Change, Re-Login & Logout All** | Execute `PUT /auth/change-password` -> re-login with new password -> `Đăng xuất khỏi tất cả thiết bị` (`logout_all=true`) | `PUT /auth/change-password` -> `200 OK` (`363ms`, body redacted) -> re-login notice -> `POST /auth/login` (`200 OK`, `237ms`) -> `POST /auth/logout` (`200 OK`, `54ms`) -> clean Auth screen. | **PASS** |
| **E2E-08: `ROLE_ADMIN` Populated Dashboard & Read-Only `node-a`/`node-b` Detail** | Sign in as `ROLE_ADMIN`, inspect populated Home Dashboard, `Nhà & Phòng` global admin view, and `node-a`/`node-b` Detail views (`GET` only) | Populated KPIs (`total_elements: 2`) & derived rooms (`Phòng Khách`, `Cửa Ra Vào`); single-line sensor badge + null-safe `--` / `Chưa có dữ liệu` metrics (`52ms`); `node-b` door-angle view (`141ms`); both team devices `100%` untouched. | **PASS** |
| **E2E-09: Full Live Device CRUD (`POST`/`GET`/`PUT`/`PATCH`/`DELETE`) & Auto-Refresh** | Verify all 6 `/smarthome/api/v1/devices` REST endpoints against temporary `qa-android-temp-01`/`02` and restore original `2 / 2` DB state | `POST /devices` -> `201 Created` (`117ms`); `GET` -> `200` (`61ms`); `PUT` -> `200` (`170ms`); `PATCH` -> `200` (`145ms`, `room_id: null`); `DELETE` -> `200` (`46ms`) + automatic reload to `2 / 2` (`66ms`). | **PASS** |
| **E2E-10: Consumer UX De-Jargon Audit (`Wave 6C`)** | Hot-upgrade over active user session on BlueStacks (`127.0.0.1:5556`) & run 30+ pattern XML hierarchy scan across all tabs + expanded `Cài đặt máy chủ` | Active Keystore session preserved seamlessly; `Ngày tham gia: 14/12/2026`, `Bạn chưa tham gia ngôi nhà nào.`, single-line security buttons, collapsed `Cài đặt máy chủ`, **`UI_JARGON_HIT_COUNT = 0`**. | **PASS** |
| **E2E-11: Live TLS 1.3 HTTPS (`https://api.taika.id.vn`) Cutover (`Wave 8C/8D`)** | Upgrade to `v2` `https://api.taika.id.vn` default, sign in as `owner` (`Chủ Nhà - Nhóm 9`) over system CA `TLSv1.3` | Native Android 11 TLS 1.3 (`GET /actuator/health` `200`, `POST /auth/login` `200`, `GET /devices?homeId=1` `200`, `GET /devices/node-a` & `node-b` `200`) verified live with zero Tailscale dependency. | **PASS** |
| **E2E-12: Right-Sized 3-Tab Authentic UI & Live `POST /auth/refresh` (`Wave 9C`)** | Hot-upgrade Wave 9 APK over `owner` session (`automatic POST /auth/refresh -> 200 OK` on cold launch), verify 3-tab nav (`Tổng quan` • `Thiết bị` • `Tài khoản`) & 3-card `node-a` Detail | Authentic server counts (`Đang hoạt động: 0 / 2`, `Ngoại tuyến: 2`), `5s` live polling, honest `--` / `Chưa có dữ liệu` + deferred 7-day history note, disabled pending control panel (`"Đang chờ máy chủ mở API điều khiển thiết bị"`), and active `"Đổi tên & Chuyển phòng"` verified live. | **PASS** |

### 7.4. Independent Code & Security Audit Sign-Off (`APPROVED`)

- **Final Audit Verdict (Waves 4C, 5D, 6C, 8D & 9C Independent Read-Only Reviews):** **`APPROVED` (`0` P0 Blockers, `0` Open P1/P2 Defects, `0` Regressions, `0` Consumer Jargon Leaks)**
  - **Gate A — API Contract, `HANDOFF` §4.1–4.3 Honesty & Right-Sized 3-Tab UX:** **`PASS`** (1:1 parity & **`13 / 13 LIVE_TESTED_PASS`** across all 12 OpenAPI REST endpoints + `/actuator/health`, `demoSimulationEnabled == false` authentic live server state by default, zero fake optimistic toggles, `lightRaw` & `Mô hình cửa` fidelity, `README.md` §2 `Chủ nhà` vs `Thành viên` role split, and deferred 7-day history / pending RPC control card).
  - **Gate B — Official `https://api.taika.id.vn` TLS 1.3 Default, Keystore, Origin Isolation & Secret Hygiene:** **`PASS`** (out-of-the-box `https://api.taika.id.vn` `PRODUCTION` default over system CA `TLSv1.3`, `network_security_config.xml` global HTTPS, zero TLS bypasses, origin-bound Keystore AES-256-GCM storage with `allowBackup="false"`, and full header/JSON/raw-JWT log redaction verified across `24,111` live Logcat lines).
  - **Gate C — Concurrency, Single-Flight Refresh, Resilience & Runtime Stability:** **`PASS`** (single-flight `TokenAuthenticator` verified both in 8-way concurrency unit tests and live `POST /auth/refresh -> 200 OK` on BlueStacks, synchronous `.commit()` + off-Main-thread Keystore writes, **`21 / 21` unit tests `PASS`**, and `100% PASS` live BlueStacks verification over `https://api.taika.id.vn`).
