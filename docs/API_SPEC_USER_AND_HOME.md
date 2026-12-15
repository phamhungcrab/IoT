# Đặc tả API: Quản lý Người dùng (User) & Ngôi nhà (Home / Members / Join Requests)

> **Prefix chuẩn:** `/smarthome/api/v1`  
> **Quy ước JSON:** Toàn bộ Request/Response Body dùng **`snake_case`**, trả về lớp vỏ `ApiResponse<T>` / `PageResponse<T>`.

---

## 1. Mô hình Phân quyền 2 tầng (Cập nhật)

- **`SystemRole`:** `ROLE_ADMIN` (Quản trị viên hệ thống), `ROLE_USER` (Người dùng cuối).
- **`HomeRole` (trong phạm vi từng ngôi nhà):** chỉ còn 2 vai trò:
  - `ADMIN`: Quản trị viên của nhà (quản lý nhà, thành viên, duyệt yêu cầu gia nhập nhà, quản lý phòng/thiết bị). Mỗi nhà luôn phải có tối thiểu **1** `ADMIN`.
  - `MEMBER`: Thành viên thường của nhà (xem thông tin nhà, danh sách thành viên, thiết bị trong nhà; có thể tự rời nhà).

---

## 2. User API (`/smarthome/api/v1/users`)

