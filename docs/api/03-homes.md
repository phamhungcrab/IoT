# 03. Quản lý Ngôi nhà, Thành viên & Yêu cầu Tham gia (Homes)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Homes`
> **Controller:** `HomeController.java`
> **Base Path:** `/smarthome/api/v1/homes`
> **Security:** `bearerAuth` (JWT bắt buộc cho toàn bộ endpoint)
> **Số lượng API:** 17 (7 API Ngôi nhà · 5 API Thành viên · 5 API Yêu cầu tham gia)

---

## Schemas dùng chung trong nhóm

### `HomeResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID ngôi nhà |
| `name` | `string` | Tên ngôi nhà |
| `address` | `string \| null` | Địa chỉ |
| `primary_admin` | `UserSummaryResponse` | Quản trị viên chính của ngôi nhà |
| `invite_code` | `string` | Mã mời vào nhà |
| `tb_customer_id` | `string \| null` | ID Customer tương ứng trên ThingsBoard CE (nếu có) |
| `my_home_role` | `HomeRole \| null` | Vai trò của người gọi trong nhà (`ADMIN` / `MEMBER` / `null` với `ROLE_ADMIN`) |
| `member_count` | `integer` (`int64`) | Tổng số thành viên |
| `room_count` | `integer` (`int64`) | Tổng số phòng |
| `device_count` | `integer` (`int64`) | Tổng số thiết bị |
| `created_at` | `string` (`date-time`) | Thời điểm tạo (UTC ISO-8601) |
| `updated_at` | `string` (`date-time`) | Thời điểm cập nhật (UTC ISO-8601) |

### `HomeLookupResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID ngôi nhà |
| `name` | `string` | Tên ngôi nhà |
| `primary_admin_name` | `string` | Tên quản trị viên chính |
| `already_member` | `boolean` | Người gọi đã là thành viên nhà này chưa |
| `has_pending_request` | `boolean` | Người gọi đang có yêu cầu `PENDING` tới nhà này không |

### `HomeMemberResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID bản ghi thành viên |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `user_id` | `integer` (`int64`) | ID người dùng |
| `username` | `string` | Tên đăng nhập |
| `email` | `string` (`email`) | Email |
| `full_name` | `string` | Họ tên |
| `home_role` | `HomeRole` | `ADMIN` hoặc `MEMBER` |
| `joined_at` | `string` (`date-time`) | Thời điểm tham gia nhà (UTC ISO-8601) |

### `HomeJoinRequestResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID yêu cầu |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `home_name` | `string` | Tên ngôi nhà |
| `user` | `UserSummaryResponse` | Người gửi yêu cầu |
| `status` | `JoinRequestStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| `message` | `string \| null` | Lời nhắn từ người xin vào nhà |
| `review_note` | `string \| null` | Ghi chú duyệt / từ chối từ Admin |
| `reviewed_by` | `UserSummaryResponse \| null` | Admin đã xử lý |
| `reviewed_at` | `string \| null` (`date-time`) | Thời điểm xử lý |
| `created_at` | `string` (`date-time`) | Thời điểm gửi yêu cầu |
| `updated_at` | `string` (`date-time`) | Thời điểm cập nhật |

---

## A. Quản lý Ngôi nhà (7 API)

### 3.1. Tạo ngôi nhà mới

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createHome` |
| `Endpoint` | `POST /smarthome/api/v1/homes` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

**Request Body (`CreateHomeRequest`):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `name` | `string` | Có | `NotBlank`, max `120` | Tên ngôi nhà |
| `address` | `string` | Không | max `255` | Địa chỉ |
| `admin_user_id` | `integer` (`int64`) | Có | `NotNull` | ID tài khoản `ROLE_USER` đang hoạt động làm Home ADMIN chính |
| `member_user_ids` | `array<integer>` | Không | — | Danh sách ID `ROLE_USER` được thêm làm `MEMBER` ban đầu |

**Ví dụ Request:**

