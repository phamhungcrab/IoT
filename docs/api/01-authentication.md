# 01. Xác thực & Phiên đăng nhập (Authentication)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Authentication`
> **Controller:** `AuthController.java`
> **Base Path:** `/smarthome/api/v1/auth`
> **Số lượng API:** 6

Tài liệu mô tả các API đăng ký tài khoản, đăng nhập JWT, làm mới phiên bằng **Refresh Token Rotation**, đăng xuất thu hồi token, lấy hồ sơ hiện tại và đổi mật khẩu.

> [!NOTE]
> Quy chuẩn Headers chung, cấu trúc `ApiResponse<T>` và lưu ý về HTTP wire status `200 OK` kèm trường `code` khi lỗi xem tại [API_SPECIFICATION.md](../API_SPECIFICATION.md#4-cấu-trúc-envelope-phản-hồi-thống-nhất-apiresponset).

---

## Schemas dùng chung trong nhóm

### `AuthTokenResponse`

| Trường | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `token_type` | `string` | Có | Luôn là `"Bearer"` |
| `access_token` | `string` | Có | JWT Access Token dùng gắn vào header `Authorization` |
| `refresh_token` | `string` | Có | Refresh Token dùng để xoay vòng phiên mới tại `/auth/refresh` |
| `expires_in_seconds` | `integer` (`int64`) | Có | Thời gian sống của `access_token` tính theo giây |
| `user` | `UserProfileResponse` | Có | Thông tin hồ sơ người dùng và danh sách nhà đang tham gia |

### `UserProfileResponse`

| Trường | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `id` | `integer` (`int64`) | Có | ID người dùng |
| `username` | `string` | Có | Tên đăng nhập |
| `email` | `string` (`email`) | Có | Địa chỉ email |
| `full_name` | `string` | Có | Họ và tên |
| `system_role` | `SystemRole` | Có | `ROLE_ADMIN` hoặc `ROLE_USER` |
| `is_active` | `boolean` | Có | Trạng thái hoạt động của tài khoản |
| `created_at` | `string` (`date-time`) | Có | Thời điểm tạo tài khoản (UTC ISO-8601) |
| `homes` | `array<HomeMembershipDto>` | Có | Danh sách ngôi nhà người dùng đang tham gia (`home_id`, `home_name`, `home_role`) |

---

## 1.1. Đăng ký tài khoản mới

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `register` |
| `Tag` | `Authentication` |
| `Endpoint` | `POST /smarthome/api/v1/auth/register` |
| `Security` | Public (`permitAll`) |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

**Mô tả nghiệp vụ:** Tạo tài khoản cư dân mới với vai trò mặc định `ROLE_USER`, kích hoạt sẵn (`is_active: true`), đồng thời tự động sinh cặp JWT `access_token` và `refresh_token`.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Content-Type` | Có | `application/json` |
| Request | `X-Language` / `Accept-Language` | Không | `vi` |
| Response | `Content-Type` | Có | `application/json` |
| Response | `X-Request-Id`, `X-Trace-Id` | Có | UUID / hex 32 |

### Request Body (`RegisterRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `username` | `string` | Có | `NotBlank`, độ dài `3..50`, regex `^[a-zA-Z0-9._-]+$` | Tên đăng nhập duy nhất |
| `email` | `string` (`email`) | Có | `NotBlank`, email hợp lệ, max `120` | Địa chỉ email duy nhất |
| `password` | `string` (`password`) | Có | `NotBlank`, độ dài `8..100` | Mật khẩu thô (được mã hóa BCrypt) |
| `full_name` | `string` | Có | `NotBlank`, max `120` | Họ và tên hiển thị |

**Ví dụ Request:**

```json
{
  "username": "nguyen.an",
  "email": "an.nguyen@hust.edu.vn",
  "password": "StrongPassword@123",
  "full_name": "Nguyễn Văn An"
}
```

### Response thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Đăng ký tài khoản thành công",
  "code": 201,
  "data": {
    "token_type": "Bearer",
    "access_token": "eyJhbGciOiJIUzI1NiJ9...",
    "refresh_token": "rt_9a8b7c6d5e4f3a2b1c0d...",
    "expires_in_seconds": 3600,
    "user": {
      "id": 12,
      "username": "nguyen.an",
      "email": "an.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn An",
      "system_role": "ROLE_USER",
      "is_active": true,
      "created_at": "2026-12-20T01:00:00Z",
      "homes": []
    }
  },
  "timestamp": "2026-12-20T01:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Đăng ký thành công | `Đăng ký tài khoản thành công` |
| `400` | Bad Request | Sai validation (username, email, password < 8 ký tự, JSON lỗi) | `Sai định dạng: password: size must be between 8 and 100` |
| `409` | Conflict | Trùng `username` hoặc `email` đã tồn tại | `Tên đăng nhập 'nguyen.an' đã tồn tại` / `Email 'an.nguyen@hust.edu.vn' đã được sử dụng` |
| `415` | Unsupported Media Type | Sai `Content-Type` | `Định dạng Content-Type 'text/plain' không được hỗ trợ` |

**Ví dụ Response lỗi (`409`):**

```json
{
  "success": false,
  "code": 409,
  "data": null,
  "error": "Tên đăng nhập 'nguyen.an' đã tồn tại",
  "trace_id": "4bf92f3577b34da6a3ce929d0e0e4736",
  "timestamp": "2026-12-20T01:00:05Z"
}
```

---

## 1.2. Đăng nhập

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `login` |
| `Tag` | `Authentication` |
| `Endpoint` | `POST /smarthome/api/v1/auth/login` |
| `Security` | Public (`permitAll`) |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xác thực người dùng bằng `username` hoặc `email` kèm mật khẩu, trả về cặp `access_token` và `refresh_token` cùng hồ sơ `user`.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Content-Type` | Có | `application/json` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Request Body (`LoginRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `username_or_email` | `string` | Có | `NotBlank` | Tên đăng nhập hoặc email (chấp nhận JSON alias: `username`, `email`) |
| `password` | `string` (`password`) | Có | `NotBlank` | Mật khẩu tài khoản |

**Ví dụ Request:**

```json
{
  "username_or_email": "nguyen.an",
  "password": "StrongPassword@123"
}
```

### Response thành công (`200 OK`)

Payload `data` theo schema `AuthTokenResponse`:

```json
{
  "success": true,
  "message": "Đăng nhập thành công",
  "code": 200,
  "data": {
    "token_type": "Bearer",
    "access_token": "eyJhbGciOiJIUzI1NiJ9...",
    "refresh_token": "rt_1b2c3d4e5f6a7b8c9d0e...",
    "expires_in_seconds": 3600,
    "user": {
      "id": 12,
      "username": "nguyen.an",
      "email": "an.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn An",
      "system_role": "ROLE_USER",
      "is_active": true,
      "created_at": "2026-12-20T01:00:00Z",
      "homes": [
        { "home_id": 1, "home_name": "Nhà chính", "home_role": "ADMIN" }
      ]
    }
  },
  "timestamp": "2026-12-20T01:05:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Đăng nhập thành công | `Đăng nhập thành công` |
| `400` | Bad Request | Thiếu `username_or_email` hoặc `password` | `Sai định dạng: password: Password is required` |
| `401` | Unauthorized | Sai tên đăng nhập / mật khẩu hoặc tài khoản bị vô hiệu hóa | `Tên đăng nhập hoặc mật khẩu không chính xác` / `Tài khoản đã bị khóa hoặc vô hiệu hóa` |

**Ví dụ Response lỗi (`401`):**

```json
{
  "success": false,
  "code": 401,
  "data": null,
  "error": "Tên đăng nhập hoặc mật khẩu không chính xác",
  "timestamp": "2026-12-20T01:05:03Z"
}
```

---

## 1.3. Làm mới Access Token (Refresh Token Rotation)

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `refresh` |
| `Tag` | `Authentication` |
| `Endpoint` | `POST /smarthome/api/v1/auth/refresh` |
| `Security` | Public (`permitAll`) |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xác thực `refresh_token` cũ, thu hồi nó và phát hành cặp `access_token` + `refresh_token` mới (cơ chế xoay vòng chống replay attack).

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Content-Type` | Có | `application/json` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Request Body (`RefreshTokenRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `refresh_token` | `string` | Có | `NotBlank` | Refresh token đang còn hiệu lực |

**Ví dụ Request:**

```json
{
  "refresh_token": "rt_1b2c3d4e5f6a7b8c9d0e..."
}
```

### Response thành công (`200 OK`)

Payload `data` theo schema `AuthTokenResponse` (với cặp token mới):

```json
{
  "success": true,
  "message": "Làm mới phiên đăng nhập thành công",
  "code": 200,
  "data": {
    "token_type": "Bearer",
    "access_token": "eyJhbGciOiJIUzI1NiJ9.NEW...",
    "refresh_token": "rt_NEW_9f8e7d6c5b4a...",
    "expires_in_seconds": 3600,
    "user": {
      "id": 12,
      "username": "nguyen.an",
      "email": "an.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn An",
      "system_role": "ROLE_USER",
      "is_active": true,
      "created_at": "2026-12-20T01:00:00Z",
      "homes": [
        { "home_id": 1, "home_name": "Nhà chính", "home_role": "ADMIN" }
      ]
    }
  },
  "timestamp": "2026-12-20T02:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Xoay vòng token thành công | `Làm mới phiên đăng nhập thành công` |
| `400` | Bad Request | Thiếu `refresh_token` | `Sai định dạng: refresh_token: Refresh token is required` |
| `401` | Unauthorized | Token không hợp lệ, đã thu hồi, hết hạn hoặc tài khoản bị khóa | `Refresh token không hợp lệ` / `Refresh token đã bị thu hồi` / `Refresh token đã hết hạn` / `Tài khoản đã bị khóa hoặc vô hiệu hóa` |

---

## 1.4. Đăng xuất

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `logout` |
| `Tag` | `Authentication` |
| `Endpoint` | `POST /smarthome/api/v1/auth/logout` |
| `Security` | `bearerAuth` (JWT) |
| `Content-Type` | `application/json` (tùy chọn) |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Thu hồi `refresh_token` của phiên hiện tại hoặc toàn bộ phiên của người dùng khi `logout_all: true`.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Authorization` | Có | `Bearer <access_token>` |
| Request | `Content-Type` | Không | `application/json` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Request Body (`LogoutRequest` — tùy chọn)

| Trường | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `refresh_token` | `string` | Không | Refresh token cần thu hồi (nếu chỉ đăng xuất thiết bị hiện tại) |
| `logout_all` | `boolean` | Không | Đặt `true` để thu hồi toàn bộ refresh token trên mọi thiết bị |

**Ví dụ Request:**

```json
{
  "refresh_token": "rt_NEW_9f8e7d6c5b4a...",
  "logout_all": false
}
```

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Đăng xuất thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T02:10:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Đăng xuất thành công | `Đăng xuất thành công` |
| `401` | Unauthorized | Thiếu hoặc sai JWT `access_token` | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |

---

## 1.5. Lấy thông tin người dùng hiện tại

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `me` |
| `Tag` | `Authentication` |
| `Endpoint` | `GET /smarthome/api/v1/auth/me` |
| `Security` | `bearerAuth` (JWT) |
| `Content-Type` | — |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Trả về hồ sơ chi tiết (`UserProfileResponse`) của tài khoản đang đăng nhập kèm danh sách các ngôi nhà đang tham gia.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Authorization` | Có | `Bearer <access_token>` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 12,
    "username": "nguyen.an",
    "email": "an.nguyen@hust.edu.vn",
    "full_name": "Nguyễn Văn An",
    "system_role": "ROLE_USER",
    "is_active": true,
    "created_at": "2026-12-20T01:00:00Z",
    "homes": [
      { "home_id": 1, "home_name": "Nhà chính", "home_role": "ADMIN" }
    ]
  },
  "timestamp": "2026-12-20T02:15:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Lấy thông tin thành công | `Lấy thông tin thành công` |
| `401` | Unauthorized | Thiếu hoặc sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `404` | Not Found | Không tìm thấy tài khoản tương ứng ID trong token | `Không tìm thấy User với id: '12'` |

---

## 1.6. Đổi mật khẩu

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `changePassword` |
| `Tag` | `Authentication` |
| `Endpoint` | `PUT /smarthome/api/v1/auth/change-password` |
| `Security` | `bearerAuth` (JWT) |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Đổi mật khẩu tài khoản hiện tại sau khi kiểm tra mật khẩu cũ khớp BCrypt hash.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Authorization` | Có | `Bearer <access_token>` |
| Request | `Content-Type` | Có | `application/json` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Request Body (`ChangePasswordRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `current_password` | `string` (`password`) | Có | `NotBlank` | Mật khẩu hiện tại |
| `new_password` | `string` (`password`) | Có | `NotBlank`, độ dài `8..100` | Mật khẩu mới |

**Ví dụ Request:**

```json
{
  "current_password": "StrongPassword@123",
  "new_password": "NewStrongPassword@456"
}
```

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Đổi mật khẩu thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T02:20:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Đổi mật khẩu thành công | `Đổi mật khẩu thành công` |
| `400` | Bad Request | Mật khẩu hiện tại sai hoặc `new_password` không đủ độ dài | `Mật khẩu hiện tại không chính xác` |
| `401` | Unauthorized | Thiếu hoặc sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `404` | Not Found | Không tìm thấy tài khoản | `Không tìm thấy User với id: '12'` |
