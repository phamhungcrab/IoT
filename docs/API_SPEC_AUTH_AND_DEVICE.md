# Đặc tả API: Xác thực (Auth) & Quản lý Thiết bị (Device CRUD)

> **Prefix chuẩn:** `/smarthome/api/v1`  
> **Base URL (Local):** `http://api.taika.id.vn/smarthome/api/v1`  
> **Swagger UI:** `/swagger-ui.html` (OpenAPI JSON: `/v3/api-docs`)

---

## 1. Quy ước Chung

> **Quy ước JSON:** Toàn bộ thuộc tính JSON trong Request Body và Response Body đều sử dụng chuẩn **`snake_case`** (ví dụ: `access_token`, `full_name`, `home_id`, `tb_device_id`, `trace_id`, `total_elements`). Các URL Query Parameters của endpoint `GET /devices` (`homeId`, `roomId`, `deviceType`, `connectionStatus`) giữ nguyên theo chữ ký query hiện tại.

### 1.1. Headers Chuẩn

| Header            | Bắt buộc                  | Giá trị / Mô tả                                                     |
| :---------------- | :------------------------ | :------------------------------------------------------------------ |
| `Content-Type`    | Với `POST`/`PUT`/`PATCH`  | `application/json`                                                  |
| `Authorization`   | Với endpoint cần xác thực | `Bearer <accessToken>`                                              |
| `Accept-Language` | Tùy chọn (mặc định `vi`)  | `vi` hoặc `en` (Backend trả thông báo lỗi/thành công theo ngôn ngữ) |
| `X-Request-Id`    | Tùy chọn                  | Chuỗi UUID/ID theo dõi request trong log tập trung                  |

### 1.2. Định dạng Response Chuẩn (`ApiResponse<T>`)

Mọi API đều trả về lớp vỏ `ApiResponse<T>` thống nhất:

**Thành công (`200 OK` / `201 Created`):**

```json
{
  "success": true,
  "message": "Đăng nhập thành công",
  "code": 200,
  "data": {},
  "timestamp": "2026-12-13T13:15:00.123Z"
}
```

**Lỗi (`4xx` / `5xx`):**

```json
{
  "success": false,
  "code": 403,
  "data": null,
  "error": "Bạn không có quyền truy cập vào tài nguyên này",
  "trace_id": "0123456789abcdef0123456789abcdef",
  "timestamp": "2026-12-13T13:15:00.123Z"
}
```

### 1.3. Định dạng Phân trang (`PageResponse<T>`)

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "total_elements": 2,
  "total_pages": 1,
  "has_next": false
}
```

### 1.4. Bảng Mã Lỗi HTTP

| HTTP Code | Ý nghĩa               | Trường hợp phát sinh                                                                                   |
| :-------: | :-------------------- | :----------------------------------------------------------------------------------------------------- |
|   `200`   | OK                    | Truy vấn, cập nhật, xóa, đăng nhập, refresh, logout thành công                                         |
|   `201`   | Created               | Đăng ký tài khoản hoặc tạo mới thiết bị thành công                                                     |
|   `400`   | Bad Request           | Sai định dạng JSON, lỗi validation DTO, `room_id` không thuộc `home_id`, sai mật khẩu cũ               |
|   `401`   | Unauthorized          | Thiếu/hết hạn/sai JWT, sai tài khoản/mật khẩu, refresh token không hợp lệ hoặc đã bị thu hồi           |
|   `403`   | Forbidden             | Đã đăng nhập nhưng không đủ quyền (`MEMBER` gọi API quản trị, truy cập nhà/thiết bị không thuộc quyền) |
|   `404`   | Not Found             | Không tìm thấy `home`, `room`, `device` hoặc `user`                                                    |
|   `409`   | Conflict              | Trùng `username`, `email`, `device.id`, `tb_device_id` hoặc `tb_device_name`                           |
|   `500`   | Internal Server Error | Lỗi hệ thống không mong muốn                                                                           |

---

## 2. Auth API (`/smarthome/api/v1/auth`)

### 2.1. Luồng Xác thực & Refresh Token Rotation

```mermaid
sequenceDiagram
    participant App as Android App
    participant Auth as AuthController (/smarthome/api/v1/auth)
    participant DB as PostgreSQL (users, refresh_tokens)

    App->>Auth: POST /login (username_or_email, password)
    Auth->>DB: Kiểm tra user + BCrypt + tải home_members
    Auth->>DB: Lưu SHA-256(refresh_token), expires_at
    Auth-->>App: 200 OK (access_token, refresh_token, user, homes)

    Note over App,Auth: Access Token hết hạn (HTTP 401)
    App->>Auth: POST /refresh (refresh_token)
    Auth->>DB: Tra cứu theo SHA-256(refresh_token)
    alt Token đã revoked (Reuse Attack)
        Auth->>DB: revokeAllByUserId(userId)
        Auth-->>App: 401 Unauthorized
    else Token hợp lệ & còn hạn
        Auth->>DB: Đánh dấu token cũ revoked=true + Lưu hash token mới
        Auth-->>App: 200 OK (access_token mới, refresh_token mới)
    end