```json
{
  "name": "Căn hộ 1204",
  "address": "Số 1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội",
  "admin_user_id": 12,
  "member_user_ids": [15, 16]
}
```

**Response thành công (`201 Created`):**

```json
{
  "success": true,
  "message": "Tạo ngôi nhà thành công",
  "code": 201,
  "data": {
    "id": 1,
    "name": "Căn hộ 1204",
    "address": "Số 1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội",
    "primary_admin": {
      "id": 12,
      "username": "nguyen.an",
      "email": "an.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn An"
    },
    "invite_code": "A7K9M2P4",
    "tb_customer_id": "5b1c2d3e-1234-11f1-8abc-0242ac120002",
    "my_home_role": null,
    "member_count": 3,
    "room_count": 0,
    "device_count": 0,
    "created_at": "2026-12-20T04:00:00Z",
    "updated_at": "2026-12-20T04:00:00Z"
  },
  "timestamp": "2026-12-20T04:00:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `201`, `400` (user không phải `ROLE_USER` hoặc đang bị khóa / validation), `401`, `403` (không phải `ROLE_ADMIN`), `404` (không tìm thấy `admin_user_id` hoặc thành viên).

---

### 3.2. Danh sách ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listHomes` |
| `Endpoint` | `GET /smarthome/api/v1/homes` |
| `Phân quyền` | Authenticated (`ROLE_ADMIN` thấy toàn bộ; `ROLE_USER` chỉ thấy nhà đang tham gia) |
| `Success Status` | `200 OK` (`code: 200`) |

**Query Parameters:**

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `keyword` | `string` | Không | — | Tìm theo tên hoặc địa chỉ nhà |
| `admin_user_id` | `integer` (`int64`) | Không | — | Lọc theo ID quản trị viên chính |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang |
| `size` | `integer` (`int32`) | Không | `20` | Kích thước trang |
| `sort` | `string` | Không | `id,asc` | Trường & chiều sắp xếp |

**Response thành công (`200 OK`):** `data`: `PageResponse<HomeResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "id": 1,
        "name": "Căn hộ 1204",
        "address": "Số 1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội",
        "primary_admin": { "id": 12, "username": "nguyen.an", "email": "an.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn An" },
        "invite_code": "A7K9M2P4",
        "tb_customer_id": "5b1c2d3e-1234-11f1-8abc-0242ac120002",
        "my_home_role": "ADMIN",
        "member_count": 3,
        "room_count": 2,
        "device_count": 2,
        "created_at": "2026-12-20T04:00:00Z",
        "updated_at": "2026-12-20T04:00:00Z"
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T04:05:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (sai kiểu tham số), `401`.

---

### 3.3. Tra cứu thông tin cơ bản ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `lookupHome` |
| `Endpoint` | `GET /smarthome/api/v1/homes/lookup` |
| `Phân quyền` | Authenticated |
| `Success Status` | `200 OK` (`code: 200`) |

**Query Parameters:** (phải truyền ít nhất một trong hai)

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `home_id` | `integer` (`int64`) | Không* | ID ngôi nhà |
| `invite_code` | `string` | Không* | Mã mời vào nhà |

**Ví dụ Request:** `GET /smarthome/api/v1/homes/lookup?invite_code=A7K9M2P4`

**Response thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 1,
    "name": "Căn hộ 1204",
    "primary_admin_name": "Nguyễn Văn An",
    "already_member": false,
    "has_pending_request": false
  },
  "timestamp": "2026-12-20T04:06:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Vui lòng nhập home_id hoặc invite_code để tra cứu`), `401`, `404` (không tìm thấy nhà).

---

### 3.4. Chi tiết ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `getHome` |
| `Endpoint` | `GET /smarthome/api/v1/homes/{homeId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):** `data`: `HomeResponse`.

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 1,
    "name": "Căn hộ 1204",
    "address": "Số 1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội",
    "primary_admin": { "id": 12, "username": "nguyen.an", "email": "an.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn An" },
    "invite_code": "A7K9M2P4",
    "tb_customer_id": "5b1c2d3e-1234-11f1-8abc-0242ac120002",
    "my_home_role": "ADMIN",
    "member_count": 3,
    "room_count": 2,
    "device_count": 2,
    "created_at": "2026-12-20T04:00:00Z",
    "updated_at": "2026-12-20T04:00:00Z"
  },
  "timestamp": "2026-12-20T04:07:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`.

