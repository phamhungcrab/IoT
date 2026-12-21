# 02. Quản lý Người dùng (Users)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Users`
> **Controller:** `UserController.java`
> **Base Path:** `/smarthome/api/v1/users`
> **Security:** `bearerAuth` (JWT bắt buộc cho toàn bộ endpoint)
> **Số lượng API:** 10

Tài liệu mô tả các API quản trị tài khoản dành cho `ROLE_ADMIN`, hồ sơ cá nhân, tra cứu nhanh cư dân và quản lý yêu cầu xin tham gia nhà của người dùng hiện tại.

---

## Schemas dùng chung trong nhóm

- `UserProfileResponse`: xem tại [01-authentication.md](01-authentication.md#userprofileresponse)
- `UserSummaryResponse`: `id`, `username`, `email`, `full_name` (xem [API_SPECIFICATION.md](../API_SPECIFICATION.md#62-usersummaryresponse))
- `HomeJoinRequestResponse`: xem tại [03-homes.md](03-homes.md#homejoinrequestresponse)

---

## 2.1. Danh sách người dùng

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listUsers` |
| `Tag` | `Users` |
| `Endpoint` | `GET /smarthome/api/v1/users` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Lấy danh sách người dùng toàn hệ thống có phân trang, lọc theo vai trò, trạng thái kích hoạt và từ khóa.

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Authorization` | Có | `Bearer <admin_access_token>` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Query Parameters

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `system_role` | `SystemRole` | Không | — | Lọc theo `ROLE_ADMIN` hoặc `ROLE_USER` |
| `is_active` | `boolean` | Không | — | Lọc theo trạng thái kích hoạt |
| `keyword` | `string` | Không | — | Tìm theo username, email hoặc họ tên |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang (từ 0) |
| `size` | `integer` (`int32`) | Không | `20` | Kích thước trang |
| `sort` | `string` | Không | `id,asc` | Trường và chiều sắp xếp |

### Response thành công (`200 OK`)

`data`: `PageResponse<UserProfileResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "id": 1,
        "username": "admin",
        "email": "admin@smarthome.local",
        "full_name": "System Admin",
        "system_role": "ROLE_ADMIN",
        "is_active": true,
        "created_at": "2026-12-01T00:00:00Z",
        "homes": []
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T03:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Thành công | `Lấy danh sách thành công` |
| `400` | Bad Request | Sai kiểu enum `system_role` hoặc `is_active` | `Sai định dạng tham số: system_role` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |

---

## 2.2. Lấy hồ sơ tài khoản hiện tại

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `getMyProfile` |
| `Tag` | `Users` |
| `Endpoint` | `GET /smarthome/api/v1/users/me` |
| `Security` | `bearerAuth` |
| `Phân quyền` | Authenticated (`ROLE_ADMIN`, `ROLE_USER`) |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Tương tự `GET /smarthome/api/v1/auth/me`, trả về `UserProfileResponse` của người dùng đang đăng nhập.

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
  "timestamp": "2026-12-20T03:02:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Thành công | `Lấy thông tin thành công` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `404` | Not Found | Không tìm thấy người dùng | `Không tìm thấy User với id: '12'` |

---

## 2.3. Cập nhật hồ sơ cá nhân

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateMyProfile` |
| `Tag` | `Users` |
| `Endpoint` | `PATCH /smarthome/api/v1/users/me` |
| `Security` | `bearerAuth` |
| `Phân quyền` | Authenticated (`ROLE_ADMIN`, `ROLE_USER`) |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Cập nhật từng phần `full_name` và/hoặc `email` của chính tài khoản đang đăng nhập.

### Request Body (`UpdateMyProfileRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `email` | `string` (`email`) | Không | Định dạng email, max `120` | Email mới (phải chưa được user khác sử dụng) |
| `full_name` | `string` | Không | max `120` | Họ tên hiển thị mới |

**Ví dụ Request:**

```json
{
  "email": "an.nv.new@hust.edu.vn",
  "full_name": "Nguyễn Văn An (Cập nhật)"
}
```

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Cập nhật thông tin người dùng thành công",
  "code": 200,
  "data": {
    "id": 12,
    "username": "nguyen.an",
    "email": "an.nv.new@hust.edu.vn",
    "full_name": "Nguyễn Văn An (Cập nhật)",
    "system_role": "ROLE_USER",
    "is_active": true,
    "created_at": "2026-12-20T01:00:00Z",
    "homes": [
      { "home_id": 1, "home_name": "Nhà chính", "home_role": "ADMIN" }
    ]
  },
  "timestamp": "2026-12-20T03:05:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Cập nhật thành công | `Cập nhật thông tin người dùng thành công` |
| `400` | Bad Request | Email sai định dạng hoặc vượt quá 120 ký tự | `Sai định dạng: email: must be a well-formed email address` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `409` | Conflict | Email mới đã thuộc tài khoản khác | `Email 'an.nv.new@hust.edu.vn' đã được sử dụng` |

---

## 2.4. Tra cứu nhanh cư dân theo username hoặc email

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `lookupUser` |
| `Tag` | `Users` |
| `Endpoint` | `GET /smarthome/api/v1/users/lookup` |
| `Security` | `bearerAuth` |
| `Phân quyền` | Authenticated (`ROLE_ADMIN`, `ROLE_USER`) |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Tra cứu nhanh một tài khoản `ROLE_USER` đang hoạt động (`is_active: true`) bằng chính xác `username` hoặc `email` để phục vụ luồng thêm thành viên vào nhà.

### Query Parameters

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `identifier` | `string` | Có | `username` hoặc `email` của cư dân cần tìm |

**Ví dụ Request:** `GET /smarthome/api/v1/users/lookup?identifier=nguyen.binh`

### Response thành công (`200 OK`)

`data`: `UserSummaryResponse`.

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 15,
    "username": "nguyen.binh",
    "email": "binh.nguyen@hust.edu.vn",
    "full_name": "Nguyễn Văn Bình"
  },
  "timestamp": "2026-12-20T03:06:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Tìm thấy cư dân | `Lấy thông tin thành công` |
| `400` | Bad Request | Thiếu `identifier` hoặc chuỗi rỗng | `Vui lòng nhập username hoặc email để tra cứu` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `404` | Not Found | Không tồn tại, không phải `ROLE_USER`, hoặc đã bị khóa | `Không tìm thấy User với identifier: 'nguyen.binh'` |

---

## 2.5. Danh sách yêu cầu tham gia nhà của tôi

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listMyJoinRequests` |
| `Tag` | `Users` |
| `Endpoint` | `GET /smarthome/api/v1/users/me/join-requests` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_USER` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Trả về danh sách các yêu cầu xin tham gia nhà do chính người dùng hiện tại đã gửi.

### Query Parameters

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `status` | `JoinRequestStatus` | Không | — | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang |
| `size` | `integer` (`int32`) | Không | `20` | Số phần tử mỗi trang |
| `sort` | `string` | Không | `createdAt,desc` | Trường & chiều sắp xếp |

### Response thành công (`200 OK`)

`data`: `PageResponse<HomeJoinRequestResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "id": 21,
        "home_id": 1,
        "home_name": "Nhà chính",
        "user": {
          "id": 15,
          "username": "nguyen.binh",
          "email": "binh.nguyen@hust.edu.vn",
          "full_name": "Nguyễn Văn Bình"
        },
        "status": "PENDING",
        "message": "Cho mình xin vào nhà với nhé!",
        "review_note": null,
        "reviewed_by": null,
        "reviewed_at": null,
        "created_at": "2026-12-20T03:07:00Z",
        "updated_at": "2026-12-20T03:07:00Z"
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T03:08:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Thành công | `Lấy danh sách thành công` |
| `400` | Bad Request | Sai giá trị enum `status` | `Sai định dạng tham số: status` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_USER` | `Bạn không có quyền truy cập vào tài nguyên này` |

---

## 2.6. Hủy yêu cầu xin tham gia nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `cancelMyJoinRequest` |
| `Tag` | `Users` |
| `Endpoint` | `DELETE /smarthome/api/v1/users/me/join-requests/{requestId}` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_USER` (chủ sở hữu yêu cầu) |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Chuyển trạng thái một yêu cầu xin tham gia nhà của chính user từ `PENDING` sang `CANCELLED`.

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `requestId` | `integer` (`int64`) | Có | ID yêu cầu tham gia nhà |

### Response thành công (`200 OK`)

`data`: `HomeJoinRequestResponse` với `status: "CANCELLED"`.

```json
{
  "success": true,
  "message": "Hủy yêu cầu tham gia ngôi nhà thành công",
  "code": 200,
  "data": {
    "id": 21,
    "home_id": 1,
    "home_name": "Nhà chính",
    "user": {
      "id": 15,
      "username": "nguyen.binh",
      "email": "binh.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn Bình"
    },
    "status": "CANCELLED",
    "message": "Cho mình xin vào nhà với nhé!",
    "review_note": null,
    "reviewed_by": null,
    "reviewed_at": null,
    "created_at": "2026-12-20T03:07:00Z",
    "updated_at": "2026-12-20T03:10:00Z"
  },
  "timestamp": "2026-12-20T03:10:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Hủy thành công | `Hủy yêu cầu tham gia ngôi nhà thành công` |
| `400` | Bad Request | Yêu cầu không còn ở trạng thái `PENDING` | `Yêu cầu tham gia này không còn ở trạng thái chờ duyệt` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_USER` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy yêu cầu thuộc user hiện tại | `Không tìm thấy HomeJoinRequest với id: '21'` |

---

## 2.7. Lấy chi tiết người dùng theo ID

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `getUser` |
| `Tag` | `Users` |
| `Endpoint` | `GET /smarthome/api/v1/users/{userId}` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `userId` | `integer` (`int64`) | Có | ID người dùng |

### Response thành công (`200 OK`)

`data`: `UserProfileResponse`.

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
  "timestamp": "2026-12-20T03:12:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Thành công | `Lấy thông tin thành công` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy `userId` | `Không tìm thấy User với id: '999'` |

---

## 2.8. Tạo tài khoản người dùng mới (Admin)

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createUser` |
| `Tag` | `Users` |
| `Endpoint` | `POST /smarthome/api/v1/users` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

### Request Body (`CreateUserRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `username` | `string` | Có | `NotBlank`, `3..50`, regex `^[a-zA-Z0-9._-]+$` | Tên đăng nhập duy nhất |
| `email` | `string` (`email`) | Có | `NotBlank`, email, max `120` | Email duy nhất |
| `password` | `string` (`password`) | Có | `NotBlank`, `8..100` | Mật khẩu khởi tạo |
| `full_name` | `string` | Có | `NotBlank`, max `120` | Họ và tên |
| `system_role` | `SystemRole` | Không | Mặc định `ROLE_USER` | `ROLE_ADMIN` hoặc `ROLE_USER` |
| `is_active` | `boolean` | Không | Mặc định `true` | Trạng thái kích hoạt |

**Ví dụ Request:**

```json
{
  "username": "cu.dan.02",
  "email": "cudan02@hust.edu.vn",
  "password": "Password@123",
  "full_name": "Trần Thị Bình",
  "system_role": "ROLE_USER",
  "is_active": true
}
```

### Response thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Tạo tài khoản người dùng thành công",
  "code": 201,
  "data": {
    "id": 20,
    "username": "cu.dan.02",
    "email": "cudan02@hust.edu.vn",
    "full_name": "Trần Thị Bình",
    "system_role": "ROLE_USER",
    "is_active": true,
    "created_at": "2026-12-20T03:15:00Z",
    "homes": []
  },
  "timestamp": "2026-12-20T03:15:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Tạo thành công | `Tạo tài khoản người dùng thành công` |
| `400` | Bad Request | Validation thất bại | `Sai định dạng: ...` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `409` | Conflict | Trùng `username` hoặc `email` | `Tên đăng nhập 'cu.dan.02' đã tồn tại` / `Email 'cudan02@hust.edu.vn' đã được sử dụng` |

---

## 2.9. Cập nhật người dùng (Admin)

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateUser` |
| `Tag` | `Users` |
| `Endpoint` | `PATCH /smarthome/api/v1/users/{userId}` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `userId` | `integer` (`int64`) | Có | ID người dùng cần cập nhật |

### Request Body (`AdminUpdateUserRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `email` | `string` (`email`) | Không | Email, max `120` | Email mới |
| `full_name` | `string` | Không | max `120` | Họ và tên mới |
| `password` | `string` (`password`) | Không | `8..100` | Đặt lại mật khẩu mới |
| `system_role` | `SystemRole` | Không | `ROLE_ADMIN` / `ROLE_USER` | Không thể tự hạ quyền chính mình hoặc nâng thành viên nhà lên `ROLE_ADMIN` |
| `is_active` | `boolean` | Không | — | Không thể tự khóa chính tài khoản admin đang đăng nhập |

**Ví dụ Request:**

```json
{
  "full_name": "Trần Thị Bình (Đã xác minh)",
  "is_active": false
}
```

### Response thành công (`200 OK`)

`data`: `UserProfileResponse`.

```json
{
  "success": true,
  "message": "Cập nhật thông tin người dùng thành công",
  "code": 200,
  "data": {
    "id": 20,
    "username": "cu.dan.02",
    "email": "cudan02@hust.edu.vn",
    "full_name": "Trần Thị Bình (Đã xác minh)",
    "system_role": "ROLE_USER",
    "is_active": false,
    "created_at": "2026-12-20T03:15:00Z",
    "homes": []
  },
  "timestamp": "2026-12-20T03:20:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Cập nhật thành công | `Cập nhật thông tin người dùng thành công` |
| `400` | Bad Request | Tự khóa/hạ quyền chính mình, nâng user đang thuộc nhà lên `ROLE_ADMIN`, hoặc lỗi validation | `Không thể tự khóa tài khoản hoặc tự hạ quyền quản trị hệ thống` / `Không thể nâng tài khoản đang thuộc một ngôi nhà lên ROLE_ADMIN` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy `userId` | `Không tìm thấy User với id: '999'` |
| `409` | Conflict | Email mới bị trùng | `Email '...' đã được sử dụng` |

---

## 2.10. Xóa người dùng (Admin)

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `deleteUser` |
| `Tag` | `Users` |
| `Endpoint` | `DELETE /smarthome/api/v1/users/{userId}` |
| `Security` | `bearerAuth` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `userId` | `integer` (`int64`) | Có | ID người dùng cần xóa |

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Xóa tài khoản người dùng thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T03:25:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Xóa thành công | `Xóa tài khoản người dùng thành công` |
| `400` | Bad Request | Tự xóa chính mình hoặc user đang là `ADMIN` duy nhất của một ngôi nhà | `Không thể tự xóa tài khoản đang đăng nhập` / `Không thể xóa người dùng đang là quản trị viên duy nhất của ngôi nhà 'Nhà chính'` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy `userId` | `Không tìm thấy User với id: '999'` |