```

### 2.2. Danh sách Auth Endpoints

| Method | Endpoint                                 | Auth       | Mô tả                                                  |
| :----- | :--------------------------------------- | :--------- | :----------------------------------------------------- |
| `POST` | `/smarthome/api/v1/auth/register`        | Public     | Đăng ký tài khoản mới (`ROLE_USER`)                    |
| `POST` | `/smarthome/api/v1/auth/login`           | Public     | Đăng nhập bằng `username` hoặc `email`                 |
| `POST` | `/smarthome/api/v1/auth/refresh`         | Public     | Làm mới Access Token (Refresh Token Rotation)          |
| `POST` | `/smarthome/api/v1/auth/logout`          | Bearer JWT | Thu hồi Refresh Token hiện tại hoặc toàn bộ phiên      |
| `GET`  | `/smarthome/api/v1/auth/me`              | Bearer JWT | Lấy thông tin tài khoản và danh sách nhà đang tham gia |
| `PUT`  | `/smarthome/api/v1/auth/change-password` | Bearer JWT | Đổi mật khẩu và thu hồi toàn bộ Refresh Token cũ       |

---

#### 2.2.1. `POST /smarthome/api/v1/auth/register`

- **Auth:** Public
- **Request Body:**

| Trường      | Kiểu     | Bắt buộc | Quy tắc Validation                                     |
| :---------- | :------- | :------: | :----------------------------------------------------- |
| `username`  | `string` |    Có    | 3–50 ký tự, chỉ gồm `a-z`, `A-Z`, `0-9`, `.`, `_`, `-` |
| `email`     | `string` |    Có    | Định dạng email hợp lệ, tối đa 120 ký tự               |
| `password`  | `string` |    Có    | 8–100 ký tự                                            |
| `full_name` | `string` |    Có    | Không rỗng, tối đa 120 ký tự                           |

- **Request Example:**

```json
{
  "username": "nguyenvana",
  "email": "vana@smarthome.local",
  "password": "Password@123",
  "full_name": "Nguyễn Văn A"
}
```

- **Response (`201 Created`):**

```json
{
  "success": true,
  "message": "Đăng ký tài khoản thành công",
  "code": 201,
  "data": {
    "token_type": "Bearer",
    "access_token": "eyJhbGciOiJIUzI1NiJ9...",
    "refresh_token": "k9vX2...Base64URL...",
    "expires_in_seconds": 900,
    "user": {
      "id": 4,
      "username": "nguyenvana",
      "email": "vana@smarthome.local",
      "full_name": "Nguyễn Văn A",
      "system_role": "ROLE_USER",
      "is_active": true,
      "created_at": "2026-12-13T13:20:00Z",
      "homes": []
    }
  },
  "timestamp": "2026-12-13T13:20:00Z"
}
```

- **Lỗi thường gặp:** `400 Bad Request` (sai validation), `409 Conflict` (trùng `username` hoặc `email`).

---

#### 2.2.2. `POST /smarthome/api/v1/auth/login`

- **Auth:** Public
- **Request Body:**

| Trường              | Kiểu     | Bắt buộc | Mô tả                                                 |
| :------------------ | :------- | :------: | :---------------------------------------------------- |
| `username_or_email` | `string` |    Có    | Tên đăng nhập hoặc email (chấp nhận `username`/`email`) |
| `password`          | `string` |    Có    | Mật khẩu tài khoản                                    |

- **Request Example:**

```json
{
  "username_or_email": "owner",
  "password": "password123"
}
```

- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Đăng nhập thành công",
  "code": 200,
  "data": {
    "token_type": "Bearer",
    "access_token": "eyJhbGciOiJIUzI1NiJ9...",
    "refresh_token": "p7mN1...Base64URL...",
    "expires_in_seconds": 900,
    "user": {
      "id": 2,
      "username": "owner",
      "email": "owner@smarthome.local",
      "full_name": "Chủ Nhà (Nhóm 9)",
      "system_role": "ROLE_USER",
      "is_active": true,
      "created_at": "2026-12-13T10:45:00Z",
      "homes": [
        {
          "home_id": 1,
          "home_name": "Nhà Nhóm 9 - HUST",
          "home_role": "ADMIN"
        }
      ]
    }
  },
  "timestamp": "2026-12-13T13:21:00Z"
}
```