---

### 3.5. Cập nhật thông tin ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateHome` |
| `Endpoint` | `PATCH /smarthome/api/v1/homes/{homeId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` (chỉ `ROLE_ADMIN` mới được truyền `admin_user_id`) |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Request Body (`UpdateHomeRequest`):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `name` | `string` | Không | max `120` | Tên ngôi nhà mới |
| `address` | `string` | Không | max `255` | Địa chỉ mới |
| `admin_user_id` | `integer` (`int64`) | Không | Chỉ `ROLE_ADMIN` | Chuyển quyền quản trị viên chính |

> [!NOTE]
> Biểu thức `@PreAuthorize` trên controller có kiểm tra `#request.tbCustomerId == null and #request.adminUserId == null` cho Home `ADMIN`; tuy nhiên `UpdateHomeRequest` thực tế chỉ định nghĩa 3 trường `name`, `address`, `admin_user_id`.

**Ví dụ Request:**

```json
{
  "name": "Căn hộ 1204 - Tầng 12",
  "address": "Tòa A, Số 1 Đại Cồ Việt, Hà Nội"
}
```

**Response thành công (`200 OK`):** `data`: `HomeResponse`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (validation / `admin_user_id` không phải `ROLE_USER` hoặc bị khóa / `Chỉ quản trị viên hệ thống (ROLE_ADMIN) mới được thay đổi trường này`), `401`, `403`, `404`.

---

### 3.6. Xóa ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `deleteHome` |
| `Endpoint` | `DELETE /smarthome/api/v1/homes/{homeId}` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Xóa ngôi nhà thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T04:10:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`.

---

### 3.7. Tạo mới mã mời vào nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `regenerateInviteCode` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/regenerate-invite-code` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):** `data`: `HomeResponse` (với `invite_code` mới).

```json
{
  "success": true,
  "message": "Tạo mới mã mời vào nhà thành công",
  "code": 200,
  "data": {
    "id": 1,
    "name": "Căn hộ 1204",
    "address": "Số 1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội",
    "primary_admin": { "id": 12, "username": "nguyen.an", "email": "an.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn An" },
    "invite_code": "Z3Q8W5X1",
    "tb_customer_id": "5b1c2d3e-1234-11f1-8abc-0242ac120002",
    "my_home_role": "ADMIN",
    "member_count": 3,
    "room_count": 2,
    "device_count": 2,
    "created_at": "2026-12-20T04:00:00Z",
    "updated_at": "2026-12-20T04:12:00Z"
  },
  "timestamp": "2026-12-20T04:12:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`.

---

## B. Quản lý Thành viên trong nhà (5 API)

### 3.8. Danh sách thành viên trong nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listMembers` |
| `Endpoint` | `GET /smarthome/api/v1/homes/{homeId}/members` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):** `data`: `array<HomeMemberResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": [
    {
      "id": 1,
      "home_id": 1,
      "user_id": 12,
      "username": "nguyen.an",
      "email": "an.nguyen@hust.edu.vn",
      "full_name": "Nguyễn Văn An",
      "home_role": "ADMIN",
      "joined_at": "2026-12-20T04:00:00Z"
    }
  ],
  "timestamp": "2026-12-20T04:15:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`.

---

### 3.9. Thêm thành viên trực tiếp vào nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `addMember` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/members` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Request Body (`AddHomeMemberRequest`):** (truyền `user_id` **hoặc** `username_or_email`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `user_id` | `integer` (`int64`) | Không* | — | ID người dùng `ROLE_USER` |
| `username_or_email` | `string` | Không* | max `120` | Username hoặc email người dùng `ROLE_USER` |
| `home_role` | `HomeRole` | Không | Mặc định `MEMBER` | `ADMIN` hoặc `MEMBER` |

