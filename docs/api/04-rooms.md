# 04. Quản lý Phòng (Rooms)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Rooms`
> **Controller:** `RoomController.java`
> **Base Path:** `/smarthome/api/v1/homes/{homeId}/rooms`
> **Security:** `bearerAuth` (JWT bắt buộc cho toàn bộ endpoint)
> **Số lượng API:** 6

Tài liệu mô tả các API CRUD quản lý phòng trong phạm vi một ngôi nhà. Tên phòng phải duy nhất trong phạm vi `homeId`.

---

## Schema `RoomResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `id` | `integer` (`int64`) | ID phòng |
| `home_id` | `integer` (`int64`) | ID ngôi nhà chứa phòng |
| `name` | `string` | Tên phòng |
| `description` | `string \| null` | Mô tả phòng |
| `device_count` | `integer` (`int64`) | Số lượng thiết bị đang gán vào phòng |
| `created_at` | `string` (`date-time`) | Thời điểm tạo phòng (UTC ISO-8601) |
| `updated_at` | `string` (`date-time`) | Thời điểm cập nhật phòng gần nhất (UTC ISO-8601) |

---

## 4.1. Danh sách phòng trong ngôi nhà

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listRooms` |
| `Endpoint` | `GET /smarthome/api/v1/homes/{homeId}/rooms` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path & Query Parameters

| Vị trí | Tên | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :--- | :---: | :--- | :--- |
| Path | `homeId` | `integer` (`int64`) | Có | — | ID ngôi nhà |
| Query | `keyword` | `string` | Không | — | Tìm kiếm theo tên / mô tả phòng |
| Query | `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang |
| Query | `size` | `integer` (`int32`) | Không | `20` | Kích thước trang |
| Query | `sort` | `string` | Không | `id,asc` | Trường & chiều sắp xếp |

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "id": 1,
        "home_id": 1,
        "name": "Phòng Khách",
        "description": "Khu vực đặt Node A (Môi trường & Tiện nghi)",
        "device_count": 1,
        "created_at": "2026-12-15T06:00:00Z",
        "updated_at": "2026-12-15T06:00:00Z"
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T05:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh |
| :---: | :--- | :--- |
| `200` | OK | Thành công |
| `401` | Unauthorized | Thiếu / sai JWT |
| `403` | Forbidden | Không phải `ROLE_ADMIN` hoặc thành viên nhà |
| `404` | Not Found | Không tìm thấy `homeId` |

---

## 4.2. Chi tiết phòng theo ID

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `getRoom` |
| `Endpoint` | `GET /smarthome/api/v1/homes/{homeId}/rooms/{roomId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `homeId` | `integer` (`int64`) | Có | ID ngôi nhà |
| `roomId` | `integer` (`int64`) | Có | ID phòng |

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "id": 1,
    "home_id": 1,
    "name": "Phòng Khách",
    "description": "Khu vực đặt Node A (Môi trường & Tiện nghi)",
    "device_count": 1,
    "created_at": "2026-12-15T06:00:00Z",
    "updated_at": "2026-12-15T06:00:00Z"
  },
  "timestamp": "2026-12-20T05:02:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh |
| :---: | :--- | :--- |
| `200` | OK | Thành công |
| `401` | Unauthorized | Thiếu / sai JWT |
| `403` | Forbidden | Không có quyền truy cập nhà |
| `404` | Not Found | Không tìm thấy `homeId` hoặc `roomId` không thuộc `homeId` |

---

## 4.3. Tạo phòng mới

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createRoom` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/rooms` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

### Path Parameters

`homeId` (`int64`, bắt buộc).

### Request Body (`CreateRoomRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `name` | `string` | Có | `NotBlank`, max `120` | Tên phòng (duy nhất trong nhà) |
| `description` | `string` | Không | max `255` | Mô tả phòng |

**Ví dụ Request:**

```json
{
  "name": "Phòng Ngủ",
  "description": "Phòng ngủ tầng 2"
}
```

### Response thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Tạo phòng thành công",
  "code": 201,
  "data": {
    "id": 2,
    "home_id": 1,
    "name": "Phòng Ngủ",
    "description": "Phòng ngủ tầng 2",
    "device_count": 0,
    "created_at": "2026-12-20T05:05:00Z",
    "updated_at": "2026-12-20T05:05:00Z"
  },
  "timestamp": "2026-12-20T05:05:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Tạo phòng thành công | `Tạo phòng thành công` |
| `400` | Bad Request | Validation thất bại | `Sai định dạng: name: Room name is required` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` hoặc Home `ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy `homeId` | `Không tìm thấy Home với id: '99'` |
| `409` | Conflict | Trùng tên phòng trong cùng ngôi nhà | `Tên phòng 'Phòng Ngủ' đã tồn tại trong ngôi nhà này` |

---

## 4.4. Cập nhật toàn phần phòng

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateRoom` |
| `Endpoint` | `PUT /smarthome/api/v1/homes/{homeId}/rooms/{roomId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

### Request Body (`UpdateRoomRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `name` | `string` | Có | `NotBlank`, max `120` | Tên phòng mới |
| `description` | `string` | Không | max `255` | Mô tả mới (`null` hoặc rỗng để xóa mô tả) |

**Ví dụ Request:**

```json
{
  "name": "Phòng Khách Chính",
  "description": "Khu vực sinh hoạt chung tầng 1"
}
```

### Response thành công (`200 OK`)

`data`: `RoomResponse`.

```json
{
  "success": true,
  "message": "Cập nhật thông tin phòng thành công",
  "code": 200,
  "data": {
    "id": 1,
    "home_id": 1,
    "name": "Phòng Khách Chính",
    "description": "Khu vực sinh hoạt chung tầng 1",
    "device_count": 1,
    "created_at": "2026-12-15T06:00:00Z",
    "updated_at": "2026-12-20T05:10:00Z"
  },
  "timestamp": "2026-12-20T05:10:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

`200`, `400` (validation), `401`, `403`, `404` (home/room không tồn tại), `409` (trùng tên phòng).

---

## 4.5. Cập nhật từng phần phòng

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `patchRoom` |
| `Endpoint` | `PATCH /smarthome/api/v1/homes/{homeId}/rooms/{roomId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

### Request Body (`PatchRoomRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `name` | `string` | Không | `1..120`, không chỉ chứa khoảng trắng | Tên phòng mới |
| `description` | `string` | Không | max `255` | Mô tả mới |
| `clear_description` | `boolean` | Không | — | Đặt `true` để xóa mô tả về `null` |

**Ví dụ Request:**

```json
{
  "name": "Phòng Làm Việc",
  "clear_description": true
}
```

### Response thành công (`200 OK`)

`data`: `RoomResponse`.

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Cập nhật thành công | `Cập nhật thông tin phòng thành công` |
| `400` | Bad Request | `name` chỉ chứa khoảng trắng hoặc vượt giới hạn | `Tên phòng không được để trống` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không có quyền quản lý nhà | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy home/room | `Không tìm thấy Room với id: '99'` |
| `409` | Conflict | Trùng tên phòng trong nhà | `Tên phòng 'Phòng Làm Việc' đã tồn tại trong ngôi nhà này` |

---

## 4.6. Xóa phòng

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `deleteRoom` |
| `Endpoint` | `DELETE /smarthome/api/v1/homes/{homeId}/rooms/{roomId}` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xóa phòng khỏi ngôi nhà và tự động gỡ gán (`room_id = null`) khỏi các thiết bị đang đặt trong phòng đó.

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Xóa phòng thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T05:15:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

`200`, `401`, `403`, `404`.