- **Lỗi thường gặp:** `401 Unauthorized` (sai thông tin đăng nhập hoặc tài khoản bị vô hiệu hóa).

---

#### 2.2.3. `POST /smarthome/api/v1/auth/refresh`

- **Auth:** Public (xác thực bằng `refresh_token`)
- **Mô tả:** Thực hiện **Refresh Token Rotation** (thu hồi token cũ và cấp cặp Access/Refresh mới). Nếu nhận lại token đã bị thu hồi trước đó, Backend coi là dấu hiệu rò rỉ token và thu hồi toàn bộ phiên của user.
- **Request Example:**

```json
{
  "refresh_token": "p7mN1...Base64URL..."
}
```

- **Response (`200 OK`):** Trả cùng cấu trúc `AuthTokenResponse` như `/login`.
- **Lỗi thường gặp:** `401 Unauthorized` (token không tồn tại, đã thu hồi, hoặc hết hạn).

---

#### 2.2.4. `POST /smarthome/api/v1/auth/logout`

- **Auth:** `Bearer <accessToken>`
- **Request Body:**

| Trường          | Kiểu      | Bắt buộc | Mô tả                                                                                                                                                 |
| :-------------- | :-------- | :------: | :---------------------------------------------------------------------------------------------------------------------------------------------------- |
| `refresh_token` | `string`  |  Không   | Thu hồi riêng phiên gắn với token này                                                                                                                 |
| `logout_all`    | `boolean` |  Không   | `true` để thu hồi toàn bộ refresh token trên mọi thiết bị (mặc định `false`; nếu không gửi `refresh_token`, mặc định thu hồi toàn bộ phiên của user) |

- **Request Example:**

```json
{
  "refresh_token": "p7mN1...Base64URL...",
  "logout_all": false
}
```

- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Đăng xuất thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-13T13:25:00Z"
}
```

---

#### 2.2.5. `GET /smarthome/api/v1/auth/me`

- **Auth:** `Bearer <accessToken>`
- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 2,
    "username": "owner",
    "email": "owner@smarthome.local",
    "full_name": "Chủ Nhà (Nhóm 9)",
    "system_role": "ROLE_USER",
    "is_active": true,
    "created_at": "2026-12-13T10:45:00Z",
    "homes": [
      {
        "home_id": 1,
        "home_name": "Nhà Nhóm 9 - HUST",
        "home_role": "ADMIN"
      }
    ]
  },
  "timestamp": "2026-12-13T13:26:00Z"
}
```

---

#### 2.2.6. `PUT /smarthome/api/v1/auth/change-password`