**Ví dụ Request:**

```json
{
  "username_or_email": "nguyen.binh",
  "home_role": "MEMBER"
}
```

**Response thành công (`201 Created`):**

```json
{
  "success": true,
  "message": "Thêm thành viên vào nhà thành công",
  "code": 201,
  "data": {
    "id": 5,
    "home_id": 1,
    "user_id": 15,
    "username": "nguyen.binh",
    "email": "binh.nguyen@hust.edu.vn",
    "full_name": "Nguyễn Văn Bình",
    "home_role": "MEMBER",
    "joined_at": "2026-12-20T04:18:00Z"
  },
  "timestamp": "2026-12-20T04:18:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `201`, `400` (thiếu cả `user_id` và `username_or_email`, user không phải `ROLE_USER` hoặc bị khóa), `401`, `403`, `404`, `409` (`Người dùng '...' đã là thành viên của ngôi nhà này`).

---

### 3.10. Thay đổi vai trò thành viên

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateMemberRole` |
| `Endpoint` | `PATCH /smarthome/api/v1/homes/{homeId}/members/{userId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc), `userId` (`int64`, bắt buộc).

**Request Body (`UpdateHomeMemberRoleRequest`):**

| Trường | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `home_role` | `HomeRole` | Có (`NotNull`) | `ADMIN` hoặc `MEMBER` |

**Ví dụ Request:**

```json
{
  "home_role": "ADMIN"
}
```

**Response thành công (`200 OK`):** `data`: `HomeMemberResponse`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Ngôi nhà phải có ít nhất một quản trị viên (ADMIN)`), `401`, `403`, `404` (`HomeMember` không tồn tại).

---

### 3.11. Xóa thành viên khỏi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `removeMember` |
| `Endpoint` | `DELETE /smarthome/api/v1/homes/{homeId}/members/{userId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc), `userId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Xóa thành viên khỏi nhà thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T04:20:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Ngôi nhà phải có ít nhất một quản trị viên (ADMIN)`), `401`, `403`, `404`.

---

### 3.12. Thành viên tự rời khỏi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `leaveHome` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/leave` |
| `Phân quyền` | `ROLE_USER` và đang là thành viên của `homeId` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Response thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Rời khỏi ngôi nhà thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T04:22:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Ngôi nhà phải có ít nhất một quản trị viên (ADMIN)`), `401`, `403` (`ROLE_ADMIN` hoặc không thuộc nhà), `404`.

---

## C. Yêu cầu Xin tham gia nhà — Join Requests (5 API)

### 3.13. Gửi yêu cầu tham gia nhà bằng mã mời

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createJoinRequestByCode` |
| `Endpoint` | `POST /smarthome/api/v1/homes/join-requests/by-code` |
| `Phân quyền` | `ROLE_USER` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

**Request Body (`CreateJoinRequestByCodeRequest`):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `invite_code` | `string` | Có | `NotBlank`, độ dài `4..16` | Mã mời ngôi nhà |
| `message` | `string` | Không | max `255` | Lời nhắn gửi Home Admin |

**Ví dụ Request:**

```json
{
  "invite_code": "A7K9M2P4",
  "message": "Mình là thành viên phòng bên cạnh"
}
```

**Response thành công (`201 Created`):** `data`: `HomeJoinRequestResponse`.

**Mã trạng thái HTTP & Lỗi:** `201`, `400` (validation), `401`, `403` (không phải `ROLE_USER`), `404` (`invite_code` không tồn tại), `409` (`Bạn đã là thành viên của ngôi nhà này` / `Bạn đã gửi yêu cầu tham gia ngôi nhà này và đang chờ duyệt`).

---