| Method | Endpoint | Quyền | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/smarthome/api/v1/users` | `ROLE_ADMIN` | Danh sách user phân trang, lọc `systemRole`, `isActive`, `keyword` |
| `GET` | `/smarthome/api/v1/users/{userId}` | `ROLE_ADMIN` | Chi tiết hồ sơ user và danh sách nhà đang tham gia |
| `POST` | `/smarthome/api/v1/users` | `ROLE_ADMIN` | Tạo tài khoản user mới |
| `PATCH` | `/smarthome/api/v1/users/{userId}` | `ROLE_ADMIN` | Cập nhật `full_name`, `email`, `password`, `system_role`, `is_active` |
| `DELETE` | `/smarthome/api/v1/users/{userId}` | `ROLE_ADMIN` | Xóa user (không thể tự xóa mình hoặc xóa `ADMIN` duy nhất của nhà) |
| `GET` | `/smarthome/api/v1/users/me` | Đã đăng nhập | Hồ sơ tài khoản hiện tại |
| `PATCH` | `/smarthome/api/v1/users/me` | Đã đăng nhập | Tự cập nhật `full_name`, `email` |
| `GET` | `/smarthome/api/v1/users/lookup?identifier=...` | Đã đăng nhập | Tra cứu `ROLE_USER` đang active theo `username` hoặc `email` để mời vào nhà |
| `GET` | `/smarthome/api/v1/users/me/join-requests` | `ROLE_USER` | Danh sách yêu cầu xin vào nhà của chính user (lọc `status`) |
| `DELETE` | `/smarthome/api/v1/users/me/join-requests/{requestId}` | `ROLE_USER` | Hủy yêu cầu xin vào nhà đang `PENDING` |

### Ví dụ `POST /smarthome/api/v1/users`
```json
{
  "username": "nguyenvanb",
  "email": "vanb@smarthome.local",
  "password": "Password@123",
  "full_name": "Nguyễn Văn B",
  "system_role": "ROLE_USER",
  "is_active": true
}
```

---

## 3. Home & Membership API (`/smarthome/api/v1/homes`)

| Method | Endpoint | Quyền | Mô tả |
| :--- | :--- | :--- | :--- |
| `POST` | `/smarthome/api/v1/homes` | `ROLE_ADMIN` | Tạo nhà mới, chỉ định `admin_user_id` (`ROLE_USER`) làm `ADMIN` và thêm `member_user_ids` làm `MEMBER` |
| `GET` | `/smarthome/api/v1/homes` | Đã đăng nhập | `ROLE_ADMIN` xem toàn bộ; `ROLE_USER` xem các nhà mình tham gia |
| `GET` | `/smarthome/api/v1/homes/lookup` | Đã đăng nhập | Tra cứu tóm tắt nhà theo `homeId` hoặc `inviteCode` trước khi xin gia nhập |
| `GET` | `/smarthome/api/v1/homes/{homeId}` | `ROLE_ADMIN` / Thành viên nhà | Chi tiết nhà (`invite_code` chỉ hiển thị cho `ROLE_ADMIN` hoặc `HomeRole.ADMIN`) |
| `PATCH` | `/smarthome/api/v1/homes/{homeId}` | `ROLE_ADMIN` / Home `ADMIN` | Sửa `name`, `address` (`ROLE_ADMIN` sửa được thêm `tb_customer_id`, `admin_user_id`) |
| `DELETE` | `/smarthome/api/v1/homes/{homeId}` | `ROLE_ADMIN` | Xóa ngôi nhà |
| `POST` | `/smarthome/api/v1/homes/{homeId}/regenerate-invite-code` | `ROLE_ADMIN` / Home `ADMIN` | Tạo lại `invite_code` mới cho nhà |
| `GET` | `/smarthome/api/v1/homes/{homeId}/members` | `ROLE_ADMIN` / Thành viên nhà | Danh sách thành viên nhà |
| `POST` | `/smarthome/api/v1/homes/{homeId}/members` | `ROLE_ADMIN` / Home `ADMIN` | Thêm thành viên vào nhà theo `user_id` hoặc `username_or_email` (`home_role`: `ADMIN` hoặc `MEMBER`) |
| `PATCH` | `/smarthome/api/v1/homes/{homeId}/members/{userId}` | `ROLE_ADMIN` / Home `ADMIN` | Đổi vai trò thành viên giữa `ADMIN` ↔ `MEMBER` |
| `DELETE` | `/smarthome/api/v1/homes/{homeId}/members/{userId}` | `ROLE_ADMIN` / Home `ADMIN` | Xóa thành viên khỏi nhà (chặn nếu là `ADMIN` duy nhất) |
| `POST` | `/smarthome/api/v1/homes/{homeId}/leave` | Thành viên nhà | Tự rời khỏi nhà (chặn nếu là `ADMIN` duy nhất) |
| `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests` | User ngoài nhà (`ROLE_USER`) | Gửi yêu cầu xin gia nhập nhà theo `homeId` |
| `POST` | `/smarthome/api/v1/homes/join-requests/by-code` | User ngoài nhà (`ROLE_USER`) | Gửi yêu cầu xin gia nhập nhà bằng `invite_code` |
| `GET` | `/smarthome/api/v1/homes/{homeId}/join-requests` | `ROLE_ADMIN` / Home `ADMIN` | Danh sách yêu cầu xin vào nhà (lọc `status`) |
| `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/approve` | `ROLE_ADMIN` / Home `ADMIN` | Duyệt yêu cầu → tự động thêm user vào nhà với vai trò `MEMBER` |
| `POST` | `/smarthome/api/v1/homes/{homeId}/join-requests/{requestId}/reject` | `ROLE_ADMIN` / Home `ADMIN` | Từ chối yêu cầu xin vào nhà |

### Ví dụ `POST /smarthome/api/v1/homes`
```json
{
  "name": "Nhà Thông Minh A1",
  "address": "1 Đại Cồ Việt, Hà Nội",
  "admin_user_id": 2,
  "member_user_ids": [3, 4]
}
```

### Ví dụ `POST /smarthome/api/v1/homes/{homeId}/members`
```json
{
  "username_or_email": "nguyenvanb",
  "home_role": "MEMBER"
}
```

### Ví dụ `POST /smarthome/api/v1/homes/join-requests/by-code`
```json
{
  "invite_code": "A1B2C3D4",
  "message": "Xin phép chủ nhà cho mình tham gia"
}
```

---

## 4. Room API (`/smarthome/api/v1/homes/{homeId}/rooms`)

> **Tài liệu chi tiết:** Xem đặc tả đầy đủ (validation, JSON request/response mẫu, `curl`, sơ đồ luồng & tích hợp thiết bị) tại [API_SPEC_ROOM.md](API_SPEC_ROOM.md).

| Method | Endpoint | Quyền | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/smarthome/api/v1/homes/{homeId}/rooms` | `ROLE_ADMIN` / Thành viên nhà | Danh sách phòng trong nhà (phân trang, tìm kiếm `keyword`, kèm `device_count`) |
| `GET` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | `ROLE_ADMIN` / Thành viên nhà | Chi tiết một phòng thuộc ngôi nhà (`404` nếu phòng thuộc nhà khác) |
| `POST` | `/smarthome/api/v1/homes/{homeId}/rooms` | `ROLE_ADMIN` / Home `ADMIN` | Tạo phòng mới trong nhà (trả `409` nếu trùng tên trong cùng nhà) |
| `PUT` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | `ROLE_ADMIN` / Home `ADMIN` | Cập nhật toàn phần tên và mô tả phòng |
| `PATCH` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | `ROLE_ADMIN` / Home `ADMIN` | Cập nhật từng phần (`name`, `description`, `clear_description`) |
| `DELETE` | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` | `ROLE_ADMIN` / Home `ADMIN` | Xóa phòng và gỡ `room_id = null` khỏi các thiết bị đang gán |
