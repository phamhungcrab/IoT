# Đặc Tả API Hệ Thống Nhà Thông Minh IoT (SmartHome Backend API)

> **Chuẩn tài liệu:** Báo cáo kỹ thuật & OpenAPI 3.0.3
> **Dự án:** Hệ thống Nhà thông minh IoT — Nhóm 9 (HUST)
> **Phiên bản API:** `v1`
> **Base Path:** `/smarthome/api/v1`
> **Cập nhật lần cuối:** 2026-12-21

---

## 1. Thông tin chung & Quy chuẩn OpenAPI 3.0

### 1.1. Thông tin OpenAPI (`info` & `servers`)

Cấu hình sinh từ `OpenApiConfig.java` (Springdoc OpenAPI / Swagger UI):

```yaml
openapi: 3.0.3
info:
  title: SmartHome IoT Backend API
  version: v1
  description: REST API Backend hệ thống nhà thông minh IoT Nhóm 9 (Prefix: /smarthome/api/v1)
servers:
  - url: http://localhost:8090
    description: Môi trường phát triển cục bộ (cổng cấu hình qua biến môi trường SERVER_PORT)
components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT
```

| Tài nguyên | Đường dẫn | Ghi chú |
| :--- | :--- | :--- |
| Swagger UI | `GET /swagger-ui.html` | Giao diện tương tác thử nghiệm API (Public) |
| Swagger UI Assets | `GET /swagger-ui/**` | Tài nguyên tĩnh Swagger UI (Public) |
| OpenAPI 3.0 JSON | `GET /v3/api-docs` | Đặc tả JSON tự động sinh từ controller/DTO (Public) |
| Health Check | `GET /actuator/health` | Kiểm tra tình trạng dịch vụ (Public) |
| App Info | `GET /actuator/info` | Thông tin ứng dụng (Public) |
| Metrics | `GET /actuator/metrics` | Chỉ số vận hành Spring Boot Actuator (Yêu cầu xác thực) |

### 1.2. Quy ước định dạng dữ liệu & Serialization

- **JSON Naming Strategy:** `SNAKE_CASE` (`spring.jackson.property-naming-strategy: SNAKE_CASE`). Toàn bộ tên trường trong JSON Request Body và Response Body đều sử dụng `snake_case`, bao gồm cả các Java `record` không gắn `@JsonProperty` tường minh (ví dụ trong module Device RPC: `device_id`, `control_log_id`, `request_params`, `response_payload`, `latency_ms`, `executed_at`, `ota_package_id`, `device_profile_id`, `firmware_title`, `firmware_version`, `manifest_hash`, `rpc_schema`, `deleted_keys`, `deleted_at`, `release_notes`, `updated_at`).
- **Quy ước tên Query Parameters, Form Fields & Multipart Parts:**
  - **Thống nhất toàn bộ sang `snake_case`** trên tất cả 9 controller (được kiểm định tự động bằng `RequestParamSnakeCaseContractTest`). Ví dụ: `system_role`, `is_active`, `admin_user_id`, `home_id`, `invite_code`, `room_id`, `device_type`, `connection_status`, `device_id`, `start_ts`, `end_ts`, `interval_ms`, `ota_package_id`, `release_notes`, `model_code`, `firmware_title`, `firmware_version`.
  - **Multipart parts & form fields** sử dụng **`snake_case`**:
    - `POST /smarthome/api/v1/homes/{homeId}/devices/register-x509`: `device_name`, `room_id`, `nonce`, `device_cert`, `intermediate_cert`, `signature`.
    - `POST /smarthome/api/v1/devices/ota`: `firmware_file`, `rpc_manifest`.
    - `PUT /smarthome/api/v1/devices/rpc/manifest`: `rpc_manifest`.
- **Thời gian & Múi giờ:**
  - Múi giờ ứng dụng & cơ sở dữ liệu (`spring.jackson.time-zone`, `hibernate.jdbc.time_zone`): `Asia/Ho_Chi_Minh` (UTC+7).
  - Mọi trường thời gian kiểu `Instant` được serialize/parse theo chuẩn **UTC ISO-8601**, ví dụ: `2026-12-20T00:05:12Z`.