### 3.14. Gửi yêu cầu tham gia nhà theo `homeId`

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createJoinRequest` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/join-requests` |
| `Phân quyền` | `ROLE_USER` |
| `Content-Type` | `application/json` (tùy chọn) |
| `Success Status` | `201 Created` (`code: 201`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Request Body (`CreateJoinRequest` — tùy chọn):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `message` | `string` | Không | max `255` | Lời nhắn gửi Home Admin |

**Response thành công (`201 Created`):** `data`: `HomeJoinRequestResponse`.

```json
{
  "success": true,
  "message": "Gửi yêu cầu tham gia ngôi nhà thành công",
  "code": 201,
  "data": {
    "id": 22,
    "home_id": 1,
    "home_name": "Căn hộ 1204",
    "user": { "id": 15, "username": "nguyen.binh", "email": "binh.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn Bình" },
    "status": "PENDING",
    "message": "Xin phép tham gia nhà",
    "review_note": null,
    "reviewed_by": null,
    "reviewed_at": null,
    "created_at": "2026-12-20T04:25:00Z",
    "updated_at": "2026-12-20T04:25:00Z"
  },
  "timestamp": "2026-12-20T04:25:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `201`, `400`, `401`, `403`, `404`, `409` (đã là thành viên hoặc đã có yêu cầu `PENDING`).

---

### 3.15. Danh sách yêu cầu xin tham gia nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listHomeJoinRequests` |
| `Endpoint` | `GET /smarthome/api/v1/homes/{homeId}/join-requests` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc).

**Query Parameters:**

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `status` | `JoinRequestStatus` | Không | — | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang |
| `size` | `integer` (`int32`) | Không | `20` | Kích thước trang |
| `sort` | `string` | Không | `createdAt,desc` | Trường & chiều sắp xếp |

**Response thành công (`200 OK`):** `data`: `PageResponse<HomeJoinRequestResponse>`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400`, `401`, `403`, `404`.

---

### 3.16. Chấp nhận yêu cầu tham gia nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `approveJoinRequest` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/approve` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` (tùy chọn) |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Chuyển yêu cầu `PENDING` sang `APPROVED` và tự động thêm người dùng vào nhà với vai trò `MEMBER`.

**Path Parameters:** `homeId` (`int64`, bắt buộc), `requestId` (`int64`, bắt buộc).

**Request Body (`ReviewJoinRequest` — tùy chọn):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `review_note` | `string` | Không | max `255` | Ghi chú phê duyệt |

**Response thành công (`200 OK`):** `data`: `HomeJoinRequestResponse` với `status: "APPROVED"`.

```json
{
  "success": true,
  "message": "Chấp nhận yêu cầu tham gia ngôi nhà thành công",
  "code": 200,
  "data": {
    "id": 22,
    "home_id": 1,
    "home_name": "Căn hộ 1204",
    "user": { "id": 15, "username": "nguyen.binh", "email": "binh.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn Bình" },
    "status": "APPROVED",
    "message": "Xin phép tham gia nhà",
    "review_note": "Chào mừng bạn!",
    "reviewed_by": { "id": 12, "username": "nguyen.an", "email": "an.nguyen@hust.edu.vn", "full_name": "Nguyễn Văn An" },
    "reviewed_at": "2026-12-20T04:30:00Z",
    "created_at": "2026-12-20T04:25:00Z",
    "updated_at": "2026-12-20T04:30:00Z"
  },
  "timestamp": "2026-12-20T04:30:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Yêu cầu tham gia này không còn ở trạng thái chờ duyệt` / tài khoản người gửi bị khóa), `401`, `403`, `404`.

---

### 3.17. Từ chối yêu cầu tham gia nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `rejectJoinRequest` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/reject` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` (tùy chọn) |
| `Success Status` | `200 OK` (`code: 200`) |

**Path Parameters:** `homeId` (`int64`, bắt buộc), `requestId` (`int64`, bắt buộc).

**Request Body (`ReviewJoinRequest` — tùy chọn):**

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `review_note` | `string` | Không | max `255` | Lý do từ chối |

**Ví dụ Request:**

```json
{
  "review_note": "Chưa xác minh được danh tính"
}
```

**Response thành công (`200 OK`):** `data`: `HomeJoinRequestResponse` với `status: "REJECTED"`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Yêu cầu tham gia này không còn ở trạng thái chờ duyệt`), `401`, `403`, `404`.