- **Auth:** `Bearer <accessToken>`
- **Request Body:**

| Trường             | Kiểu     | Bắt buộc | Quy tắc Validation |
| :----------------- | :------- | :------: | :----------------- |
| `current_password` | `string` |    Có    | Không rỗng         |
| `new_password`     | `string` |    Có    | 8–100 ký tự        |

- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Đổi mật khẩu thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-13T13:27:00Z"
}
```

- **Lỗi thường gặp:** `400 Bad Request` (mật khẩu hiện tại không đúng hoặc `new_password` dưới 8 ký tự).

---

## 3. Device Onboarding (X.509 PKI 2 tầng) & Device CRUD API

> **Nguyên tắc bắt buộc (Zero Pre-seeded Devices):** Mọi thiết bị muốn gia nhập hệ thống (bao gồm `node-a`, `node-b`) đều phải vượt qua quy trình xác thực chứng chỉ số X.509 2 tầng (`Offline Root CA -> Factory Intermediate CA -> Device Cert`). Endpoint tạo tay không chứng chỉ (`POST /devices`) đã được gỡ bỏ.

### 3.1. Ma trận Phân quyền RBAC

| Endpoint                                                  | `ROLE_ADMIN` | `ADMIN` (Quản trị nhà) | `MEMBER` (Thành viên) |          User ngoài nhà          |
| :-------------------------------------------------------- | :----------: | :--------------------: | :-------------------: | :------------------------------: |
| `POST /homes/{homeId}/devices/provision-challenge`        |      Có      |       Trong nhà        |    `403 Forbidden`    |         `403 Forbidden`          |
| `POST /homes/{homeId}/devices/register-x509`              |      Có      |       Trong nhà        |    `403 Forbidden`    |         `403 Forbidden`          |
| `GET /devices`                                            |  Tất cả nhà  |      Nhà tham gia      |     Nhà tham gia      | Rỗng (`403` nếu truyền `homeId`) |
| `GET /devices/{id}`                                       |      Có      |       Trong nhà        |       Trong nhà       |         `403 Forbidden`          |
| `PUT /devices/{id}` / `PATCH /devices/{id}`               |      Có      |       Trong nhà        |    `403 Forbidden`    |         `403 Forbidden`          |
| `POST /devices/{id}/rotate-token`                         |      Có      |       Trong nhà        |    `403 Forbidden`    |         `403 Forbidden`          |
| `DELETE /devices/{id}` (Unbind + xóa trên ThingsBoard)    |      Có      |       Trong nhà        |    `403 Forbidden`    |         `403 Forbidden`          |
| `GET / POST / DELETE /pki/revocations` (Quản trị CRL)     |      Có      |    `403 Forbidden`     |    `403 Forbidden`    |         `403 Forbidden`          |

```mermaid
sequenceDiagram
    participant App as Android App
    participant ESP as ESP32 (BLE + ECDSA P-256)
    participant API as Backend (/smarthome/api/v1)
    participant Redis as Redis (Nonce 180s)
    participant DB as PostgreSQL (devices, CRL)
    participant TB as ThingsBoard

    App->>API: POST /homes/{homeId}/devices/provision-challenge {serial_number}
    API->>DB: Kiểm tra serial_number chưa gắn nhà & chưa thu hồi
    API->>Redis: Lưu nonce TTL 180s
    API-->>App: 200 OK {nonce, expires_in_seconds}

    App->>ESP: Gửi nonce qua BLE
    ESP-->>App: Trả device_cert (+ intermediate_cert) + signature

    App->>API: POST /homes/{homeId}/devices/register-x509
    API->>API: Verify PKIX Chain (Device -> Intermediate -> Root CA)
    API->>DB: Kiểm tra CRL cho cả Intermediate CA & Device Cert
    API->>Redis: GETDEL tiêu thụ nonce 1 lần duy nhất
    API->>API: Verify chữ ký PoP ECDSA trên nonce
    API->>TB: Tạo device + gán SERVER_SCOPE + lấy ACCESS_TOKEN
    API->>DB: Lưu DeviceEntity + DeviceLatestStateEntity (lỗi -> rollback TB)
    API-->>App: 201 Created {device_id, tb_device_id, mqtt_host, mqtt_port, access_token}