- **Định dạng dữ liệu đặc biệt:**
  - `deviceId`: UUID string (v4 hoặc chuỗi định danh do backend cấp khi provision).
  - `homeId`, `roomId`, `userId`, `requestId`, `controlLogId`: `integer` (`int64`).
  - `otaPackageId`, `deviceProfileId`, `tbDeviceId`: UUID string từ ThingsBoard CE.
  - Giới hạn kích thước multipart chung (`application.yml`): `max-file-size: 10MB`, `max-request-size: 20MB` (mỗi API upload có thể áp giới hạn nghiệp vụ chặt hơn, xem chi tiết từng module).

### 1.3. Quy ước phân trang (`Pageable` & `PageResponse<T>`)

Các API trả danh sách có phân trang sử dụng Spring Data `Pageable` với các query parameters chuẩn:

| Query Param | Kiểu | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang bắt đầu từ `0` |
| `size` | `integer` (`int32`) | Không | `20` | Số phần tử tối đa mỗi trang |
| `sort` | `string` | Không | Tùy endpoint | Cú pháp `field,asc` hoặc `field,desc` (có thể lặp nhiều lần) |

Dữ liệu trả về được bọc trong `ApiResponse<PageResponse<T>>` (chi tiết schema xem mục 6.1).

---

## 2. Cơ chế xác thực & Phân quyền

### 2.1. Xác thực JWT (`bearerAuth`)

Hệ thống sử dụng cơ chế Stateless JWT (`SessionCreationPolicy.STATELESS`), vô hiệu hóa CSRF/CORS ở filter chain (CORS được cấu hình qua `CorsConfigurationSource` từ `CORS_ALLOWED_ORIGINS` với các method `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`).

- Client gửi `Authorization: Bearer <access_token>` trên mọi endpoint được bảo vệ.
- `access_token` có thời hạn cấu hình qua `JWT_ACCESS_EXPIRY_MS`, `refresh_token` qua `JWT_REFRESH_EXPIRY_MS`.
- Hỗ trợ cơ chế **Refresh Token Rotation** tại `POST /smarthome/api/v1/auth/refresh`.
- WebSocket STOMP **không** gửi token trên query string URL; token phải đặt trong STOMP `CONNECT` frame header `Authorization: Bearer <access_token>`.

### 2.2. Danh sách Endpoints công khai (Public — `permitAll()`)

| Method | Path | Ghi chú |
| :--- | :--- | :--- |
| `POST` | `/smarthome/api/v1/auth/register` | Đăng ký tài khoản mới |
| `POST` | `/smarthome/api/v1/auth/login` | Đăng nhập lấy cặp token |
| `POST` | `/smarthome/api/v1/auth/refresh` | Làm mới Access Token bằng Refresh Token |
| `GET` | `/actuator/health`, `/actuator/info` | Giám sát dịch vụ |
| `GET` | `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**` | Tài liệu OpenAPI / Swagger |
| `GET` (WS) | `/smarthome/ws`, `/smarthome/ws/**`, `/smarthome/ws-sockjs`, `/smarthome/ws-sockjs/**` | Handshake HTTP mở; xác thực JWT trong STOMP `CONNECT` frame |

Tất cả các đường dẫn còn lại đều bắt buộc xác thực JWT (`anyRequest().authenticated()`).

### 2.3. Ma trận phân quyền RBAC 2 tầng

| Vai trò | Phạm vi | Mô tả quyền hạn |
| :--- | :--- | :--- |
| `ROLE_ADMIN` (`SystemRole`) | Toàn hệ thống | Quản trị người dùng, tạo/xóa nhà, truy cập & quản lý mọi nhà/phòng/thiết bị, phát hành/cập nhật/xóa OTA & RPC Manifest, thu hồi/gỡ thu hồi chứng chỉ X.509 (CRL). Không thể tự tham gia nhà như cư dân hoặc tự xóa/hạ quyền chính mình. |
| `ROLE_USER` (`SystemRole`) | Cư dân / Người dùng cuối | Quản lý hồ sơ cá nhân, tra cứu nhà/người dùng, gửi & hủy yêu cầu tham gia nhà, rời nhà. Quyền chi tiết trong từng nhà phụ thuộc `HomeRole`. |
| `ADMIN` (`HomeRole`) | Trong 1 ngôi nhà | Toàn quyền quản lý ngôi nhà đó (`PATCH` trừ `admin_user_id`, tạo mới `invite_code`, quản lý thành viên, duyệt/từ chối join request, CRUD phòng, provision/sửa/rotate token/unbind thiết bị, gọi mọi RPC công khai kể cả `min_role: ADMIN`). |
| `MEMBER` (`HomeRole`) | Trong 1 ngôi nhà | Xem chi tiết nhà, danh sách thành viên, phòng, thiết bị, telemetry/attributes, gửi lệnh RPC công khai có `min_role: MEMBER`, đăng ký nhận luồng WebSocket real-time của nhà, tự rời khỏi nhà. |

