# SmartHome IoT Android Application — Architecture & Implementation Tracker

> **Project:** HUST IT4735 Smart Home IoT System (Group 9 — ESP32, ThingsBoard Cloud, Spring Boot 3 BFF, Android Kotlin/Jetpack Compose)
> **Android Module Path:** `android/` (`applicationId` / `namespace`: `vn.edu.hust.smarthome`)
> **Active Git Branch:** `feat/android-smarthome-app` (merged with latest `origin/main` at `54f5581116eb85dd1544035556e23ad814b67fff`)
> **Live Production HTTPS Backend (Default):** **`https://api.taika.id.vn`** (`TLSv1.3` Cloudflare + Let's Encrypt `ISRG Root X1`/`X2`, OpenAPI 3.1.0 v2 at `/v3/api-docs` — **`50` operations across 7 tags** under `/smarthome/api/v1`; internal Tailscale `http://100.72.238.14:8090` preserved as fallback)
> **Document Policy:** Strictly evidence-first (**Backend v2 `50`-operation OpenAPI contract + `/actuator/health` integrated & live-verified**, **`27 / 27` Unit Tests `PASS`**, Official Android Studio Emulator `Pixel5_API30_Play` `emulator-5560` E2E `PASS`). Zero passwords, JWT access tokens, refresh tokens, or device provisioning tokens are stored in this document or repository.

---

## 1. Master Implementation Plan & Engineering Breakdown

### 1.1. Phased Delivery Roadmap (Phases 0–11)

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
| **Phase 10** | **Backend v2 (`54f5581`) Merge, DropBox Crash Forensics & Android Studio AVD** | Cleanly merge `origin/main` (`54f5581` -> `2031c93`), audit expanded 50-operation `/v3/api-docs` (`48,239` bytes), extract `dumpsys dropbox` crash root cause (`BUG-18` `LazyColumn` duplicate key `"1"`), and boot isolated Official Android Studio AVD `Pixel5_API30_Play` (`emulator-5560`). | **DONE (`VERIFIED`)** |
| **Phase 11** | **Backend v2 Homes, Join/Approval, Rooms, Users & 2-Step X.509 Device Wizard** | Eliminate `Lazy*` key collisions app-wide, upgrade to 4 consumer tabs (`Tổng quan` • `Nhà & Phòng` • `Thiết bị` • `Tài khoản`), integrate `HomeRole` (`ADMIN`/`MEMBER`), `DeviceType.OTHER`, Join-by-Invite-Code & Approval, Rooms/Members CRUD, Profile edit, and 2-step `PKI_SIGN` Device Onboarding (`27/27` tests `PASS` + `emulator-5560` E2E `PASS`). | **DONE (`VERIFIED`)** |

### 1.2. Zero-Collision Module & File Ownership Matrix

| Engineering Stream | Exclusive File & Package Ownership | Responsibility Boundary |
| :--- | :--- | :--- |
| **Repo & Architecture (`repo-arch`)** | Phase 0 Git operations; `docs/ANDROID_IMPLEMENTATION_TRACKER.md` | Safe Git backup/sync, monorepo & firmware/backend source audit, API/architecture documentation, evidence tracking. |
| **Backend API Audit (`backend-api`)** | Scratch OpenAPI & curl verification harness (outside `e:\IoT`) | Live `/v3/api-docs` extraction, runtime contract probing, JWT/refresh rotation verification, error schema cataloging. |
| **Android Core/Data (`android-app`)** | `android/{.gitignore,settings.gradle.kts,build.gradle.kts,gradle.properties,local.properties,gradlew*,gradle/**}`, `android/app/{build.gradle.kts,proguard-rules.pro}`, `AndroidManifest.xml`, `res/xml/network_security_config.xml`, `res/values/{strings,themes}.xml`, `SmartHomeApplication.kt`, `MainActivity.kt`, `vn.edu.hust.smarthome.{core,data,domain}/**`, `app/src/test/**` | Gradle/SDK build wiring, `EnvironmentConfig`, `NetworkSecurityConfig`, Keystore token storage, OkHttp/Retrofit, single-flight `TokenAuthenticator`, repositories, and JUnit4 + `MockWebServer` unit tests. |
| **Android UI/UX (`android-ui`)** | `android/app/src/main/res/values/ui_strings.xml`, `android/app/src/main/java/vn/edu/hust/smarthome/ui/{theme,components,navigation,screens}/**` | Material 3 Teal-Slate theme, reusable state scaffolds, responsive navigation shell, pure Compose `Canvas` telemetry charts, ViewModels, and API-truthful screens consuming `AppContainer`. |
| **Emulator & QA (`qa-emulator`)** | Official Android Studio AVD `Pixel5_API30_Play` (`emulator-5560`) & BlueStacks forensics | Toolchain/SDK discovery, emulator isolation (protecting OFF-LIMITS MuMu instances), DropBox crash forensics, live APK E2E verification & screenshots. |
| **Security Reviewer (`reviewer`)** | Strictly READ-ONLY across all repository files | Independent Gate A / Gate B / Gate C code, contract, security, and runtime evidence sign-off. |

### 1.3. Phase 0 & Phase 10 Git Backup & Synchronization Receipts (`VERIFIED`)

- **Official Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git`
- **Pre-Sync Safety Backup:** Local `main` had 1 unpushed firmware commit (`a041c63631d4d11c2ca5829ca887440e358ff5f2` — `fix(node-a): synchronize DHT scheduler with physical read timing`) ahead of stale `origin/main` (`a9bed2d`). Preserved permanently on local branch **`backup/pre-android-sync-20261214`** (`a041c63631d4d11c2ca5829ca887440e358ff5f2`).
- **Untouched Local/Ignored Files:** `.ai-team/`, `.pio-home/`, `AGENTS.md`, `firmware/node-environment/.pio/`, `firmware/node-security/.pio/` remained intact; zero stashes existed; zero destructive commands (`git clean` or force-push) were executed.
- **Remote Branch Inventory (`git fetch origin --prune`):**
  - `origin/main` -> **`54f5581116eb85dd1544035556e23ad814b67fff`** (advanced from `30de5c282fa08c251aba9e87b9522f9eef92c1f3` by 5 commits: `3960b59` Backend v2 Homes/Rooms/Users/X.509/PKI APIs, `22e7be1` backend `.gitignore`, `0d8104a` ESP32 X.509 ECDSA attestation + serial `PKI_SIGN`, `69cb1fd` Node-A ThingsBoard shared-attribute thresholds + NVS, `54f5581` merge)
  - `origin/feat/node-a-thingsboard` -> `ad6ef81` (ancestor of `origin/main`, merged via PR #4 `a23f954`)
  - `origin/backend` -> `7b55c51` (initial single-module Spring Boot scaffold; superseded by multi-module `backend/` on `origin/main`)
  - `origin/hoang` -> `1cd0a8c` (`docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx`, ancestor of `origin/main`)
  - `origin/docs/2-project-readme` -> `46dc82c` (`README.md`, ancestor of `origin/main`)
- **Active Branch Verification:** `feat/android-smarthome-app` initially branched from `30de5c282fa08c251aba9e87b9522f9eef92c1f3` and cleanly merged `origin/main` (`54f5581116eb85dd1544035556e23ad814b67fff`) at merge commit **`2031c932c90f0d3670e8fffcc9d0b83d7169316d`** with zero file conflicts.

---

## 2. Repository vs Live Backend Reality Analysis

### 2.1. Architecture Evolution Across Repository Checkpoints

Auditing the repository history alongside the live HTTPS deployment (`https://api.taika.id.vn`) reveals four architectural checkpoints:

1. **Checkpoint A — Legacy Custom MQTT Specification (`<= a9bed2d`):**
   - Documented in [README.md](../README.md), [PLAN_PHAN_CUNG_FIRMWARE.md](PLAN_PHAN_CUNG_FIRMWARE.md), [mqtt-v1.md](../contracts/mqtt-v1.md), and Sections 1–9 of [HANDOFF_BACKEND_ANDROID.md](HANDOFF_BACKEND_ANDROID.md).
   - Proposed standalone **Eclipse Mosquitto + X.509 mTLS + Node.js/Express + 12 custom `smarthome/v1/{device_id}/...` topics**. Those sections remain `LEGACY / REFERENCE` for domain semantics (hysteresis rules, sensor fault null-safety, SG90 door model safety, offline edge autonomy).
2. **Checkpoint B — ThingsBoard Migration Draft (`d3038d8`..`a9bed2d`):**
   - Documented in [thingsboard-v1.md](../contracts/thingsboard-v1.md) and Section 10 of [HANDOFF_BACKEND_ANDROID.md](HANDOFF_BACKEND_ANDROID.md) (`TB-DEC-01`..`TB-DEC-09`).
3. **Checkpoint C — Initial Spring Boot 3 Backend v1 (`30de5c2`, 12 Endpoints):**
   - Multi-module Spring Boot 3 BFF (`AuthController` + `DeviceController`, Flyway `V1`/`V2`, Kafka, PostgreSQL 17) + ESP32 ThingsBoard Cloud MQTT TLS firmware (`node-a`, `node-b`).
4. **Checkpoint D — Active Backend v2 & X.509 Attestation Stack on `origin/main` (`54f5581`) & Live `https://api.taika.id.vn`:**
   - **Backend v2 (`3960b59`, Flyway `V3`–`V5`, 7 Controllers / `50` OpenAPI Operations):** Expanded `/v3/api-docs` (`48,239` bytes) to 7 tags (`Authentication`, `Users`, `Homes`, `Rooms`, `Devices`, `Device Provisioning`, `PKI Admin (CRL)`), normalized `HomeRole` strictly to **`ADMIN` (`Chủ nhà`)** and **`MEMBER` (`Thành viên`)** (`HomeRole.OWNER` removed in `V3`), added `DeviceType.OTHER`, added 8-char `invite_code` Home Join Request & Approval workflow, added Rooms & Home Members CRUD, and replaced direct `POST /devices` with **2-step X.509 2-Tier PKI + ECDSA Proof-of-Possession Device Provisioning** (`provision-challenge` -> Redis `nonce` -> `register-x509` -> live ThingsBoard Cloud device creation & `ACCESS_TOKEN` issuance).
   - **ESP32 Firmware Updates (`0d8104a`, `69cb1fd`):** Added `device_attestation` ECDSA P-256 signer with Serial `PKI_INFO` / `PKI_SIGN <nonce>` JSON output (`0d8104a`), and Node A automation threshold sync via ThingsBoard Shared Attributes + NVS (`69cb1fd`).

```mermaid
flowchart LR
    subgraph Edge["ESP32 Edge Nodes (ECDSA PKI_SIGN + TLS 8883)"]
        NA["Node A (ENV_NODE_V1)<br/>DHT11/DHT22 + BH1750/LDR<br/>LED + 12V Fan (D4184)"]
        NB["Node B (SEC_NODE_V1)<br/>PIR + Home/Away Switch<br/>Buzzer + SG90 Door Model"]
    end

    subgraph Cloud["ThingsBoard Cloud"]
        TB["mqtt.thingsboard.cloud:8883<br/>Provisioned Devices, Telemetry, Attributes, RPC"]
    end

    subgraph BFF["Spring Boot 3 Backend BFF v2 (api.taika.id.vn)"]
        KF["Apache Kafka + Redis<br/>Telemetry Ingest & 180s PKI Nonce"]
        API["smarthome-core REST API v2 (50 Ops)<br/>/smarthome/api/v1/{auth,users,homes,devices,pki}<br/>+ /actuator/health"]
        PG[("PostgreSQL 17<br/>13 Flyway V1-V5 Tables")]
    end

    subgraph Mobile["Android App (vn.edu.hust.smarthome)"]
        APP["Kotlin + Jetpack Compose M3 (4 Tabs)<br/>Keystore JWT + Single-Flight Refresh"]
    end

    NA <-->|"MQTTS 8883"| TB
    NB <-->|"MQTTS 8883"| TB
    API <-->|"Provision / Rotate / Unbind"| TB
    TB -->|"Webhook / Kafka Ingest"| KF
    KF <--> API
    API <--> PG
    APP <-->|"HTTPS TLS 1.3 (api.taika.id.vn)"| API
```

### 2.2. PostgreSQL Schema (`V1`–`V5`, 13 Tables) vs Exposed Backend REST API v2

Flyway migrations `V1`–`V5` define **13 tables**, and Backend v2 (`54f5581` & live `https://api.taika.id.vn/v3/api-docs`) exposes **7 REST controllers (`50` OpenAPI operations across 48 REST routes) + `/actuator/health`**:

| PostgreSQL Table (`V1`–`V5`) | Exposed in Backend REST v2? | How Android v2 Consumes / Handles This Domain |
| :--- | :--- | :--- |
| `users` (`V1`) | **YES** (`AuthController` + `UserController`) | Auth (`register`, `login`, `me`, `change-password`) + Profile (`GET`/`PATCH /users/me`, `GET /users/lookup`, plus `ROLE_ADMIN` `/users` admin endpoints). |
| `refresh_tokens` (`V1`) | **YES** (`AuthController`) | `POST /auth/refresh` (`48h` JWT TTL, single-flight rotation & family reuse revocation), `POST /auth/logout`. |
| `homes` (`V1`, `V3`) | **YES** (`HomeController`) | `GET /homes`, `GET /homes/{id}` (`invite_code` visible only to `HomeRole.ADMIN`/`ROLE_ADMIN`), `PATCH /homes/{id}`, `POST /homes/{id}/regenerate-invite-code`, `GET /homes/lookup`, and `ROLE_ADMIN` `POST`/`DELETE /homes`. |
| `home_members` (`V1`, `V3`) | **YES** (`HomeController`) | Strictly `HomeRole.ADMIN` (`Chủ nhà`) & `HomeRole.MEMBER` (`Thành viên`); non-paginated `GET /homes/{id}/members`, `POST` add member, `PATCH` role, `DELETE` remove, `POST /homes/{id}/leave`. |
| `home_join_requests` (`V3`) | **YES** (`HomeController` + `UserController`) | Resident `POST /homes/join-requests/by-code`, `POST /homes/{id}/join-requests`, `GET`/`DELETE /users/me/join-requests`; Homeowner `GET /homes/{id}/join-requests` + `POST .../approve` & `.../reject`. |
| `rooms` (`V1`, `V5`) | **YES** (`RoomController`) | Full `GET` list/detail, `POST`, `PUT`, `PATCH`, and `DELETE /homes/{homeId}/rooms/{roomId}` (case-insensitive unique room name per home; deleting a room safely unassigns devices). |
| `devices` (`V1`, `V4`) | **YES** (`DeviceController` + `DeviceProvisioningController`) | `GET` list/detail (`ENVIRONMENT`, `SECURITY`, `OTHER` + X.509 metadata), `PUT`/`PATCH` (`name`, `room_id`, `clear_room`), `POST /rotate-token`, `DELETE` unbind + TB revoke, and 2-step `provision-challenge` + `register-x509` onboarding. |
| `revoked_certificates` (`V4`) | **YES (`ROLE_ADMIN` ONLY)** (`PkiAdminController`) | Server-side X.509 CRL enforced automatically during `register-x509`; `GET`/`POST`/`DELETE /pki/revocations` restricted strictly to system `ROLE_ADMIN` (`403` for `ROLE_USER`). |
| `device_latest_state` (`V1`) | **EMBEDDED READ-ONLY** | Joined automatically into `DeviceResponse.latest_telemetry` (`JSONB`) and `DeviceResponse.last_telemetry_ts`. |
| `telemetry_records` (`V1`) | **LIVE (đọc từ ThingsBoard timeseries)** | `GET /devices/{id}/telemetry/history` + `/telemetry/latest` (Backend đọc trực tiếp timeseries ThingsBoard; bảng `telemetry_records` không được ghi ở Phase 1). Android vẽ `TelemetryHistoryChartCard` (`1h/6h/24h/7d`). |
| `control_logs` (`V1`) | **LIVE (`POST /devices/rpc/command`)** | Mỗi lệnh RPC được Backend ghi `control_logs` (`APPLIED`/`REJECTED`/`TIMEOUT`/`ERROR`, `latency_ms`). Android vẽ điều khiển từ `rpc-manifest` SDUI (`GET /devices/rpc/support`) — xem §8.3. |
| `automation_configs` (`V1`) | **QUA RPC `setThresholds`** | Ngưỡng hysteresis Node A được gửi qua RPC `setThresholds` (form SDUI chỉ Chủ nhà) và firmware đồng bộ Shared Attributes/NVS; chưa có REST CRUD riêng cho bảng này. |
| `security_alerts` (`V1`) | **LIVE qua WebSocket** | STOMP `/topic/homes/{homeId}/alerts` (`SECURITY_ALERT`); chưa có REST `GET /alerts` lịch sử. |

### 2.3. OpenAPI (`/v3/api-docs`) vs Live Runtime Discrepancies Caught in Wave 1

1. **`POST /auth/register` Status Code:** OpenAPI declares `"200"`, but `AuthController.register()` actually returns **`HTTP 201 Created`** (`code: 201`). Retrofit handles any `2xx` response cleanly.
2. **Mixed Naming Convention (`snake_case` Body vs `camelCase` Query/Path):** Global Jackson `PropertyNamingStrategies.SNAKE_CASE` serializes 100% of JSON request/response bodies in `snake_case`, whereas Spring MVC `@RequestParam` / `@PathVariable` parameters on `DeviceController` use **`camelCase`** (`deviceId`, `homeId`, `roomId`, `deviceType`, `connectionStatus`, `keyword`, `page`, `size`, `sort`).
3. **Flat `Pageable` Query Binding:** SpringDoc renders unannotated `Pageable` as a nested `pageable` query object in `/v3/api-docs`, but live runtime verification confirmed standard flat query parameters (`?page=0&size=20&sort=createdAt,desc`) bind directly.
4. **Null-Field Omission in `ApiResponse<T>`:** `@JsonInclude(NON_NULL)` omits `error` and `trace_id` on `2xx` responses and omits `message` on `4xx/5xx` responses (`data` is `null` via `@JsonInclude(ALWAYS)`). Kotlin `kotlinx.serialization` DTOs must declare default `= null` values with `ignoreUnknownKeys = true` and `explicitNulls = false`.
5. **Dynamic JSON Maps (`client_attributes`, `latest_telemetry`):** SpringDoc types `Map<String, Object>` as `additionalProperties: { type: object }`, while runtime values are primitives (`Double`, `Int`, `Boolean`, `String`) or `null`. Android parses these safely as `JsonObject?` without assuming nested JSON objects.

---

## 3. Complete Live API Integration Matrix (Backend v2 — `50` OpenAPI Operations + `/actuator/health`)

All **7 OpenAPI v2 controller tags (`50` operations across 48 REST routes; `register-x509` exposes 3 content-type operations for JSON/multipart/form)** plus `/actuator/health` were audited against live **`https://api.taika.id.vn`** and Spring Boot source (`54f5581`):

| Ops | Tag | HTTP Methods & `/smarthome/api/v1` Paths | Auth & `@PreAuthorize` Rule | Request (`camelCase` Query/Path, `snake_case` Body) & `ApiResponse<T>` Contract | Android Integration (`SmartHome*Api` / Repository / UI) | Verification Status |
| :-: | :--- | :--- | :--- | :--- | :--- | :--- |
| **1–6** | **Authentication** (`6`) | `POST /auth/register` (`201`), `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me`, `PUT /auth/change-password` | Public (`register`, `login`, `refresh`); `Bearer JWT` (`logout`, `me`, `change-password`) | `AuthTokenResponse` (`expires_in_seconds = 172800`), `UserProfileResponse` (`homes: List<HomeMembershipDto>` with `home_role: ADMIN\|MEMBER`) | `AuthApiService`, `TokenAuthenticator` (single-flight), `AuthRepository`, `Login`/`Register`/`ProfileScreen` | **`LIVE_TESTED_PASS`** + Unit Tests |
| **7–11** | **Users — Resident** (`5`) | `GET /users/me`, `PATCH /users/me`, `GET /users/lookup?identifier=...`, `GET /users/me/join-requests?status=...`, `DELETE /users/me/join-requests/{requestId}` | `Bearer JWT` (`join-requests` strictly `hasRole('USER')`; `/users/lookup` returns active `ROLE_USER` summaries) | `UpdateMyProfileRequest { email?, full_name? }` -> `UserProfileResponse`; `UserSummaryResponse`; `PageResponse<HomeJoinRequestResponse>` (`PENDING\|APPROVED\|REJECTED\|CANCELLED`) | `SmartHomeUserApi`, `AuthRepository.updateMyProfile`, `HomeRepository`, `ProfileScreen` (`Chỉnh sửa hồ sơ`), `HomesRoomsScreen` | **`LIVE_TESTED_PASS`** (`emulator-5560`) + `MockWebServer` |
| **12–16** | **Users — System Admin** (`5`) | `GET /users`, `GET /users/{userId}`, `POST /users`, `PATCH /users/{userId}`, `DELETE /users/{userId}` | `ROLE_ADMIN` ONLY (`403` for `ROLE_USER`) | System-level user administration (`CreateUserRequest`, `AdminUpdateUserRequest`) | Server-side admin management scope (mobile consumer UI intentionally focuses on resident/home workflows) | **RBAC `403` Verified** |
| **17–22** | **Homes — Core & Lookup** (`6`) | `GET /homes`, `GET /homes/{homeId}`, `GET /homes/lookup?homeId=&inviteCode=`, `PATCH /homes/{homeId}`, `POST /homes/{homeId}/regenerate-invite-code`, `POST`/`DELETE /homes` *(7 routes incl. admin)* | `GET`/`lookup`: Bearer; `PATCH`/`regenerate`: `ROLE_ADMIN` or Home `ADMIN` (`PATCH` requires `tb_customer_id == null && admin_user_id == null` for Home `ADMIN`!); `POST`/`DELETE /homes`: `ROLE_ADMIN` ONLY | `HomeResponse` (`invite_code` masked to `null` for `MEMBER`, `primary_admin`, `my_home_role: ADMIN\|MEMBER`, counts); `HomeLookupResponse`; `UpdateHomeRequest { name?, address? }`; `CreateHomeRequest` (`201`) | `SmartHomeHomeRoomApi`, `HomeRepository`, `HomesRoomsScreen` (Invite code share/regenerate, Edit Home, Lookup preview, `ROLE_ADMIN` Create Home) | **`LIVE_TESTED_PASS`** (`emulator-5560`) + `MockWebServer` |
| **24–28** | **Homes — Join Requests** (`5`) | `POST /homes/join-requests/by-code` (`201`), `POST /homes/{homeId}/join-requests` (`201`), `GET /homes/{homeId}/join-requests`, `POST /homes/{homeId}/join-requests/{requestId}/approve`, `POST .../reject` | Create: strictly `hasRole('USER')`; List/Approve/Reject: `ROLE_ADMIN` or Home `ADMIN` | `CreateJoinRequestByCodeRequest { invite_code* (4..16), message? }`; `ReviewJoinRequest { review_note? }` -> `HomeJoinRequestResponse` (Approve adds `HomeRole.MEMBER`) | `SmartHomeHomeRoomApi`, `HomeRepository` (`onHomeMembershipChanged` auto-refreshes `/auth/me`), `HomesRoomsScreen` (`Xin vào ngôi nhà` & `✓ Duyệt` / `Từ chối`) | **`LIVE_TESTED_PASS`** (`emulator-5560` E2E full cycle) |
| **29–33** | **Homes — Members & Leave** (`5`) | `GET /homes/{homeId}/members`, `POST /homes/{homeId}/members` (`201`), `PATCH /homes/{homeId}/members/{userId}`, `DELETE /homes/{homeId}/members/{userId}`, `POST /homes/{homeId}/leave` | `GET`: Home member/`ROLE_ADMIN`; `POST`/`PATCH`/`DELETE`: `ROLE_ADMIN` or Home `ADMIN`; `leave`: strictly `hasRole('USER')` (`last_admin_required` enforced) | **`GET /members` returns raw `ApiResponse<List<HomeMemberResponse>>` (non-paginated!)**; `AddHomeMemberRequest { user_id?, username_or_email?, home_role: ADMIN\|MEMBER }` (auto-approves pending join request) | `SmartHomeHomeRoomApi`, `HomeRepository`, `HomesRoomsSections` (Member list, Add by username/email, Role switch, Remove, Leave Home) | **`LIVE_TESTED_PASS`** (`emulator-5560`) + `MockWebServer` |
| **34–39** | **Rooms** (`6`) | `GET /homes/{homeId}/rooms`, `GET /homes/{homeId}/rooms/{roomId}`, `POST /homes/{homeId}/rooms` (`201`), `PUT .../{roomId}`, `PATCH .../{roomId}`, `DELETE .../{roomId}` | `GET`: Home member/`ROLE_ADMIN`; `POST`/`PUT`/`PATCH`/`DELETE`: `ROLE_ADMIN` or Home `ADMIN` | `CreateRoomRequest`/`UpdateRoomRequest { name* (unique CI per home -> 409), description? }`; `PatchRoomRequest { name?, description?, clear_description? }` -> `RoomResponse` (`DELETE` safely unassigns devices) | `SmartHomeHomeRoomApi`, `HomeRepository`, `HomesRoomsScreen` (Room CRUD) + synced room chips in `DevicesScreen` & `DeviceDetailScreen` | **`LIVE_TESTED_PASS`** (`emulator-5560` Create & Delete) |
| **40–45** | **Devices** (`6`) | `GET /devices`, `GET /devices/{deviceId}`, `PUT /devices/{deviceId}`, `PATCH /devices/{deviceId}`, `DELETE /devices/{deviceId}`, `POST /devices/{deviceId}/rotate-token` | `GET`: Member/`ROLE_ADMIN`; `PUT`/`PATCH`/`DELETE`/`rotate-token`: `ROLE_ADMIN` or Home `ADMIN` *(old `POST /devices` deleted!)* | `DeviceType`: `ENVIRONMENT\|SECURITY\|OTHER`; `DeviceResponse` adds `serial_number?`, `model_code?`, `cert_serial_number?`, `provisioned_at?`; `UpdateDeviceRequest { name*, room_id? }`; `PatchDeviceRequest { name?, room_id?, clear_room? }`; `RotateDeviceTokenResponse` | `SmartHomeDeviceApi`, `DeviceRepository`, `DashboardScreen`, `DevicesScreen` (`Thiết bị khác` filter), `DeviceDetailScreen` (Edit/Move room, Rotate token, Unbind/Delete) | **`LIVE_TESTED_PASS`** + `MockWebServer` |
| **46–47** *(4 ops)* | **Device Provisioning** (`2` routes / `4` ops) | `POST /homes/{homeId}/devices/provision-challenge`, `POST /homes/{homeId}/devices/register-x509` (`201`, JSON / multipart / form-urlencoded) | `ROLE_ADMIN` or Home `ADMIN` | Step 1: `{ serial_number* }` -> `{ nonce, expires_in_seconds: 180 }`; Step 2: `{ device_name*, room_id?, nonce*, device_cert*, intermediate_cert?, signature* }` -> `ProvisionedDeviceCredentialsResponse { device_id, tb_device_id, serial_number, model_code, device_type, mqtt_host, mqtt_port, access_token }` (`ENV_NODE_V1` / `SEC_NODE_V1` / `SMART_SWITCH_1CH`) | `SmartHomeDeviceApi`, `DeviceRepository`, `ProvisionDeviceWizardDialog` (2-step wizard with `PKI_SIGN <nonce>` copy & 1-tap Serial JSON auto-fill + token copy card) | **`LIVE_TESTED_PASS`** (`provision-challenge` live on `emulator-5560` + `MockWebServer` full 2-step) |
| **48–50** | **PKI Admin (CRL)** (`3`) | `GET /pki/revocations`, `POST /pki/revocations`, `DELETE /pki/revocations/{certSerialNumber}` | `ROLE_ADMIN` ONLY (`403` for `ROLE_USER`) | X.509 certificate revocation list (`DEVICE` / `INTERMEDIATE_CA`) enforced server-side during `register-x509` | Server-side PKI authority scope (`ROLE_ADMIN` CRL ops excluded from consumer mobile UI) | **RBAC `403` Verified** |
| **Health** | **Actuator** (`1`) | `GET /actuator/health` | Public (Non-Swagger) | Raw JSON `{"groups":["liveness","readiness"],"status":"UP"}` | `LoginScreen` & `ProfileScreen` (`EnvironmentRepository.checkServerHealth`) | **`LIVE_TESTED_PASS`** (`TLSv1.3` on `emulator-5560`) |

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
  - `local/`: Keystore-backed `SessionTokenStore` (normalizing legacy cached `OWNER` -> `ADMIN`) and `EnvironmentPreferences`.
  - `remote/`: Dynamic host-rewrite interceptor, `AuthInterceptor`, `RedactingLoggingInterceptor` (scrubbing `password`, `current_password`, `new_password`, `access_token`, `refresh_token`, `token`, `signature`, and raw `eyJ...` JWTs), single-flight `TokenAuthenticator`, `AuthApiService`, `SmartHomeUserApi`, `SmartHomeHomeRoomApi`, `SmartHomeDeviceApi`, `snake_case` DTOs (`HomeRoomUserDtos.kt`, `DeviceDtos.kt`), and safe error/telemetry mappers.
  - `repository/`: `AuthRepositoryImpl`, `HomeRepositoryImpl` (21 methods covering Homes, Invite-Code Lookup, Join Requests/Approvals, non-paginated Members, Rooms CRUD, and `/auth/me` membership refresh callbacks), `DeviceRepositoryImpl` (including 2-step `provision-challenge` + `register-x509`, `rotate-token`, and in-memory `StateFlow<List<TelemetrySamplePoint>>` session ring-buffer), and `EnvironmentRepositoryImpl`.
- **`domain/`**: Pure Kotlin models (`UserProfile`, `HomeMembership`, `HomeRole`, `HomeDetail`, `HomeLookupPreview`, `HomeJoinRequest`, `JoinRequestStatus`, `HomeMember`, `RoomInfo`, `ProvisionChallenge`, `RegisterX509DeviceInput`, `ProvisionedDeviceCredentials`, `RotatedDeviceToken`, `SmartDevice`, `DeviceType`, `EnvironmentTelemetry`, `SecurityTelemetry`, `PagedResult`) and repository interfaces.
- **`ui/`**: Material 3 Teal-Slate theme (`theme/`), state & domain widgets (`components/`), adaptive **4-tab navigation** (`navigation/` — `Tổng quan` • `Nhà & Phòng` • `Thiết bị` • `Tài khoản`), and feature ViewModels + screens (`screens/{auth,dashboard,homes,devices,devicedetail,profile}/`).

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
- **Newly Self-Registered `ROLE_USER` (`homes = []`) Self-Service Join UX:**
  - Newly registered accounts (`POST /auth/register`, `homes = []`) can immediately preview any Home via its 8-character `invite_code` (`GET /homes/lookup?inviteCode=...`) and submit a Join Request (`POST /homes/join-requests/by-code`) directly inside **`Nhà & Phòng`**, track or cancel pending requests (`GET`/`DELETE /users/me/join-requests`), and gain full Home access as soon as a `Chủ nhà` (`HomeRole.ADMIN`) taps **`✓ Duyệt`**.

### 4.4. 4-Tab Backend v2 Consumer Workflow, 2-Step `PKI_SIGN` Onboarding & `Lazy*` Crash-Proof Keys

1. **Four Cohesive Consumer Tabs (`Tổng quan` • `Nhà & Phòng` • `Thiết bị` • `Tài khoản`):**
   - Promoted **`Nhà & Phòng`** to a dedicated first-class tab alongside `Tổng quan`, `Thiết bị`, and `Tài khoản` (`SmartHomeDestinations.kt`, `SmartHomeApp.kt`) to house Backend v2's Invite-Code sharing/regeneration, Resident Join Request & Homeowner Approval queue, Rooms CRUD, and Home Members management (`ROLE_ADMIN` additionally gets `Tạo nhà` via `POST /homes`, while `hasRole('USER')`-only join/leave actions are strictly gated to `isResidentUser`).
   - Universal Compose `LazyColumn` / `LazyVerticalGrid` safety: **every** dynamic `items(...)` list across the entire app applies `.distinctBy` deduplication at ingestion plus disjoint type-prefixed string keys (`"dash_device_${it.id}"`, `"device_grid_${it.id}"`, `"my_join_req_${it.id}"`, `"home_card_${it.homeId}"`, `"pending_join_req_${it.id}"`, `"room_api_${it.id}"`, `"member_row_${it.userId}"`), eliminating cross-entity numeric key collisions permanently (`BUG-18`).
2. **100% Authentic Live Server Data By Default (`demoSimulationEnabled = false`):**
   - `DeviceRepositoryImpl` defaults `_demoSimulationEnabled = MutableStateFlow(false)` (and resets it to `false` in `clearSessionSamples()`), guaranteeing every screen displays authentic live server state from `https://api.taika.id.vn` (`ONLINE` vs `OFFLINE`, real `latest_telemetry` or `--` / `"Chưa có số liệu cảm biến"`, `lightRaw` fallback `"${lightRaw} mức sáng"` when `lightLux == null`, exhaustive `DeviceType.OTHER` `"Thiết bị khác"` support, and `5s` live server polling on `Tổng quan` & `Chi tiết thiết bị`).
3. **`HomeRole.ADMIN` (`Chủ nhà`) vs `HomeRole.MEMBER` (`Thành viên`) & Consumer-Friendly 2-Step Device Onboarding:**
   - `DomainMappers.toWireRoleString()` emits strictly `"ADMIN"` or `"MEMBER"` (never `"OWNER"`), and `UpdateHomeRequestDto` strictly omits `tb_customer_id`/`admin_user_id` so `HomeRole.ADMIN` `PATCH /homes/{id}` passes Spring `@PreAuthorize`.
   - `ProvisionDeviceWizardDialog` guides `Chủ nhà` through Backend v2's 2-step onboarding without exposing crypto jargon (`X.509`/`ECDSA` never appear in user-facing copy): **Step 1** requests a 180s server `nonce` (`POST /homes/{homeId}/devices/provision-challenge`) with one-tap `Sao chép lệnh ký (PKI_SIGN)`; **Step 2** parses the JSON line printed by ESP32 Serial `PKI_SIGN <nonce>` (`0d8104a`) via one-tap `Dán dữ liệu xác nhận từ mạch` (stripping any serial prefix around `{...}`), calls `POST /homes/{homeId}/devices/register-x509`, and displays the issued ThingsBoard token with a copy button for firmware flashing.
4. **Clean 3-Card `Chi tiết thiết bị` & Deferred Backend v3 APIs:**
   - **Card 1 — `Số liệu & Trạng thái hiện tại`:** Live 5s-polled sensor/status grid, conditional in-session `TelemetrySessionChart`, and honest caption `"Biểu đồ lịch sử 7 ngày sẽ hiển thị khi máy chủ mở API lịch sử."`
   - **Card 2 — `Điều khiển thiết bị`:** Firmware-aligned preview controls (`setMode`, `setLamp`, `setFan`; `setSecurityMode`, `Mô hình cửa` `0°/45°/90°`, `Tắt còi`) rendered explicitly disabled (`enabled = false`) beneath `"Đang chờ máy chủ mở API điều khiển thiết bị"`.
   - **Card 3 — `Quản lý & Thông tin`:** Connection status, room, serial/model metadata, friendly timestamps, and active `"Đổi tên & Chuyển phòng"`, `"Cấp lại mã kết nối thiết bị"` (`POST /devices/{id}/rotate-token`), and `"Gỡ thiết bị"` (`DELETE /devices/{id}`) for `Chủ nhà`.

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

### 5.2. Demo & Backend v3 Team Coordination Guide

1. **In-App Home Join / Approval & 2-Step Device Onboarding (Backend v2 Active):**
   - **Joining a Home (`Thành viên`):** Newly registered residents open **`Nhà & Phòng`** -> tap **`Xin vào ngôi nhà`** -> enter the Homeowner's 8-character `invite_code` -> preview Home info (`GET /homes/lookup`) -> tap **`Gửi yêu cầu tham gia`**. The Homeowner (`Chủ nhà`, `HomeRole.ADMIN`) sees the incoming request under **`Yêu cầu xin vào nhà`** and taps **`✓ Duyệt`** (or adds a member directly by username/email).
   - **Adding a Device (`Chủ nhà`):** After a DB reset (`DataInitializer` seeds `"Nhà Nhóm 9 - HUST"`, `"Phòng Khách"`, and `"Cửa Ra Vào"` with `0` pre-seeded devices), `Chủ nhà` opens **`Thiết bị`** -> taps **`+ Thêm thiết bị`** -> enters the ESP32 serial number to issue a 180s challenge -> runs `PKI_SIGN <nonce>` over ESP32 Serial (`115200` baud) or `backend/scripts/pki-factory.ps1` -> pastes the JSON line in Step 2 to provision the device onto ThingsBoard Cloud and receive its MQTT connection token.
2. **Backend REST v3 Coordination Roadmap (Remaining Unexposed Domains):**
   - Four existing PostgreSQL domains remain unmapped in `/v3/api-docs` v2 (`54f5581`) and have clean seams prepared in Android:
     - `/smarthome/api/v1/devices/{deviceId}/commands` two-way ThingsBoard RPC downlink actuation (`control_logs`);
     - `/smarthome/api/v1/devices/{deviceId}/telemetry` 7-day historical time-range queries (`telemetry_records`);
     - `/smarthome/api/v1/homes/{homeId}/automation` threshold REST endpoints (`automation_configs` — currently synced directly via ThingsBoard Shared Attributes in `69cb1fd`);
     - `/smarthome/api/v1/alerts` & WebSocket/SSE push (`security_alerts`).

---

## 6. Build, Local SDK/JDK Pinning & Official Android Studio Emulator Run Guide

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

### 6.3. Official Android Studio Emulator (`emulator-5560`) Deployment & Safety Rules

- **Strict Emulator Isolation:**
  - **PRIMARY ACTIVE TARGET:** **Official Android Studio Emulator (`Pixel5_API30_Play`)** -> ADB serial **`emulator-5560`** (Android 11 / API 30 `Google Play` `x86`, `1080x2340` @ `440` dpi, launched via `C:\Android\Sdk\emulator\emulator.exe -avd Pixel5_API30_Play -port 5560 -dns-server 8.8.8.8,1.1.1.1 -gpu host -no-boot-anim` so it never collides with port `5554`/`5555`; secondary BlueStacks `127.0.0.1:5556` used in earlier Waves 3–9).
  - **OFF-LIMITS (DO NOT TOUCH):** MuMu hypervisor serials (`emulator-5554`, `127.0.0.1:5555`, `127.0.0.1:7555`, `127.0.0.1:16384`) belong to a separate workload and must never be targeted.
  - **ADB Binary Safety:** Always use Android SDK `adb.exe` (`protocol 1.0.41`, e.g., `C:\Users\HUNG PHAM\AppData\Local\Android\Sdk\platform-tools\adb.exe`) and **never** invoke `HD-Adb.exe` (`protocol 1.0.36`, which kills the ADB server).

```powershell
$adb = "C:\Users\HUNG PHAM\AppData\Local\Android\Sdk\platform-tools\adb.exe"

# Launch Official Android Studio AVD on dedicated port 5560 (if not already running)
# Start-Process "C:\Android\Sdk\emulator\emulator.exe" -ArgumentList "-avd Pixel5_API30_Play -port 5560 -dns-server 8.8.8.8,1.1.1.1 -gpu host -no-boot-anim"

# Verify Official Android Studio AVD target connection
& $adb -s emulator-5560 get-state

# Install & launch SmartHome IoT debug APK exclusively on emulator-5560
& $adb -s emulator-5560 install -r E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk
& $adb -s emulator-5560 shell am start -n vn.edu.hust.smarthome/.MainActivity

# Stream app-scoped logs (all auth/provisioning secrets are redacted by RedactingLoggingInterceptor)
& $adb -s emulator-5560 logcat --pid=$(& $adb -s emulator-5560 shell pidof -s vn.edu.hust.smarthome)
```

---

## 7. Verified Test, E2E & Security Audit Receipts

### 7.1. Final Gradle Build & Unit Test Suite Receipts (`PASS`)

- **Working Directory:** `E:\IoT\android`
- **Pinned Toolchain:** OpenJDK `21.0.9` (`C:\Program Files\Android\Android Studio\jbr`), Android SDK `35` (`%LOCALAPPDATA%\Android\Sdk`), Gradle `8.11.1`, AGP `8.9.2`, Kotlin `2.2.20`
- **Executed Command:** `.\gradlew.bat testDebugUnitTest assembleDebug --stacktrace`
- **Exit Code:** **`0` (`BUILD SUCCESSFUL`)**
- **Debug APK Artifact (Wave 11B Backend v2 4-Tab Live-Server Build):** `E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk` (**`20,601,031` bytes**, ~`19.65 MiB`, built `2026-12-15 21:46:01 +07:00`)

| JUnit4 + `MockWebServer` Test Suite | Executed | Passed | Failed | Errors | Verified Coverage Scope |
| :--- | :-: | :-: | :-: | :-: | :--- |
| `vn.edu.hust.smarthome.DtoAndTelemetryMapperTest` | 7 | **7** | 0 | 0 | `snake_case` DTOs, `HomeRole.ADMIN`/`MEMBER` RBAC & legacy `OWNER` fallback, `DeviceType.OTHER` + X.509 metadata, Node A/Node B null sensor fault safety (`null` never coerced to `0.0`), stale timestamp detection |
| `vn.edu.hust.smarthome.HomeAndProvisioningRepositoryTest` | 5 | **5** | 0 | 0 | `lookupHome`, `requestJoinByCode` (`201`) & `approveJoinRequest`, non-paginated `getHomeMembers` & `primaryAdmin` derivation, `Rooms` CRUD, 2-step `provision-challenge` + `register-x509` + `rotate-token`, and `updateMyProfile`/`lookupUser` |
| `vn.edu.hust.smarthome.ApiErrorMapperTest` | 4 | **4** | 0 | 0 | `400` `"Sai định dạng: field: msg"` parser, `401`/`403`/`404`/`409`/`500`, offline & timeout mapping |
| `vn.edu.hust.smarthome.EnvironmentConfigAndSecurityTest` | 4 | **4** | 0 | 0 | Out-of-the-box `https://api.taika.id.vn` `PRODUCTION` default & HTTPS enforcement, single-latency `"UP"` health check, cross-origin switch token/sample wipe & Bearer isolation, truncated raw-JWT log scrubbing |
| `vn.edu.hust.smarthome.RepositoryContractTest` | 4 | **4** | 0 | 0 | `camelCase` `/devices` query params, `201` auth flows, `demoSimulationEnabled == false` out-of-the-box authentic server state, `README` §2 role helpers, and pending ThingsBoard RPC guard |
| `vn.edu.hust.smarthome.TokenAuthenticatorConcurrencyTest` | 3 | **3** | 0 | 0 | 8-way concurrent `401` single-flight refresh rotation (1 `/auth/refresh` call), family-revocation session wipe preserving `expiryReason`, `/auth/logout` `401` skipping refresh |
| **Total** | **27** | **27** | **0** | **0** | **`100% PASS` (`0` skipped, `0.973s` test runtime)** |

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
| **UX-17** | Wave 9 User Scope Right-Sizing | `P1` | Right-size app strictly to real repo requirements (`README.md` §2 & `HANDOFF` §4.1–4.3), deferring unfinished Backend APIs without synthetic simulation clutter. | Simplified navigation, removed `RealtimeScreen`/`RealtimeViewModel`, defaulted `demoSimulationEnabled = false` (`100%` authentic server data + `5s` polling), deferred unimplemented `setThresholds` & 7-day history, and organized `DeviceDetailScreen` into 3 clean cards with disabled pending controls awaiting Backend ThingsBoard RPC API. |
| **BUG-18** | Wave 10C `dumpsys dropbox` Forensics | `P0` | Opening `Nhà & Phòng` crashed immediately (`java.lang.IllegalArgumentException: Key "1" was already used` in `SubcomposeLayout.kt:1055`, extracted via `dumpsys dropbox --print data_app_crash` & `activity exit-info` — `0` native crashes) because `HomesRoomsScreen` rendered both Home `#1` (`homeId = 1L`) and Room `#1` (`room.id = 1L`) with unprefixed numeric keys inside the same `LazyColumn`. | Namespaced **100%** of `LazyColumn` / `LazyVerticalGrid` static `item(key = ...)` and dynamic `items(..., key = ...)` blocks across the entire app (`"my_join_req_${it.id}"`, `"home_card_${it.homeId}"`, `"pending_join_req_${it.id}"`, `"room_api_${it.id}"`, `"member_row_${it.userId}"`, `"dash_device_${it.id}"`, `"device_grid_${it.id}"`) paired with `.distinctBy` deduplication at ViewModel ingestion. Verified `0` crashes on `emulator-5560` rendering Home `#1` + Room `#1` + Room `#2` + Members simultaneously. |

### 7.3. Live Official Android Studio Emulator (`emulator-5560`) & BlueStacks E2E Receipts (`100% PASS`)

- **Target Isolation:** Wave 11C E2E executed on **Official Android Studio Emulator `Pixel5_API30_Play` (`-s emulator-5560`)** (Waves 3–9 on BlueStacks `-s 127.0.0.1:5556`) via Android SDK `adb.exe` (`protocol 1.0.41`). OFF-LIMITS MuMu instances (`emulator-5554`, `127.0.0.1:5555`, `127.0.0.1:7555`, `127.0.0.1:16384`) were completely untouched.
- **Logcat Crash, ANR & Secret-Hygiene Audit (`33,344` cumulative lines = `24,111` Waves 3–9 + **`9,233` Wave 11C on `emulator-5560` / `5,179` HTTP lines, single continuous `PID 8766`**):**
  - **`0`** `FATAL EXCEPTION`, **`0`** `AndroidRuntime` errors, **`0`** `ANR in vn.edu.hust.smarthome`.
  - **`0`** raw passwords (`password`, `current_password`, `new_password`), **`0`** raw `eyJ...` JWT access tokens, **`0`** unredacted `Authorization: Bearer` headers, **`0`** raw `refresh_token` strings, **`0`** raw ThingsBoard `access_token`s, and **`0`** raw ECDSA `signature` values (`SmartHomeHttp` logged `<REDACTED>` on every sensitive header and JSON field).

| E2E / Regression Flow | Live Action Executed on Emulator (`127.0.0.1:5556` Waves 3–9 / `emulator-5560` Wave 11C) | Observed Backend / UI Result | Verdict |
| :--- | :--- | :--- | :-: |
| **E2E-01: Cold Launch & Health Probe** | Cold start `vn.edu.hust.smarthome/.MainActivity` & open Pre-Login Server Config sheet | `GET /actuator/health` -> `200 UP`, single-latency indicator rendered cleanly. | **PASS** |
| **E2E-02: `401` Invalid Login Handling** | Submit masked invalid login (`qa_invalid_probe_401`) | `POST /smarthome/api/v1/auth/login` -> `401` (`107ms`); localized Vietnamese error card displayed, `0` crashes. | **PASS** |
| **E2E-03: Live `201` Registration & Onboarding** | Register QA user (`POST /auth/register`, masked password fields) | `201 Created` (`253ms`) -> Home Dashboard rendered consumer onboarding welcome card with `Mã tài khoản` and working `Tải lại` (`GET /auth/me` -> `200`, `39ms`). | **PASS** |
| **E2E-04: Houses/Rooms & Live Devices Search/Filters** | Navigate to **Nhà & Phòng** and **Thiết bị**; toggle `Môi trường` + `Đang hoạt động` chips & search `node-a` | Clean consumer `Ngôi nhà của tôi` view; live `GET /devices?deviceType=ENVIRONMENT&connectionStatus=ONLINE&keyword=node-a&page=0&size=20&sort=createdAt,desc` -> `200 OK` (`74ms`) with interactive `Xóa bộ lọc`. | **PASS** |
| **E2E-05: `PRODUCTION` HTTPS Guard & `Mặc định` Reset** | Select `Máy chủ chính thức` (`PRODUCTION`) with HTTP URL; test `Mặc định` reset | HTTP URL rejected (`"Máy chủ chính thức yêu cầu địa chỉ bắt đầu bằng https://"` + Save disabled); `Mặc định` snapped chip back to default immediately. | **PASS** |
| **E2E-06: Cold-Boot Keystore Restore** | Force-stop app (`am force-stop vn.edu.hust.smarthome`) & relaunch fresh process | Keystore AES-256-GCM session decrypted and verified via `GET /auth/me` (`200 OK`, `89ms`), landing directly on authenticated Home Dashboard. | **PASS** |
| **E2E-07: Password Change, Re-Login & Logout All** | Execute `PUT /auth/change-password` -> re-login with new password -> `Đăng xuất khỏi tất cả thiết bị` (`logout_all=true`) | `PUT /auth/change-password` -> `200 OK` (`363ms`, body redacted) -> re-login notice -> `POST /auth/login` (`200 OK`, `237ms`) -> `POST /auth/logout` (`200 OK`, `54ms`) -> clean Auth screen. | **PASS** |
| **E2E-08: `ROLE_ADMIN` Populated Dashboard & Read-Only `node-a`/`node-b` Detail** | Sign in as `ROLE_ADMIN`, inspect populated Home Dashboard, `Nhà & Phòng` global admin view, and `node-a`/`node-b` Detail views (`GET` only) | Populated KPIs & derived rooms (`Phòng Khách`, `Cửa Ra Vào`); single-line sensor badge + null-safe `--` / `Chưa có dữ liệu` metrics (`52ms`); `node-b` door-angle view (`141ms`). | **PASS** |
| **E2E-09: Live Device Metadata CRUD & Auto-Refresh** | Verify `/smarthome/api/v1/devices` metadata update/room clear/delete and cross-tab `devicesMutationVersion` reload | `GET` -> `200`; `PUT` -> `200`; `PATCH` (`{"clear_room":true}`) -> `200`; `DELETE` -> `200` + automatic list reload. | **PASS** |
| **E2E-10: Consumer UX De-Jargon Audit (`Wave 6C`/`11C`)** | Full-tree scan across all 4 tabs, dialogs, and expanded `Cài đặt máy chủ` | Friendly `dd/MM/yyyy • HH:mm` dates, consumer Vietnamese labels, zero `X.509`/`ECDSA`/`JWT`/`Keystore`/`Tailscale`/`ROLE_USER` leaks (`UI_JARGON_HIT_COUNT = 0`). | **PASS** |
| **E2E-11: Live TLS 1.3 HTTPS (`https://api.taika.id.vn`) Cutover (`Wave 8C`–`11C`)** | Connect out-of-the-box to `https://api.taika.id.vn` over Android 11 Conscrypt system CA `TLSv1.3` (`TLS_AES_256_GCM_SHA384`) | `GET /actuator/health` `200`, `POST /auth/login` `200`, `GET /homes` `200`, `GET /devices` `200` verified live on `emulator-5560` with zero Tailscale dependency. | **PASS** |
| **E2E-12: Authentic Live Server UI & `POST /auth/refresh` (`Wave 9C`/`10C`)** | Verify single-flight `POST /auth/refresh` rotation (`200`) & post-DB-reset expired-refresh graceful redirect (`401` -> Login) | `demoSimulationEnabled == false` authentic live server state, `5s` polling, deferred 7-day history note, disabled pending RPC controls, and zero crashes on post-reset `401`. | **PASS** |
| **E2E-13: `BUG-18` `LazyColumn` Fix & Live Rooms CRUD (`emulator-5560` Wave 11C)** | Open **`Nhà & Phòng`** as `owner` (`HomeRole.ADMIN` -> `Chủ nhà`) with Home `#1` + Room `#1` (`Phòng Khách`) + Room `#2` (`Cửa Ra Vào`) + Members; create & delete temporary room `"Phong Lam Viec QA"` | Full scroll top-to-bottom with **`0` crashes** (`PID 8766` continuous); `POST /homes/1/rooms` -> `201` (auto-synced to `Thiết bị` room chips & wizard), `DELETE /homes/1/rooms/{id}` -> `200` restoring 2 seeded rooms. | **PASS** |
| **E2E-14: Live 2-Step `+ Thêm thiết bị` Onboarding Wizard (`emulator-5560` Wave 11C)** | Open **`Thiết bị`** (confirming `Thiết bị khác` chip for `DeviceType.OTHER`), tap **`+ Thêm thiết bị`**, submit serial `ESP32-ENV-QA01` | `POST /homes/1/devices/provision-challenge` -> `200 OK` (live 64-hex `nonce`, `180s` TTL, `Sao chép lệnh ký (PKI_SIGN)`), Step 2 rendered room chips + `Dán dữ liệu xác nhận từ mạch` cleanly. | **PASS** |
| **E2E-15: Full `"Xin vào nhà -> Chủ nhà Duyệt vào nhà"` Lifecycle (`emulator-5560` Wave 11C)** | Login as resident `@qa_emu_10c` (`homes=[]`) -> lookup Home by 8-char invite code -> submit join request -> login as `owner` -> tap **`✓ Duyệt`** -> verify member list & clean up | `GET /homes/lookup?inviteCode=<redacted>` -> `200` -> `POST /homes/join-requests/by-code` -> `201` (`Yêu cầu đã gửi của tôi (1)`) -> `POST /homes/1/join-requests/{id}/approve` -> `200` (`Thành viên trong nhà (3)`) -> `DELETE /homes/1/members/6` -> `200` restoring 2 seeded members. | **PASS** |
| **E2E-16: Resident Profile Edit (`PATCH /users/me`, `emulator-5560` Wave 11C)** | Open **`Tài khoản`** -> tap **`Chỉnh sửa hồ sơ`** -> verify pre-filled `full_name` & `email` -> tap **`Lưu thay đổi`** | `PATCH /smarthome/api/v1/users/me` -> `200 OK` (`470ms`), updated profile reflected immediately across tabs. | **PASS** |

### 7.4. Independent Code & Security Audit Sign-Off (`APPROVED`)

- **Final Audit Verdict (Waves 4C, 5D, 6C, 8D, 9C & 11C Independent Read-Only Reviews):** **`APPROVED` (`0` P0 Blockers, `0` Open P1/P2 Defects, `0` Regressions, `0` Consumer Jargon Leaks)**
  - **Gate A — Backend v2 `50`-Operation Contract, `@PreAuthorize` Parity & 4-Tab Consumer UX:** **`PASS`** (1:1 parity across all 38 modified/new Wave 11 files against `openapi_v2.json`, Spring Boot v2 controllers, and firmware `0d8104a` `PKI_SIGN` JSON format; `HomeRole` strictly `"ADMIN"`/`"MEMBER"` on wire; `DeviceType.OTHER` exhaustive; non-paginated `GET /homes/{id}/members`; `UpdateHomeRequestDto` `@PreAuthorize` compliance; `hasRole('USER')` vs `ROLE_ADMIN` gating; and honest deferred Backend v3 RPC/history boundaries).
  - **Gate B — Official `https://api.taika.id.vn` TLS 1.3 Default, Keystore, Origin Isolation & Secret Hygiene:** **`PASS`** (out-of-the-box `https://api.taika.id.vn` `PRODUCTION` default over system CA `TLSv1.3`, `network_security_config.xml` global HTTPS, zero TLS bypasses, origin-bound Keystore AES-256-GCM storage with `allowBackup="false"`, and full header/JSON/raw-JWT/TB-token/ECDSA-signature redaction verified across `33,344` cumulative live Logcat lines).
  - **Gate C — Compose `Lazy*` Crash Elimination, Single-Flight Refresh & Runtime Stability:** **`PASS`** (`BUG-18` `LazyColumn` duplicate-key crash eliminated across 100% of `LazyColumn`/`LazyVerticalGrid` blocks via disjoint type-prefixed keys + `.distinctBy`, single-flight `TokenAuthenticator`, **`27 / 27` unit tests `PASS`**, and single-PID `0`-crash multi-account E2E verification on Official Android Studio Emulator `Pixel5_API30_Play` `emulator-5560`).

---

## 8. Phase 12 — QR Scanner, BLE GATT X.509 Provisioning, WebSocket STOMP 1.2 & Telemetry History/Attributes (`2026-12-20`)

- **Base Sync:** Fast-forwarded local `main` from `22f76f1` to `origin/main` (`2b42821`, pulling firmware BLE GATT provisioning `44de425` and OTA updates). **Did NOT merge `origin/smarthome-backend` (`072c7e3`) into `main`** per backend guidance; contracts were audited read-only from `origin/smarthome-backend` and live `https://api.taika.id.vn`.
- **Live Backend Probe (`VERIFIED`):**
  - `GET https://api.taika.id.vn/actuator/health` → `{"groups":["liveness","readiness"],"status":"UP"}`
  - `GET https://api.taika.id.vn/v3/api-docs` → exposes `/devices/{deviceId}/telemetry/history`, `/devices/{deviceId}/telemetry/latest`, and `/devices/{deviceId}/attributes` (35 paths total).
  - `GET wss://api.taika.id.vn/smarthome/ws` TLS WebSocket Upgrade → **`HTTP/1.1 101 Switching Protocols`** via Cloudflare.
- **Implemented Modules (Android only):**
  - **CameraX `1.4.2` + bundled ML Kit Barcode Scanning `17.3.0`** (offline QR decoding) + manifest runtime permissions (`CAMERA`, `BLUETOOTH`/`BLUETOOTH_ADMIN`/`ACCESS_FINE_LOCATION` with `maxSdkVersion="30"`, `BLUETOOTH_SCAN` `neverForLocation`, `BLUETOOTH_CONNECT`, `uses-feature required="false"`).
  - **New REST APIs + DTOs:** `GET /devices/{deviceId}/telemetry/history`, `GET /devices/{deviceId}/telemetry/latest`, `GET /devices/{deviceId}/attributes`, plus optional `mqtt_scheme` on `ProvisionedDeviceCredentialsResponseDto`.
  - **Native OkHttp WebSocket STOMP 1.2 Client:** `StompFrameCodec` + `SmartHomeStompClient` + `RealtimeRepositoryImpl` (`Authorization: Bearer <token>` in STOMP `CONNECT` header only, `10000ms` heartbeats, shared `TokenAuthenticator.getOrRefreshAccessToken` lock, exponential backoff reconnect, automatic resubscribe, automatic disconnect on logout/origin change, HTTP 5s polling fallback).
  - **QR Payload Parser:** `DeviceQrParser` matching `pki-cli` `qr_payload.json` (`{"v":1,"sn":"...","mc":"...","cert_sn":"..."}`) with optional raw serial fallback.
  - **BLE GATT X.509 Provisioning Client:** `BleProvisioningProtocol` + `BleProvisioningClient` matching synced firmware `ble_provisioning_protocol.{h,cpp}` (`e7b50001`–`e7b50008`, `SmartHome-` prefix, `MTU=512`, chunked certs, nonce notify/read fallback, `<=512B` JSON config chunks, `SAVED_REBOOTING` wait, sequential mutex, strict `gatt.close()`).
  - **UI Updates:** `RealtimeStatusBadge` + session-scoped `LiveSecurityAlertRow` on Dashboard; `TelemetryHistoryChartCard` (`1h/6h/24h/7d`) & `DeviceScopeAttributesCard` (`CLIENT_SCOPE`/`SHARED_SCOPE`/`SERVER_SCOPE`) on Device Detail; `QrScannerDialog` (live CameraX + flash + gallery picker + manual fallback) & `BleProvisioningPanel` inside `ProvisionDeviceWizardDialog` (preserving manual `PKI_SIGN` mode); `wifi_password` & `device_access_token` added to `RedactingLoggingInterceptor`.
- **Verification Receipts:**
  - `.\gradlew.bat testDebugUnitTest assembleDebug --stacktrace` → **`BUILD SUCCESSFUL` (exit `0`)**, **`41 / 41` unit tests `PASS`** (`0` failures/errors/skipped).
  - Debug APK: `E:\IoT\android\app\build\outputs\apk\debug\app-debug.apk` (**`45,228,637` bytes**, includes bundled ML Kit `libbarhopper_v3.so`).
  - Emulator `Pixel5_API30_Play` (`emulator-5560`): cold install & launch **`Status: ok` (`TotalTime: 6772ms`)**, graceful expired-refresh redirect (`401 Refresh token không hợp lệ`), `dumpsys package` verified `MlKitInitProvider` & declared permissions, **`0` crashes / `0` ANRs / `0` secret leaks in Logcat**.
  - **NOT_VERIFIED (awaiting test account & USB debugging):** Authenticated live `wss://` STOMP frames, `/telemetry/history` & `/attributes` live data rendering, CameraX QR scan on real hardware, and physical ESP32 BLE GATT handshake (no Android USB device visible in `adb devices -l` / `Get-PnpDevice` during this session; off-limits MuMu `emulator-5554` / `127.0.0.1:16384` untouched).

### 8.1. Real-Device E2E Verification (`OPPO CPH2109`, Android 12 / SDK 31 / `arm64-v8a`) & Live Fixes (`2026-12-20`)

- **Physical Test Target:** `ec33abab` (`OPPO CPH2109`, Android `12` / SDK `31`, `arm64-v8a`, `BLE=true`, `Camera=true`).
- **SDK 31 Permission Audit (`dumpsys package`):** Strictly requests `CAMERA`, `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT`, `INTERNET`, `ACCESS_NETWORK_STATE` — **zero** `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` requested on Android 12+.
- **3 Real-Device Bugs Caught & Fixed:**
  1. `QrScannerDialog.kt`: Added `.clipToBounds()` + clipped `FrameLayout` wrapper around `PreviewView` (`clipChildren/clipToPadding/clipToOutline = true`) so `FILL_CENTER` `TextureView` cannot bleed over top/bottom bars in portrait or landscape.
  2. `DeviceDetailViewModel.kt`: Pass explicit `keys` (`resolveHistoryKeysForDevice`) to `GET /devices/{deviceId}/telemetry/history` to work around a live Backend/ThingsBoard bug where omitting `keys` returns `series: {}`.
  3. `DashboardViewModel.kt` / `DevicesViewModel.kt`: Automatically subscribe WebSocket STOMP when `ROLE_ADMIN` has `selectedHomeId == null` and a single home exists in `availableHomes`, eliminating misleading `"Chờ kết nối"` on initial load.
- **Real-Device & Live Backend E2E Receipts (`PASS`):**
  - Cold launch on `OPPO CPH2109`: `2086ms` (`PID 10379`), automatic **`Trực tiếp • WS`** (`WS OPEN (101) -> STOMP CONNECTED; resubscribing 4 topic(s)`).
  - Live Kafka → STOMP stream verified receiving real `TELEMETRY` messages from `Node B An Ninh` (`3` live events in `12s` on `/topic/homes/1/telemetry`).
  - Live `Node A Moi Truong` Detail: rendered **46 real server data points** (`12:26–13:25`, `Min: 5 lux / Max: 298 lux`) on `TelemetryHistoryChartCard` + all 18 `CLIENT_SCOPE` attributes (`BH1750`, `DHT11`, `firmware_version=1.2.0`, `mqtt_protocol=wss`, etc.).
  - Live CameraX + bundled offline ML Kit (`Selected local version of com.google.mlkit.dynamite.barcode`, `CameraState{type=OPEN, error=null}`): crisp clipped top/bottom bars, flash button detected, viewfinder overlay verified visually.
  - Live Android 12 BLE Scanner (`BluetoothLeScanner: onScannerRegistered() - status=0 scannerId=7`): starts & updates UI cleanly (`Đang tìm thiết bị SmartHome ESP32 gần đây…`).
  - **`41 / 41` unit tests `PASS`**, **`0` crashes / `0` ANRs / `0` secret leaks** in real-device Logcat.
  - **Still NOT_VERIFIED (awaiting physical ESP32 in BLE pairing mode + printed QR):** physical ESP32 GATT attestation/config push & physical QR scan recognition on actual hardware enclosure.

### 8.2. Live Meeting Multi-Role Audit (`ROLE_ADMIN` / `owner` / `member`) & Polish Fixes (`2026-12-20 21:00–21:16`)

- **Live Backend Timezone Update (`origin/smarthome-backend@50213a8`, UTC+7 `+07:00`):** Verified live on `https://api.taika.id.vn` across all 3 accounts (`admin` `ROLE_ADMIN`, `owner` `ROLE_USER` + `HomeRole.ADMIN`, `member` `ROLE_USER` + `HomeRole.MEMBER`); all Android timestamps (`dd/MM/yyyy • HH:mm` & chart axis `HH:mm`) render accurately in local `+07:00` time.
- **Full 3-Role UI & API RBAC Matrix (`PASS`):**
  - **`admin` (`OPPO CPH2109`, `ec33abab`):** `Chủ nhà` badge, `Trực tiếp • WS`, global `+ Tạo nhà`, Home/Room/Member management, `Node A` & `Node B` live charts/attributes/disabled RPC previews/management actions, `Tài khoản` dialogs (`Chỉnh sửa hồ sơ`, `Đổi mật khẩu`, `Cài đặt máy chủ`).
  - **`owner` (`emulator-5560`):** `Chủ nhà` badge, `Trực tiếp • WS`, `+ Thêm thiết bị`, `Sửa thông tin nhà`, `Thêm phòng`, `Thêm thành viên`, `Tham gia nhà khác bằng Mã mời`, `Rời khỏi nhà`, without global `+ Tạo nhà` (`GET /users` -> `HTTP 403`).
  - **`member` (`emulator-5560`):** `Thành viên` badge, `Trực tiếp • WS`, `Rời khỏi nhà`, read-only Rooms & Members list (zero edit/delete/invite-code/join-request controls; `GET /homes/1/join-requests` -> `HTTP 403`; `invite_code` redacted), zero `+ Thêm thiết bị`, zero device management buttons, and explicit read-only Security card notice (`Chỉ Chủ nhà mới có quyền...`).
- **Polish & Firmware Sync Fixes Shipped:**
  1. `ConsumerFormatters.kt`: Added `"motion_cleared" -> "Hết chuyển động"` to `formatSecurityEvent(...)` (eliminating raw `"motion cleared"` on `Node B An Ninh`) and added `formatLightLux(...)` (`< 10 lux` shows 1 decimal e.g. `0.8 lux`, `>= 10 lux` shows integer e.g. `228 lux`) wired into `DeviceSummaryCard.kt`, `DeviceDetailScreen.kt`, and `TelemetryCanvasChart.kt`.
  2. `TelemetryCanvasChart.kt`: Added Vietnamese labels for `lamp_on`, `fan_on`, `motion_detected`, `alarm_on` in `metricLabelForKey(...)`.
  3. `BleProvisioningClient.kt`: Increased `CONNECT_TIMEOUT_MS` from `12_000L` to `20_000L` matching firmware `origin/feat/firmware-mqtt-wss` (`c534cc6`).
- **Verification Receipts:** `.\gradlew.bat testDebugUnitTest assembleDebug --stacktrace` → **`BUILD SUCCESSFUL` (exit `0`)**, **`42 / 42` unit tests `PASS`**, live reinstalled & verified on `OPPO CPH2109` (`ec33abab`) with `0` app crashes and `0` secret leaks in Logcat.

### 8.3. RPC Control + Server-Driven UI (`GET /devices/rpc/support`, `POST /devices/rpc/command`) (`2026-12-21`)

- **Backend source:** `origin/smarthome-backend@fb47b30` (`DeviceRpcController`, `DeviceRpcService`, `RpcCommandValidator`), deployed live (`/v3/api-docs` = 38 paths). Not merged into `main` per backend team decision.
- **Android (main):** `RpcDtos.kt`, `RpcManifestMapper.kt`, `RpcSduiModels.kt`, `SduiDeviceControlCard.kt`, `DeviceDetailViewModel.loadRpcSupport()/sendSduiCommand()`, `NoReplayOnRequestTimeoutInterceptor` (blocks OkHttp auto-replay of POST on HTTP 408), `ApiErrorMapper` reads envelope `code` when Backend answers HTTP 200 + `success=false`.
- **Verification:** **`49 / 49` unit tests `PASS`** (`RpcSduiManifestTest`: parser, role filtering, validator incl. `lt` cross-field rule, integer coercion, string/object `rpc_schema`, MockWebServer contract incl. 404/408 + no-replay). Real device `OPPO CPH2109`: `TEST` device renders all 6 SDUI components from the live manifest; `calibrateSensors` → `10.3s` → Backend `408` timeout surfaced cleanly; `Node A` (`rpc_schema` 404) falls back to the locked preview with reason + retry. `0` crashes / `0` secret leaks.
- **NOT_VERIFIED:** real `APPLIED` round-trip on `Node A`/`Node B` (no `rpc-manifest` uploaded for their firmware yet). Details & open questions: [BACKEND_STACK_AND_RPC_SDUI_GUIDE.md](BACKEND_STACK_AND_RPC_SDUI_GUIDE.md).