```

---

### 3.2. Chi tiết Endpoints X.509 Provisioning

#### 3.2.1. `POST /smarthome/api/v1/homes/{homeId}/devices/provision-challenge`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `ADMIN` của `homeId`)
- **Request Body:**

```json
{
  "serial_number": "node-a"
}
```

- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Tạo chuỗi thử thách xác thực X.509 thành công",
  "code": 200,
  "data": {
    "nonce": "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d",
    "expires_in_seconds": 180
  },
  "timestamp": "2026-12-14T13:20:00Z"
}
```

- **Lỗi thường gặp:** `403 Forbidden`, `404 Not Found` (`home` không tồn tại), `409 Conflict` (`serial_number` đã gắn nhà khác).

---

#### 3.2.2. `POST /smarthome/api/v1/homes/{homeId}/devices/register-x509`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `ADMIN` của `homeId`)
- **Content-Type hỗ trợ:**
  - `application/json`
  - `multipart/form-data` (chấp nhận cả field text lẫn upload trực tiếp file `.pem` / nhị phân `.der` cho `device_cert`, `intermediate_cert`, `signature`)
  - `application/x-www-form-urlencoded`
- **Các trường dữ liệu (`snake_case` áp dụng cho cả 3 Content-Type):**

| Trường              | Kiểu              | Bắt buộc | Mô tả                                                                                              |
| :------------------ | :---------------- | :------: | :------------------------------------------------------------------------------------------------- |
| `device_name`       | `string`          |    Có    | Tên hiển thị trong nhà (tối đa 120 ký tự)                                                          |
| `room_id`           | `long`            |  Không   | ID phòng thuộc `homeId`                                                                            |
| `nonce`             | `string`          |    Có    | Chuỗi `nonce` nhận từ `provision-challenge`                                                        |
| `device_cert`       | `string` / `file` |    Có    | Chứng chỉ thiết bị dạng PEM (1 cert hoặc chain 2 cert), Base64 DER, hoặc file nhị phân `.der`/`.pem` |
| `intermediate_cert` | `string` / `file` |  Không   | Chứng chỉ Intermediate CA (PEM, Base64 DER, hoặc file `.der`/`.pem`) nếu `device_cert` chỉ gửi 1 cert |
| `signature`         | `string` / `file` |    Có    | Chữ ký `SHA256withECDSA` trên UTF-8 bytes của `nonce` (Base64, Hex, hoặc file chữ ký nhị phân)      |

- **Ví dụ `multipart/form-data` (upload thẳng file `.der`/`.pem`):**

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/homes/1/devices/register-x509" \
  -H "Authorization: Bearer <accessToken>" \
  -F "device_name=ESP32 Node A" \
  -F "room_id=1" \
  -F "nonce=<nonce>" \
  -F "device_cert=@.pki-secrets/devices/node-a/device.cert.der" \
  -F "intermediate_cert=@.pki-secrets/devices/node-a/intermediate.cert.der" \
  -F "signature=<base64_signature>"
```

- **Ví dụ `application/x-www-form-urlencoded`:**

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/homes/1/devices/register-x509" \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  --data-urlencode "device_name=ESP32 Node A" \
  --data-urlencode "room_id=1" \
  --data-urlencode "nonce=<nonce>" \
  --data-urlencode "device_cert@-.pki-secrets/devices/node-a/device-chain.cert.pem" \
  --data-urlencode "signature=<base64_signature>"
```

- **Response (`201 Created`):**

```json
{
  "success": true,
  "message": "Xác thực X.509 và cấp phát thiết bị thành công",
  "code": 201,
  "data": {
    "device_id": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "tb_device_id": "a1b2c3d4-0000-0000-0000-00000000000a",
    "serial_number": "node-a",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "mqtt_host": "mqtt.thingsboard.cloud",
    "mqtt_port": 1883,
    "access_token": "A1B2C3D4E5F6G7H8I9J0"
  },
  "timestamp": "2026-12-14T13:21:00Z"
}
```