---

## 3. Quy chuẩn HTTP Headers

### 3.1. Request Headers

| Header | Bắt buộc | Giá trị ví dụ | Mô tả |
| :--- | :---: | :--- | :--- |
| `Authorization` | Có* | `Bearer eyJhbGciOi...` | JWT Access Token. Bắt buộc với mọi endpoint trừ nhóm Public. |
| `Content-Type` | Có** | `application/json` | Kiểu dữ liệu body: `application/json`, `multipart/form-data`, hoặc `application/x-www-form-urlencoded` (tùy API). |
| `Accept` | Không | `application/json` | Khuyến nghị gửi `application/json`. |
| `X-Language` | Không | `vi` hoặc `en` | Ngôn ngữ phản hồi ưu tiên (độ ưu tiên #2 sau query `?lang=`). |
| `Accept-Language` | Không | `vi-VN,vi;q=0.9,en;q=0.8` | Ngôn ngữ trình duyệt/thiết bị (độ ưu tiên #5). |
| `X-Timezone` | Không | `Asia/Ho_Chi_Minh` | Múi giờ gợi ý chọn ngôn ngữ (`Asia/Ho_Chi_Minh`, `Asia/Saigon`, `Asia/Hanoi` → `vi`; khác → `en`). |
| `CF-IPCountry` / `X-Country-Code` / `CloudFront-Viewer-Country` / `X-Vercel-IP-Country` | Không | `VN` | Mã quốc gia 2 ký tự (bỏ qua `XX`, `T1`, `UNKNOWN`). `VN` → `vi`, khác → `en`. |
| `X-Request-Id` | Không | `8f14e45f-eaab-4c32-b9a1-7e5c3e1a2b3c` | Định danh request do client sinh (nếu không có, server tự tạo UUID). |
| `X-Trace-Id` | Không | `4bf92f3577b34da6a3ce929d0e0e4736` | Trace ID phân tán (nếu không có và chưa có OTel trace, server tự sinh hex 32 ký tự). |

*\* Trừ các endpoint Public nêu tại mục 2.2.*
*\*\* Áp dụng cho request có body (`POST`, `PUT`, `PATCH`).*

**Thứ tự ưu tiên xác định ngôn ngữ i18n (`LocaleSupport.resolveLocale`):**
1. Query parameter `?lang=vi|en`
2. Header `X-Language`
3. Country headers (`CF-IPCountry` → `X-Country-Code` → `CloudFront-Viewer-Country` → `X-Vercel-IP-Country`)
4. Header `X-Timezone`
5. Header `Accept-Language`
6. Mặc định hệ thống: `vi` (hoặc biến môi trường `APP_DEFAULT_LOCALE`).

### 3.2. Response Headers

| Header | Luôn có | Giá trị ví dụ | Mô tả |
| :--- | :---: | :--- | :--- |
| `Content-Type` | Có | `application/json` | Định dạng JSON UTF-8. |
| `X-Request-Id` | Có | `8f14e45f-eaab-4c32-b9a1-7e5c3e1a2b3c` | Request ID trả ngược từ `ServletEcsLoggingFilter` để đối chiếu log. |
| `X-Trace-Id` | Có | `4bf92f3577b34da6a3ce929d0e0e4736` | Trace ID dùng truy vết lỗi/giám sát phân tán. |

---

## 4. Cấu trúc Envelope phản hồi thống nhất (`ApiResponse<T>`)

Toàn bộ REST API nghiệp vụ trả về JSON theo cấu trúc `ApiResponse<T>` (`@JsonInclude(NON_NULL)`, riêng `data` luôn xuất hiện với `@JsonInclude(ALWAYS)`):

| Trường | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `success` | `boolean` | Có | `true` nếu thành công, `false` nếu xảy ra lỗi |
| `message` | `string` | Không | Thông điệp kết quả đã bản địa hóa (chỉ xuất hiện khi thành công) |
| `code` | `integer` (`int32`) | Có | Mã trạng thái HTTP ngữ nghĩa (`200`, `201`, `400`, `401`, `403`, `404`, `408`, `409`, `415`, `500`, `502`) |
| `data` | `T \| null` | Có | Dữ liệu nghiệp vụ; luôn có mặt trong JSON (`null` khi không có payload hoặc khi lỗi) |
| `error` | `string` | Không | Thông điệp lỗi đã bản địa hóa (chỉ xuất hiện khi `success = false`) |
| `trace_id` | `string` | Không | OpenTelemetry Trace ID (chỉ xuất hiện khi `success = false` và đang có span hợp lệ) |
| `timestamp` | `string` (`date-time`) | Có | Thời điểm phản hồi theo UTC ISO-8601 |

**Ví dụ thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": { "id": 1, "name": "Nhà chính" },
  "timestamp": "2026-12-20T00:05:12Z"
}
```

**Ví dụ tạo mới thành công (`201 Created`):**

```json
{
  "success": true,
  "message": "Tạo phòng thành công",
  "code": 201,
  "data": { "id": 5, "home_id": 1, "name": "Phòng Ngủ" },
  "timestamp": "2026-12-20T00:05:15Z"
}
```

**Ví dụ lỗi (`ApiResponse.code = 400`):**

```json
{
  "success": false,
  "code": 400,
  "data": null,
  "error": "Sai định dạng: email: must be a well-formed email address",
  "trace_id": "4bf92f3577b34da6a3ce929d0e0e4736",
  "timestamp": "2026-12-20T00:05:20Z"
}
```

---

## 5. Bảng mã trạng thái HTTP & Quy chuẩn xử lý lỗi

> [!IMPORTANT]
> **Lưu ý quan trọng về HTTP Wire Status khi lỗi (`GlobalExceptionHandler.buildError`):**
> Hiện tại trong mã nguồn `GlobalExceptionHandler.java`, mọi phản hồi lỗi đều được trả về với **HTTP transport status `200 OK`** (`ResponseEntity.ok().body(ApiResponse.error(message, status))`), còn mã lỗi HTTP ngữ nghĩa nằm trong trường JSON **`code`** (`400`, `401`, `403`, `404`, `408`, `409`, `415`, `500`, `502`). Cả lỗi xác thực/phân quyền ở tầng Spring Security (`RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`) cũng được chuyển qua `HandlerExceptionResolver` nên tuân theo cùng cơ chế này.
>
> Trong các tài liệu chi tiết từng nghiệp vụ bên dưới, bảng mã trạng thái được trình bày theo **chuẩn OpenAPI 3.0 ngữ nghĩa** (`code` trong `ApiResponse`). Client (Web / Android / Firmware) **bắt buộc** kiểm tra cả `response.success` và `response.code`.

| Mã ngữ nghĩa (`code`) | Ý nghĩa | HTTP Wire Status (thực tế) | Exception / Nguồn phát sinh |
| :---: | :--- | :---: | :--- |
| `200` | OK — Thành công | `200 OK` | Các API `GET`, `PUT`, `PATCH`, `DELETE` và một số `POST` thao tác |
| `201` | Created — Tạo mới thành công | `201 Created` | `POST /auth/register`, `POST /users`, `POST /homes`, `POST /homes/join-requests/by-code`, `POST /homes/{homeId}/members`, `POST /homes/{homeId}/join-requests`, `POST /homes/{homeId}/rooms`, `POST /homes/{homeId}/devices/register-x509`, `POST /devices/ota`, `POST /pki/revocations` |
| `400` | Bad Request — Dữ liệu đầu vào / nghiệp vụ không hợp lệ | `200 OK` | `BadRequestException`, `MethodArgumentNotValidException`, `ConstraintViolationException`, `MethodArgumentTypeMismatchException`, `HttpMessageNotReadableException`, `MissingServletRequestParameterException`, `MissingServletRequestPartException`, `MultipartException` |
| `401` | Unauthorized — Chưa xác thực / Token không hợp lệ | `200 OK` | `UnauthorizedException`, `BadCredentialsException`, `DisabledException`, `AuthenticationException` |
| `403` | Forbidden — Không có quyền / Chứng chỉ bị từ chối | `200 OK` | `ForbiddenException`, `AccessDeniedException` (bao gồm lỗi `@PreAuthorize`, chuỗi X.509/PoP/CRL, RPC `internal`) |
| `404` | Not Found — Không tìm thấy tài nguyên | `200 OK` | `ResourceNotFoundException` |
| `408` | Request Timeout — Thiết bị không phản hồi RPC đúng hạn | `200 OK` | `RequestTimeoutException` |
| `409` | Conflict — Trùng lặp / Xung đột dữ liệu | `200 OK` | `DuplicateResourceException` |
| `415` | Unsupported Media Type — Sai `Content-Type` | `200 OK` | `HttpMediaTypeNotSupportedException` |
| `500` | Internal Server Error — Lỗi hệ thống / ThingsBoard API | `200 OK` | `ThingsboardApiException`, `Exception` chưa bắt |
| `502` | Bad Gateway — Lỗi upstream khi gửi RPC qua ThingsBoard | `200 OK` | `BadGatewayException` |

---

## 6. Danh mục Schemas & Enums dùng chung

### 6.1. `PageResponse<T>`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `items` | `array<T>` | Danh sách phần tử của trang hiện tại |
| `page` | `integer` (`int32`) | Chỉ số trang hiện tại (bắt đầu từ `0`) |
| `size` | `integer` (`int32`) | Kích thước trang yêu cầu |
| `total_elements` | `integer` (`int64`) | Tổng số phần tử khớp điều kiện lọc |
| `total_pages` | `integer` (`int32`) | Tổng số trang |
| `has_next` | `boolean` | `true` nếu còn trang kế tiếp |

### 6.2. `UserSummaryResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID người dùng |
| `username` | `string` | Tên đăng nhập |
| `email` | `string` (`email`) | Địa chỉ email |
| `full_name` | `string` | Họ và tên hiển thị |

### 6.3. `HomeMembershipDto`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `home_name` | `string` | Tên ngôi nhà |
| `home_role` | `HomeRole` | Vai trò trong ngôi nhà (`ADMIN` hoặc `MEMBER`) |

### 6.4. Danh mục Enums (`vn.edu.hust.smarthome.entity.enums`)

| Enum | Giá trị hợp lệ | Mô tả / Nơi sử dụng |
| :--- | :--- | :--- |
| `SystemRole` | `ROLE_ADMIN`, `ROLE_USER` | Vai trò toàn hệ thống |
| `HomeRole` | `ADMIN`, `MEMBER` | Vai trò trong phạm vi một ngôi nhà |
| `JoinRequestStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` | Trạng thái yêu cầu xin tham gia nhà |
| `DeviceType` | `ENVIRONMENT`, `SECURITY`, `SWITCH`, `TEST`, `OTHER` | Phân loại thiết bị IoT |
| `ConnectionStatus` | `ONLINE`, `OFFLINE` | Trạng thái kết nối thiết bị |
| `ControlStatus` | `APPLIED`, `REJECTED`, `TIMEOUT`, `ERROR` | Trạng thái thực thi lệnh điều khiển RPC |
| `RevokedCertLevel` | `DEVICE`, `INTERMEDIATE_CA` | Cấp chứng chỉ X.509 bị thu hồi trong CRL |
| `AlertSeverity` | `CRITICAL`, `WARNING`, `INFO` | Mức độ nghiêm trọng của cảnh báo an ninh |
| `AlertType` | `INTRUSION_MOTION`, `ALARM_TRIGGERED`, `DEVICE_OFFLINE` | Loại cảnh báo an ninh |
| `EnvAutomationMode` | `AUTO`, `MANUAL` | Chế độ tự động hóa node môi trường |
| `SecurityMode` | `HOME`, `AWAY` | Chế độ an ninh nhà |

### 6.5. Danh mục dòng thiết bị hỗ trợ (`SmarthomeProperties.Pki.defaultModels()`)

| `model_code` | `device_type` (`DeviceType`) | `tb_profile_type` (ThingsBoard Device Profile) |
| :--- | :--- | :--- |
| `ENV_NODE_V1` | `ENVIRONMENT` | `ENV_NODE_V1` |
| `SEC_NODE_V1` | `SECURITY` | `SEC_NODE_V1` |
| `SMART_SWITCH_1CH` | `SWITCH` | `SMART_SWITCH_1CH` |
| `TEST` | `TEST` | `TEST` |

---

## 7. Tổng mục lục API (58 REST Endpoints + 1 Phụ lục WebSocket STOMP)

### 7.1. Danh sách tài liệu chi tiết theo nhóm nghiệp vụ

| Nhóm | Tag Swagger | Controller / Thành phần | Số lượng | Tài liệu chi tiết |
| :---: | :--- | :--- | :---: | :--- |
| 01 | `Authentication` | `AuthController` | 6 | [01-authentication.md](api/01-authentication.md) |
| 02 | `Users` | `UserController` | 10 | [02-users.md](api/02-users.md) |
| 03 | `Homes` | `HomeController` | 17 | [03-homes.md](api/03-homes.md) |
| 04 | `Rooms` | `RoomController` | 6 | [04-rooms.md](api/04-rooms.md) |
| 05 | `Devices` | `DeviceController` | 9 | [05-devices-and-telemetry.md](api/05-devices-and-telemetry.md) |
| 06 | `Device Provisioning` | `DeviceProvisioningController` | 2 | [06-device-provisioning.md](api/06-device-provisioning.md) |
| 07 | `Device RPC` | `DeviceRpcController` | 4 | [07-device-rpc.md](api/07-device-rpc.md) |
| 08 | `Device OTA` | `DeviceOtaController` | 1 | [08-device-ota.md](api/08-device-ota.md) |
| 09 | `PKI Admin (CRL)` | `PkiAdminController` | 3 | [09-pki-admin.md](api/09-pki-admin.md) |
| 10 | `WebSocket STOMP` *(Phụ lục)* | `WebSocketConfig` / `StompAuthChannelInterceptor` | 5 destinations | [10-websocket-realtime.md](api/10-websocket-realtime.md) |

### 7.2. Bảng tra cứu nhanh toàn bộ 58 REST API

| STT | Method | Endpoint | Tag | Quyền yêu cầu | Thành công | Mô tả ngắn |
| :---: | :---: | :--- | :--- | :--- | :---: | :--- |
| 1 | `POST` | `/smarthome/api/v1/auth/register` | Authentication | Public | `201` | Đăng ký tài khoản mới (`ROLE_USER`) |
| 2 | `POST` | `/smarthome/api/v1/auth/login` | Authentication | Public | `200` | Đăng nhập bằng username hoặc email |
| 3 | `POST` | `/smarthome/api/v1/auth/refresh` | Authentication | Public | `200` | Làm mới Access Token (Rotation) |
| 4 | `POST` | `/smarthome/api/v1/auth/logout` | Authentication | Authenticated | `200` | Đăng xuất và thu hồi Refresh Token |
| 5 | `GET` | `/smarthome/api/v1/auth/me` | Authentication | Authenticated | `200` | Lấy thông tin người dùng hiện tại |
| 6 | `PUT` | `/smarthome/api/v1/auth/change-password` | Authentication | Authenticated | `200` | Đổi mật khẩu tài khoản hiện tại |
| 7 | `GET` | `/smarthome/api/v1/users` | Users | `ROLE_ADMIN` | `200` | Danh sách người dùng có phân trang/lọc |
| 8 | `GET` | `/smarthome/api/v1/users/me` | Users | Authenticated | `200` | Lấy hồ sơ tài khoản hiện tại |
| 9 | `PATCH` | `/smarthome/api/v1/users/me` | Users | Authenticated | `200` | Cập nhật hồ sơ cá nhân |
| 10 | `GET` | `/smarthome/api/v1/users/lookup` | Users | Authenticated | `200` | Tra cứu cư dân `ROLE_USER` đang hoạt động |
| 11 | `GET` | `/smarthome/api/v1/users/me/join-requests` | Users | `ROLE_USER` | `200` | Danh sách yêu cầu tham gia nhà của tôi |
| 12 | `DELETE` | `/smarthome/api/v1/users/me/join-requests/{requestId}` | Users | `ROLE_USER` | `200` | Hủy yêu cầu tham gia nhà đang `PENDING` |
| 13 | `GET` | `/smarthome/api/v1/users/{userId}` | Users | `ROLE_ADMIN` | `200` | Chi tiết người dùng theo ID |
| 14 | `POST` | `/smarthome/api/v1/users` | Users | `ROLE_ADMIN` | `201` | Tạo tài khoản người dùng mới |
| 15 | `PATCH` | `/smarthome/api/v1/users/{userId}` | Users | `ROLE_ADMIN` | `200` | Cập nhật thông tin / quyền / trạng thái user |
| 16 | `DELETE` | `/smarthome/api/v1/users/{userId}` | Users | `ROLE_ADMIN` | `200` | Xóa người dùng |
| 17 | `POST` | `/smarthome/api/v1/homes` | Homes | `ROLE_ADMIN` | `201` | Tạo ngôi nhà mới & gán Home ADMIN |
| 18 | `GET` | `/smarthome/api/v1/homes` | Homes | Authenticated | `200` | Danh sách ngôi nhà (lọc theo quyền) |
| 19 | `GET` | `/smarthome/api/v1/homes/lookup` | Homes | Authenticated | `200` | Tra cứu nhà theo `home_id` hoặc `invite_code` |
| 20 | `POST` | `/smarthome/api/v1/homes/join-requests/by-code` | Homes | `ROLE_USER` | `201` | Gửi yêu cầu tham gia bằng mã mời |
| 21 | `GET` | `/smarthome/api/v1/homes/{homeId}` | Homes | `ROLE_ADMIN` / Home Member | `200` | Chi tiết ngôi nhà |
| 22 | `PATCH` | `/smarthome/api/v1/homes/{homeId}` | Homes | `ROLE_ADMIN` / Home ADMIN* | `200` | Cập nhật thông tin ngôi nhà |
| 23 | `DELETE` | `/smarthome/api/v1/homes/{homeId}` | Homes | `ROLE_ADMIN` | `200` | Xóa ngôi nhà |
| 24 | `POST` | `/smarthome/api/v1/homes/{homeId}/regenerate-invite-code` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Tạo mới mã mời vào nhà |
| 25 | `GET` | `/smarthome/api/v1/homes/{homeId}/members` | Homes | `ROLE_ADMIN` / Home Member | `200` | Danh sách thành viên trong nhà |
| 26 | `POST` | `/smarthome/api/v1/homes/{homeId}/members` | Homes | `ROLE_ADMIN` / Home ADMIN | `201` | Thêm thành viên trực tiếp vào nhà |
| 27 | `PATCH` | `/smarthome/api/v1/homes/{homeId}/members/{userId}` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Thay đổi vai trò thành viên (`ADMIN`/`MEMBER`) |
| 28 | `DELETE` | `/smarthome/api/v1/homes/{homeId}/members/{userId}` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Xóa thành viên khỏi nhà |
| 29 | `POST` | `/smarthome/api/v1/homes/{homeId}/leave` | Homes | `ROLE_USER` & Home Member | `200` | Thành viên tự rời khỏi nhà |
| 30 | `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests` | Homes | `ROLE_USER` | `201` | Gửi yêu cầu tham gia nhà theo `homeId` |
| 31 | `GET` | `/smarthome/api/v1/homes/{homeId}/join-requests` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Danh sách yêu cầu xin tham gia nhà |
| 32 | `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/approve` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Chấp nhận yêu cầu tham gia nhà |
| 33 | `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/reject` | Homes | `ROLE_ADMIN` / Home ADMIN | `200` | Từ chối yêu cầu tham gia nhà |
| 34 | `GET` | `/smarthome/api/v1/homes/{homeId}/rooms` | Rooms | `ROLE_ADMIN` / Home Member | `200` | Danh sách phòng trong nhà |
| 35 | `GET` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | Rooms | `ROLE_ADMIN` / Home Member | `200` | Chi tiết phòng theo ID |
| 36 | `POST` | `/smarthome/api/v1/homes/{homeId}/rooms` | Rooms | `ROLE_ADMIN` / Home ADMIN | `201` | Tạo phòng mới trong nhà |
| 37 | `PUT` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | Rooms | `ROLE_ADMIN` / Home ADMIN | `200` | Cập nhật toàn phần phòng |
| 38 | `PATCH` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | Rooms | `ROLE_ADMIN` / Home ADMIN | `200` | Cập nhật từng phần phòng |
| 39 | `DELETE` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | Rooms | `ROLE_ADMIN` / Home ADMIN | `200` | Xóa phòng và gỡ gán thiết bị |
| 40 | `GET` | `/smarthome/api/v1/devices` | Devices | `ROLE_ADMIN` / `ROLE_USER`* | `200` | Danh sách thiết bị có phân trang/lọc |
| 41 | `GET` | `/smarthome/api/v1/devices/{deviceId}` | Devices | `ROLE_ADMIN` / Device Access | `200` | Chi tiết thiết bị theo ID |
| 42 | `PUT` | `/smarthome/api/v1/devices/{deviceId}` | Devices | `ROLE_ADMIN` / Device Manage | `200` | Cập nhật toàn phần tên & phòng thiết bị |
| 43 | `PATCH` | `/smarthome/api/v1/devices/{deviceId}` | Devices | `ROLE_ADMIN` / Device Manage | `200` | Cập nhật từng phần tên/phòng thiết bị |
| 44 | `POST` | `/smarthome/api/v1/devices/{deviceId}/rotate-token` | Devices | `ROLE_ADMIN` / Device Manage | `200` | Xoay vòng ThingsBoard `ACCESS_TOKEN` |
| 45 | `GET` | `/smarthome/api/v1/devices/{deviceId}/telemetry/history` | Devices | `ROLE_ADMIN` / Device Access | `200` | Lấy lịch sử telemetry từ ThingsBoard |
| 46 | `GET` | `/smarthome/api/v1/devices/{deviceId}/telemetry/latest` | Devices | `ROLE_ADMIN` / Device Access | `200` | Lấy telemetry mới nhất |
| 47 | `GET` | `/smarthome/api/v1/devices/{deviceId}/attributes` | Devices | `ROLE_ADMIN` / Device Access | `200` | Lấy attributes thiết bị từ ThingsBoard |
| 48 | `DELETE` | `/smarthome/api/v1/devices/{deviceId}` | Devices | `ROLE_ADMIN` / Device Manage | `200` | Unbind thiết bị & thu hồi token ThingsBoard |
| 49 | `POST` | `/smarthome/api/v1/homes/{homeId}/devices/provision-challenge` | Device Provisioning | `ROLE_ADMIN` / Home ADMIN | `200` | Xin nonce thử thách ký Proof-of-Possession |
| 50 | `POST` | `/smarthome/api/v1/homes/{homeId}/devices/register-x509` | Device Provisioning | `ROLE_ADMIN` / Home ADMIN | `201` | Xác thực X.509 2 tầng & cấp token (JSON/Form) |
| 51 | `GET` | `/smarthome/api/v1/devices/rpc/support` | Device RPC | `ROLE_ADMIN` / Device Access | `200` | Lấy danh sách RPC & cấu hình SDUI |
| 52 | `POST` | `/smarthome/api/v1/devices/rpc/command` | Device RPC | `ROLE_ADMIN` / Device Access* | `200` | Gửi lệnh điều khiển RPC tới thiết bị |
| 53 | `PUT` | `/smarthome/api/v1/devices/rpc/manifest` | Device RPC | `ROLE_ADMIN` | `200` | Cập nhật `rpc-manifest.json` cho gói OTA |
| 54 | `DELETE` | `/smarthome/api/v1/devices/rpc/manifest` | Device RPC | `ROLE_ADMIN` | `200` | Xóa `rpc-manifest` gắn trên gói OTA |
| 55 | `POST` | `/smarthome/api/v1/devices/ota` | Device OTA | `ROLE_ADMIN` | `201` | Upload firmware OTA kèm `rpc-manifest.json` |
| 56 | `GET` | `/smarthome/api/v1/pki/revocations` | PKI Admin (CRL) | `ROLE_ADMIN` | `200` | Danh sách chứng chỉ X.509 bị thu hồi |
| 57 | `POST` | `/smarthome/api/v1/pki/revocations` | PKI Admin (CRL) | `ROLE_ADMIN` | `201` | Thu hồi chứng chỉ thiết bị / Intermediate CA |
| 58 | `DELETE` | `/smarthome/api/v1/pki/revocations/{certSerialNumber}` | PKI Admin (CRL) | `ROLE_ADMIN` | `200` | Gỡ chứng chỉ khỏi danh sách thu hồi (CRL) |

*\* Ghi chú ràng buộc bổ sung xem tại tài liệu chi tiết từng nhóm nghiệp vụ.*

### 7.3. Tài liệu liên quan khác trong thư mục `docs/`

- [DATABASE_DESIGN.md](DATABASE_DESIGN.md) — Thiết kế cơ sở dữ liệu PostgreSQL
- [USE_CASES.md](USE_CASES.md) — Đặc tả Use Cases
- [PKI_AND_BLE_PROVISIONING_GUIDE.md](PKI_AND_BLE_PROVISIONING_GUIDE.md) — Hướng dẫn PKI X.509 & BLE Provisioning
- [RPC_MANIFEST_AND_SDUI_SPEC.md](RPC_MANIFEST_AND_SDUI_SPEC.md) — Đặc tả `rpc-manifest.json` và SDUI
- [schemas/rpc-manifest.schema.json](schemas/rpc-manifest.schema.json) — JSON Schema kiểm định manifest
- [TIMEZONE_UTC7_SYNC_GUIDE.md](TIMEZONE_UTC7_SYNC_GUIDE.md) — Quy chuẩn đồng bộ múi giờ UTC+7
- [thingsboard/smarthome-kafka-rule-chain.md](thingsboard/smarthome-kafka-rule-chain.md) — Cấu hình Rule Chain ThingsBoard → Kafka
