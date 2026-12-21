# Backend Stack, Luồng Dữ liệu & Điều khiển RPC/SDUI — Hướng dẫn cho đội FE/Android

> **Đối tượng:** thành viên làm Android/FE cần hiểu Backend để code đúng logic.
> **Nguồn đối chiếu:** mã nguồn nhánh `origin/smarthome-backend` (commit `fb47b30`, 21/12/2026), OpenAPI live `https://api.taika.id.vn/v3/api-docs` (38 path), firmware nhánh `origin/feat/firmware-mqtt-wss` (`c534cc6`).
> **Lưu ý Git:** Backend **đã deploy live** nhưng **chưa merge vào `main`** (đội BE chủ động giữ nhánh riêng để tránh conflict). Các tài liệu BE gốc nằm trên nhánh đó: [`RPC_MANIFEST_AND_SDUI_SPEC.md`](https://github.com/phamhungcrab/IoT/blob/smarthome-backend/docs/RPC_MANIFEST_AND_SDUI_SPEC.md), [`API_SPEC_DEVICE_OTA_UPLOAD.md`](https://github.com/phamhungcrab/IoT/blob/smarthome-backend/docs/API_SPEC_DEVICE_OTA_UPLOAD.md), [`TELEMETRY_WEBSOCKET_API.md`](https://github.com/phamhungcrab/IoT/blob/smarthome-backend/docs/TELEMETRY_WEBSOCKET_API.md), [`schemas/`](https://github.com/phamhungcrab/IoT/tree/smarthome-backend/docs/schemas).

---

## 1. Backend dùng những gì? (giải thích từng mảnh)

| Thành phần | Thư viện / phiên bản | Vai trò — giải thích dễ hiểu |
| :--- | :--- | :--- |
| Ngôn ngữ / framework | **Java 21**, **Spring Boot 4.1.1** (Gradle multi-module `common`, `core`, `pki-cli`) | Khung ứng dụng web. `core` là app chính, `common` chứa lớp dùng chung (ApiResponse, i18n, exception), `pki-cli` là công cụ dòng lệnh sinh chứng chỉ thiết bị. |
| REST API | `spring-boot-starter-web` + **SpringDoc OpenAPI 3.2.1** | Mọi API nằm dưới `/smarthome/api/v1/...`, tài liệu tự sinh ở `/v3/api-docs` và Swagger UI. JSON body **snake_case**, query param **camelCase** (vd `?deviceId=`). |
| Bảo mật | `spring-boot-starter-security` + **jjwt 0.13** | Đăng nhập trả `access_token` (JWT) + `refresh_token` (xoay vòng, phát hiện dùng lại). `@PreAuthorize` kiểm quyền: `ROLE_ADMIN` (quản trị hệ thống), trong mỗi nhà có `ADMIN` (Chủ nhà) và `MEMBER` (Thành viên). |
| CSDL | **PostgreSQL** + `spring-boot-starter-data-jpa` + **Flyway** (`V1`–`V5`) | Lưu user, home, room, device, `device_latest_state` (snapshot telemetry mới nhất), `control_logs` (nhật ký lệnh RPC), `security_alerts`… Flyway tự chạy migration khi khởi động. |
| Nền tảng IoT | **ThingsBoard CE** + `thingsboard-ce-client 4.4.2` | ESP32 không nói chuyện trực tiếp với Spring Boot. Thiết bị kết nối MQTT tới ThingsBoard; Backend dùng REST client của ThingsBoard để tạo thiết bị, đọc attributes/timeseries, **gửi RPC**, quản lý **OTA package**. |
| Hàng đợi sự kiện | **Apache Kafka** (`spring-boot-starter-kafka`) | ThingsBoard Rule Chain đẩy telemetry/lifecycle/alert sang Kafka. Backend có 2 nhóm consumer: `StateSyncKafkaConsumer` (ghi DB) và `RealTimeWsKafkaConsumer` (đẩy WebSocket). |
| Realtime | `spring-boot-starter-websocket` (**STOMP**) | Endpoint `wss://api.taika.id.vn/smarthome/ws`. App gửi JWT trong frame `CONNECT`, subscribe `/topic/homes/{homeId}/telemetry`, `/lifecycle`, `/alerts`, `/topic/homes/{homeId}/devices/{deviceId}/telemetry`. |
| Cache | **Redis** (`spring-boot-starter-data-redis`) | Lưu `nonce` cấp phát thiết bị (180s), cache `rpc-schema` theo thiết bị (`rpc:schema:{deviceId}`), cache attributes. |
| PKI | **BouncyCastle 1.80** | Kiểm tra chứng chỉ X.509 + chữ ký ECDSA khi thêm thiết bị (`provision-challenge` → `register-x509`). |
| Quan sát | Actuator (`/actuator/health`), OpenTelemetry API, logback ECS | Health check & log có `X-Request-Id`, `X-Trace-Id`. |
| Triển khai | **Docker Compose** (`backend/docker/*.yml`: infra, thingsboard, backend-entry, deploy) + **Cloudflare** | Public qua `https://api.taika.id.vn` (TLS 1.3). Cloudflare có thể tự bọc lỗi timeout thành trang HTML — vì vậy BE đổi lỗi RPC timeout sang HTTP **408** thay vì 504 (`cb148a3`). |

```mermaid
flowchart LR
    ESP["ESP32 Node A / Node B"] <-->|"MQTT over WSS<br/>telemetry · attributes · rpc"| TB["ThingsBoard CE"]
    TB -->|"Rule Chain"| K["Kafka topics<br/>tb-telemetry · tb-lifecycle · security-alerts"]
    K --> S1["StateSyncKafkaConsumer<br/>→ PostgreSQL"]
    K --> S2["RealTimeWsKafkaConsumer<br/>→ STOMP broadcast"]
    APP["Android"] -->|"REST /smarthome/api/v1"| API["Spring Boot BFF"]
    API -->|"thingsboard-ce-client"| TB
    API <--> PG[("PostgreSQL")]
    API <--> R[("Redis")]
    S2 -->|"wss /smarthome/ws"| APP
```

---

## 2. Ba luồng quan trọng nhất (FE cần nắm)

### 2.1. Luồng giám sát (thiết bị → app)
1. ESP32 publish telemetry (`temperature_c`, `motion_detected`…) lên ThingsBoard.
2. Rule Chain chuyển sang Kafka `tb-telemetry`.
3. `StateSyncKafkaConsumer` cập nhật `device_latest_state` + `last_seen_at` → đây là dữ liệu mà `GET /devices` trả về trong `latest_telemetry`.
4. `RealTimeWsKafkaConsumer` broadcast STOMP `event_type: TELEMETRY` → app cập nhật ngay, không cần gọi lại REST.
5. Trạng thái `ONLINE/OFFLINE` đến từ `tb-lifecycle` (`CONNECT_EVENT`/`ACTIVITY_EVENT` → ONLINE, `DISCONNECT_EVENT`/`INACTIVITY_EVENT` → OFFLINE).

### 2.2. Luồng thêm thiết bị (PKI X.509)
`POST /homes/{homeId}/devices/provision-challenge` (lấy `nonce`) → ESP32 ký `nonce` bằng khóa ECDSA (qua Serial `PKI_SIGN` hoặc BLE GATT) → `POST /homes/{homeId}/devices/register-x509` → Backend tạo thiết bị trên ThingsBoard và trả `access_token` MQTT.

### 2.3. Luồng điều khiển RPC + SDUI (mới, 21/12)

```mermaid
sequenceDiagram
    autonumber
    participant App as Android
    participant BE as Spring Boot
    participant R as Redis
    participant TB as ThingsBoard
    participant ESP as ESP32

    App->>BE: GET /devices/rpc/support?deviceId=...
    BE->>R: cache rpc:schema:{deviceId}?
    alt cache miss
        BE->>TB: đọc firmware của thiết bị (firmwareId hoặc current_fw_version/title)
        BE->>TB: đọc SERVER_SCOPE của OTA_PACKAGE (rpc_schema, manifest_hash)
        BE->>R: lưu cache
    end
    BE-->>App: {firmware_title, firmware_version, manifest_hash, rpc_schema}
    App->>App: Vẽ giao diện từ rpc_schema.sdui.sections (lọc theo min_role)
    App->>BE: POST /devices/rpc/command {device_id, method, params}
    BE->>BE: kiểm tra visibility/min_role/params_schema
    BE->>TB: two-way RPC (timeout 9s)
    TB->>ESP: v1/devices/me/rpc/request/{id}
    ESP-->>TB: {"success": true, "lamp_on": true, ...}
    TB-->>BE: kết quả
    BE->>BE: ghi control_logs (APPLIED / REJECTED / TIMEOUT / ERROR)
    BE-->>App: 200 {status, response_payload, latency_ms} | 408 timeout | 502 upstream
```

**SDUI (Server-Driven UI) là gì?** Thay vì app hard-code “Node A có công tắc đèn, quạt…”, file `rpc-manifest.json` (đi kèm từng bản firmware, lưu trên ThingsBoard OTA package) mô tả cả **lệnh RPC hợp lệ** lẫn **giao diện tối thiểu**. App chỉ cần biết 6 loại component:

| `type` | App vẽ thành | Lệnh gửi đi |
| :--- | :--- | :--- |
| `display` | Dòng hiển thị giá trị (`binding` → `fallback_binding` → `null_text`, **không ép null thành 0**) | — |
| `switch` | Công tắc | `{ [param_key]: true/false }` |
| `select` | Nhóm chip chọn 1 | `{ [param_key]: option.value }` |
| `slider` | Thanh trượt + chip `presets` | `{ [param_key]: số }` (integer gửi số nguyên) |
| `button` | Nút (có hộp xác nhận nếu có `confirm_message`) | `{}` |
| `form` | Nhóm ô nhập số + nút lưu | `{ field.param_key: số, ... }` |

`binding` có dạng `telemetry.<key>`, `attributes.client.<key>`, `attributes.shared.<key>`.

---

## 3. Android đã tích hợp thế nào (main)

| Lớp | File | Việc làm |
| :--- | :--- | :--- |
| DTO | [RpcDtos.kt](../android/app/src/main/java/vn/edu/hust/smarthome/data/remote/dto/RpcDtos.kt) | `rpc_schema` giữ dạng `JsonElement` vì BE có thể trả object hoặc chuỗi JSON. |
| API | [SmartHomeDeviceApi.kt](../android/app/src/main/java/vn/edu/hust/smarthome/data/remote/api/SmartHomeDeviceApi.kt) | `GET devices/rpc/support`, `POST devices/rpc/command`. |
| Mapper | [RpcManifestMapper.kt](../android/app/src/main/java/vn/edu/hust/smarthome/data/remote/mapper/RpcManifestMapper.kt) | Parse manifest → domain; ép kiểu tham số theo `params_schema` (integer luôn gửi số nguyên vì BE từ chối `45.0`). |
| Domain | [RpcSduiModels.kt](../android/app/src/main/java/vn/edu/hust/smarthome/domain/model/RpcSduiModels.kt) | Lọc section theo `min_role`, ẩn method `internal`, kiểm tra tham số phía client (enum, min/max, `cross_field_rules` với cả `lt` lẫn `<`). |
| ViewModel | [DeviceDetailViewModel.kt](../android/app/src/main/java/vn/edu/hust/smarthome/ui/screens/devicedetail/DeviceDetailViewModel.kt) | `loadRpcSupport()`, `sendSduiCommand()`; không cập nhật lạc quan — chỉ áp `response_payload` thiết bị báo về rồi tiếp tục nghe WebSocket. |
| UI | [SduiDeviceControlCard.kt](../android/app/src/main/java/vn/edu/hust/smarthome/ui/components/SduiDeviceControlCard.kt) | Vẽ 6 loại component; thiết bị chưa có manifest → giữ thẻ preview cũ kèm lý do + nút “Tải lại cấu hình điều khiển”. |

---

## 4. Hiện trạng live (kiểm tra 21/12/2026 17:16)

| Thiết bị | `GET /devices/rpc/support` | Ghi chú |
| :--- | :--- | :--- |
| `Node A Moi Truong` (`ENV_NODE_V1`) | **404** `Không tìm thấy rpc_schema` | Chưa upload OTA package + manifest cho firmware đang chạy. |
| `Node B An Ninh` (`SEC_NODE_V1`) | **404** `Không tìm thấy rpc_schema` | Như trên. |
| `TEST` (`model_code: TEST`, OFFLINE) | **200** (manifest mẫu `Test firmware ota 1.0.0`) | Thiết bị test của BE; manifest có `setFanSpeed`, `calibrateSensors` — **firmware thật không có các method này**. |

---

## 5. Lỗi / điểm lệch phát hiện khi đối chiếu (cần BE/FW xác nhận)

1. **`cross_field_rules` không bao giờ được BE kiểm tra:** JSON Schema & manifest mẫu dùng `"op": "lt" | "lte" | "gt" | "gte" | "eq" | "neq"`, nhưng `RpcCommandValidator.validateCrossFieldRules` chỉ so `"<"`, `"<="`… và rơi vào `default -> true`. Hệ quả: gửi `light_on_lux >= light_off_lux` vẫn lọt xuống thiết bị (firmware có thể từ chối). Android đã tự kiểm tra cả hai kiểu.
2. **`firmware_title` lệch giữa manifest mẫu và firmware:** manifest mẫu `smarthome-env-node` / `smarthome-sec-node`, nhưng firmware báo `current_fw_title = smarthome-node-a` / `smarthome-node-b` (`node_profile.h`). Node A đang chạy `1.2.0`, Node B `1.0.0`, manifest mẫu đều `1.0.0`. Nếu BE so khớp OTA package theo `title + version` thì sẽ không tìm thấy schema.
3. **`client_attributes` trong bảng `devices` luôn rỗng `{}`** (cả `GET /devices`) nên `resolveRpcSupport` phải gọi ThingsBoard lấy `current_fw_version` mỗi lần cache miss.
4. **`device_type: "TEST"`** là giá trị mới (ngoài `ENVIRONMENT | SECURITY | OTHER`) — Android hiển thị là thiết bị khác/không xác định.
5. **Quyền an ninh:** manifest mẫu để `setSecurityMode`, `silenceAlarm`, `setServoAngle` là `min_role: MEMBER` (thành viên được đổi HOME/AWAY, mở cửa servo), trong khi tài liệu use case cũ ghi “chỉ Chủ nhà điều khiển an ninh”. Android hiện **tuân theo manifest** (server-driven) — cần nhóm chốt.
6. **API RPC trả HTTP 200 khi lỗi:** live `GET /devices/rpc/support` (thiếu schema) và `POST /devices/rpc/command` (timeout) đều trả **HTTP 200** với body `{"success": false, "code": 404|408, ...}` thay vì status thật. Android đã xử lý bằng cách đọc `code` trong envelope, nhưng client khác (web, curl, monitoring) sẽ hiểu sai là thành công.
7. **Nếu BE chuyển sang trả HTTP 408 thật:** OkHttp (và nhiều HTTP client) **tự gửi lại request 1 lần** khi gặp 408 → lệnh RPC bị chạy **2 lần**. Android đã chặn bằng `NoReplayOnRequestTimeoutInterceptor`; khuyến nghị BE dùng `504`/`503` kèm `Retry-After`, hoặc trả `200` với `status: "TIMEOUT"` trong `data`.
8. **Node B đã tự OTA lên `1.1.0`** (`current_fw_title: smarthome-node-b`, `fw_state: UPDATED`, `fw_error: stream_timeout` trong telemetry 21/12 17:35) — cần upload `rpc-manifest` khớp đúng `smarthome-node-b` + `1.1.0` thì app mới hiện điều khiển.

---

## 6. Kết quả test thật (OPPO CPH2109, Android 12, 21/12/2026)

- Thiết bị `TEST`: thẻ **Điều khiển thiết bị** vẽ đủ 6 loại component từ manifest live (`display`, `select`, `switch`, `slider` + chip preset, `button` + hộp xác nhận, `form` 4 ô ngưỡng), section `Cấu hình nâng cao` (`min_role: ADMIN`) hiện với tài khoản `admin`.
- Bấm **Hiệu chuẩn cảm biến** → Xác nhận → `POST /devices/rpc/command` mất **10,3 s** → BE trả `code 408` → app hiện thông báo *“Lệnh RPC 'calibrateSensors' hết thời gian chờ phản hồi từ thiết bị …”*, không crash, không gửi lặp.
- `Node A Moi Truong`: `rpc/support` → 404 → app giữ preview khóa + dòng *“Máy chủ chưa có cấu hình điều khiển (rpc-manifest) cho phiên bản firmware của thiết bị này.”* + nút **Tải lại cấu hình điều khiển**.
- Logcat: 0 crash, 0 lộ mật khẩu.