- **Lỗi thường gặp:** `400 Bad Request` (`nonce` hết hạn/đã dùng, `model_code` không hỗ trợ, `room_id` sai nhà), `403 Forbidden` (sai chuỗi PKIX, chứng chỉ hết hạn, chứng chỉ hoặc Intermediate CA nằm trong CRL, sai chữ ký PoP), `409 Conflict` (trùng `serial_number` / `cert_serial_number`).

---

### 3.3. Chi tiết Endpoints Quản lý Thiết bị (`/smarthome/api/v1/devices`)

#### 3.3.1. `GET /smarthome/api/v1/devices`

- **Auth:** `Bearer <accessToken>`
- **Query Parameters (giữ nguyên camelCase ở URL query):** `homeId`, `roomId`, `deviceType`, `connectionStatus`, `keyword` (tìm theo `id`, `name`, `serial_number`, `model_code`, `tb_device_name`), `page`, `size`, `sort`.
- **Response (`200 OK`):** `ApiResponse<PageResponse<DeviceResponse>>` với các trường bổ sung: `serial_number`, `model_code`, `cert_serial_number`, `provisioned_at`.

#### 3.3.2. `GET /smarthome/api/v1/devices/{deviceId}`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc thành viên của nhà chứa thiết bị)

#### 3.3.3. `PUT /smarthome/api/v1/devices/{deviceId}` & `PATCH /smarthome/api/v1/devices/{deviceId}`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `ADMIN` của nhà)
- **Mô tả:** Chỉ cho phép cập nhật tên hiển thị (`name`) và phòng đặt thiết bị (`room_id`, hoặc `clear_room: true` ở `PATCH`). Định danh phần cứng và ThingsBoard (`serial_number`, `tb_device_id`, `device_type`) là bất biến sau khi xác thực X.509.

#### 3.3.4. `POST /smarthome/api/v1/devices/{deviceId}/rotate-token`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `ADMIN` của nhà)
- **Mô tả:** Kiểm tra chứng chỉ thiết bị và Intermediate CA chưa bị thu hồi, sau đó gọi ThingsBoard cấp mới `ACCESS_TOKEN` (vô hiệu hóa token cũ).

#### 3.3.5. `DELETE /smarthome/api/v1/devices/{deviceId}`

- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `ADMIN` của nhà)
- **Mô tả:** Unbind thiết bị khỏi nhà, đồng thời xóa thiết bị tương ứng trên ThingsBoard để hủy ngay `ACCESS_TOKEN`. Thiết bị có thể ghép nối lại sang nhà mới bằng chứng chỉ X.509 phần cứng của mình.

---

### 3.4. Quản trị Danh sách Thu hồi Chứng chỉ CRL (`/smarthome/api/v1/pki/revocations`)

- **Auth:** Chỉ `ROLE_ADMIN` (`403 Forbidden` với mọi `ROLE_USER`).
- `GET /smarthome/api/v1/pki/revocations`: Danh sách chứng chỉ bị thu hồi (phân trang).
- `POST /smarthome/api/v1/pki/revocations`: Thu hồi chứng chỉ mức `DEVICE` hoặc `INTERMEDIATE_CA`. Hỗ trợ `unbind_active_devices: true` để tự động ngắt kết nối trên ThingsBoard và gỡ toàn bộ thiết bị đang dùng chứng chỉ/nhánh CA đó khỏi DB.

```json
{
  "cert_serial_number": "1A2B3C4D5E6F",
  "cert_level": "INTERMEDIATE_CA",
  "reason": "Factory station G1 compromised",
  "unbind_active_devices": true
}
```

- `DELETE /smarthome/api/v1/pki/revocations/{certSerialNumber}`: Gỡ bỏ bản ghi khỏi CRL.
