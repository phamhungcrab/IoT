# Đặc tả API: Quản lý Phòng trong Ngôi nhà (Room CRUD)

> **Prefix chuẩn:** `/smarthome/api/v1`  
> **Resource Base Path:** `/smarthome/api/v1/homes/{homeId}/rooms`  
> **Swagger UI:** `/swagger-ui.html` (OpenAPI JSON: `/v3/api-docs`, Tag: `Rooms`)  
> **Tài liệu liên quan:** [API_SPEC_USER_AND_HOME.md](API_SPEC_USER_AND_HOME.md), [API_SPEC_AUTH_AND_DEVICE.md](API_SPEC_AUTH_AND_DEVICE.md)

---

## 1. Quy ước Chung

> **Quy ước JSON:** Toàn bộ thuộc tính JSON trong Request Body và Response Body đều sử dụng chuẩn **`snake_case`** (ví dụ: `home_id`, `device_count`, `clear_description`, `created_at`, `updated_at`). Các URL Query Parameters (`keyword`, `page`, `size`, `sort`) giữ nguyên theo quy ước phân trang của Spring Data.

### 1.1. Headers Chuẩn

| Header            | Bắt buộc                 | Giá trị / Mô tả                                                     |
| :---------------- | :----------------------- | :------------------------------------------------------------------ |
| `Content-Type`    | Với `POST`/`PUT`/`PATCH` | `application/json`                                                  |
| `Authorization`   | Bắt buộc mọi endpoint    | `Bearer <accessToken>`                                              |
| `Accept-Language` | Tùy chọn (mặc định `vi`) | `vi` hoặc `en` (Backend trả thông báo lỗi/thành công theo ngôn ngữ) |
| `X-Request-Id`    | Tùy chọn                 | Chuỗi UUID/ID theo dõi request trong log tập trung                  |

### 1.2. Định dạng Response Chuẩn (`ApiResponse<T>` & `PageResponse<T>`)

**Thành công (`200 OK` / `201 Created`):**

```json
{
  "success": true,
  "message": "Tạo phòng thành công",
  "code": 201,
  "data": {
    "id": 3,
    "home_id": 1,
    "name": "Phòng Ngủ",
    "description": "Phòng ngủ tầng 2",
    "device_count": 0,
    "created_at": "2026-12-15T06:30:00Z",
    "updated_at": "2026-12-15T06:30:00Z"
  },
  "timestamp": "2026-12-15T06:30:00Z"
}
```

**Danh sách phân trang (`PageResponse<RoomResponse>` trong `data`):**

```json
{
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
}
```

**Lỗi (`4xx` / `5xx`):**

```json
{
  "success": false,
  "code": 409,
  "data": null,
  "error": "Tên phòng 'Phòng Khách' đã tồn tại trong ngôi nhà này",
  "trace_id": "0123456789abcdef0123456789abcdef",
  "timestamp": "2026-12-15T06:31:00Z"
}
```

### 1.3. Bảng Mã Lỗi HTTP

| HTTP Code | Ý nghĩa               | Trường hợp phát sinh                                                                                                          |
| :-------: | :-------------------- | :---------------------------------------------------------------------------------------------------------------------------- |
|   `200`   | OK                    | Lấy danh sách, xem chi tiết, cập nhật (`PUT`/`PATCH`), hoặc xóa phòng thành công                                              |
|   `201`   | Created               | Tạo phòng mới trong ngôi nhà thành công                                                                                       |
|   `400`   | Bad Request           | Lỗi validation DTO (`name` rỗng/quá 120 ký tự, `description` quá 255 ký tự), `PATCH` truyền `name` chỉ gồm khoảng trắng       |
|   `401`   | Unauthorized          | Thiếu, sai hoặc hết hạn Bearer JWT                                                                                            |
|   `403`   | Forbidden             | User ngoài nhà truy cập phòng; hoặc `HomeRole.MEMBER` gọi `POST`/`PUT`/`PATCH`/`DELETE`                                       |
|   `404`   | Not Found             | `homeId` không tồn tại, hoặc `roomId` không tồn tại / không thuộc `homeId` đang truy vấn                                      |
|   `409`   | Conflict              | Tên phòng bị trùng trong cùng một `homeId` (không phân biệt hoa/thường sau khi `trim`)                                        |
|   `500`   | Internal Server Error | Lỗi hệ thống không mong muốn                                                                                                  |

---

## 2. Phân quyền RBAC 2 tầng & Luồng Xử lý

### 2.1. Ma trận Phân quyền

| Method | Endpoint                                           | `ROLE_ADMIN` | Home `ADMIN` | Home `MEMBER`   | User ngoài nhà  | Chưa đăng nhập     |
| :----- | :------------------------------------------------- | :----------: | :----------: | :-------------: | :-------------: | :----------------: |
| `GET`  | `/smarthome/api/v1/homes/{homeId}/rooms`           |    `200`     |    `200`     |      `200`      | `403 Forbidden` | `401 Unauthorized` |
| `GET`  | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}`  |    `200`     |    `200`     |      `200`      | `403 Forbidden` | `401 Unauthorized` |
| `POST` | `/smarthome/api/v1/homes/{homeId}/rooms`           |    `201`     |    `201`     | `403 Forbidden` | `403 Forbidden` | `401 Unauthorized` |
| `PUT`  | `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}`  |    `200`     |    `200`     | `403 Forbidden` | `403 Forbidden` | `401 Unauthorized` |
| `PATCH`| `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}`  |    `200`     |    `200`     | `403 Forbidden` | `403 Forbidden` | `401 Unauthorized` |
| `DELETE`| `/smarthome/api/v1/homes/{homeId}/rooms/{roomId}` |    `200`     |    `200`     | `403 Forbidden` | `403 Forbidden` | `401 Unauthorized` |

> **Lưu ý cô lập theo ngôi nhà:** Nếu `homeId` không tồn tại trong hệ thống, cả `ROLE_ADMIN` lẫn user ngoài nhà đều nhận `404 Not Found` (`Home not found`). Nếu `roomId` tồn tại ở Nhà B nhưng gọi qua `/homes/{homeA}/rooms/{roomId}`, Backend trả về `404 Not Found` (`Room not found`) để ngăn rò rỉ thông tin chéo nhà.

### 2.2. Sơ đồ Luồng Tạo & Xóa Phòng

```mermaid
sequenceDiagram
    participant App as Android / Client
    participant Ctrl as RoomController
    participant Perm as HomePermissionService
    participant Svc as RoomService
    participant DB as PostgreSQL (rooms, devices)

    App->>Ctrl: POST /smarthome/api/v1/homes/{homeId}/rooms
    Ctrl->>Perm: @PreAuthorize (ROLE_ADMIN or Home ADMIN)
    Perm-->>Ctrl: Allowed
    Ctrl->>Svc: createRoom(homeId, request)
    Svc->>DB: Kiểm tra home tồn tại & không trùng LOWER(name) trong homeId
    Svc->>DB: INSERT INTO rooms (home_id, name, description, created_at, updated_at)
    Svc-->>App: 201 Created ApiResponse<RoomResponse>

    App->>Ctrl: DELETE /smarthome/api/v1/homes/{homeId}/rooms/{roomId}
    Ctrl->>Perm: @PreAuthorize (ROLE_ADMIN or Home ADMIN)
    Perm-->>Ctrl: Allowed
    Ctrl->>Svc: deleteRoom(homeId, roomId)
    Svc->>DB: Kiểm tra room thuộc homeId
    Svc->>DB: UPDATE devices SET room_id = NULL WHERE room_id = :roomId
    Svc->>DB: DELETE FROM rooms WHERE id = :roomId
    Svc-->>App: 200 OK ApiResponse<Void>
```

---

## 3. Chi tiết Endpoints (`/smarthome/api/v1/homes/{homeId}/rooms`)

### 3.1. `GET /smarthome/api/v1/homes/{homeId}/rooms`

- **Mô tả:** Lấy danh sách phòng thuộc ngôi nhà `homeId`, hỗ trợ phân trang, sắp xếp và tìm kiếm theo từ khóa (`name` hoặc `description`). Mỗi phần tử trả kèm `device_count` (số lượng thiết bị hiện đang gán vào phòng).
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN`, Home `ADMIN`, hoặc Home `MEMBER`)
- **Path Parameters:**
  - `homeId` (`long`, bắt buộc): ID ngôi nhà
- **Query Parameters:**

| Tham số   | Kiểu     | Mặc định | Mô tả                                                             |
| :-------- | :------- | :------- | :---------------------------------------------------------------- |
| `keyword` | `string` | `null`   | Từ khóa tìm kiếm không phân biệt hoa/thường theo `name`/`description` |
| `page`    | `int`    | `0`      | Chỉ số trang (bắt đầu từ `0`)                                     |
| `size`    | `int`    | `20`     | Số bản ghi mỗi trang                                              |
| `sort`    | `string` | `id,asc` | Trường và chiều sắp xếp (ví dụ: `id,asc`, `name,asc`, `createdAt,desc`) |

- **Ví dụ `curl`:**

```bash
curl -X GET "http://localhost:8090/smarthome/api/v1/homes/1/rooms?keyword=khách&page=0&size=20&sort=id,asc" \
  -H "Authorization: Bearer <accessToken>"
```

- **Response (`200 OK`):**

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
  "timestamp": "2026-12-15T06:30:00Z"
}
```

- **Lỗi thường gặp:** `401 Unauthorized`, `403 Forbidden` (user ngoài nhà), `404 Not Found` (`homeId` không tồn tại).

---

### 3.2. `GET /smarthome/api/v1/homes/{homeId}/rooms/{roomId}`

- **Mô tả:** Lấy thông tin chi tiết một phòng trong ngôi nhà `homeId`.
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN`, Home `ADMIN`, hoặc Home `MEMBER`)
- **Path Parameters:**
  - `homeId` (`long`, bắt buộc): ID ngôi nhà
  - `roomId` (`long`, bắt buộc): ID phòng
- **Ví dụ `curl`:**

```bash
curl -X GET "http://localhost:8090/smarthome/api/v1/homes/1/rooms/1" \
  -H "Authorization: Bearer <accessToken>"
```

- **Response (`200 OK`):**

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
  "timestamp": "2026-12-15T06:30:00Z"
}
```

- **Lỗi thường gặp:** `401 Unauthorized`, `403 Forbidden`, `404 Not Found` (`homeId` không tồn tại, hoặc `roomId` không tồn tại / thuộc ngôi nhà khác).

---

### 3.3. `POST /smarthome/api/v1/homes/{homeId}/rooms`

- **Mô tả:** Tạo phòng mới trong ngôi nhà `homeId`.
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `HomeRole.ADMIN` của `homeId`)
- **Request Body (`CreateRoomRequest`):**

| Trường        | Kiểu     | Bắt buộc | Quy tắc Validation                                                                   |
| :------------ | :------- | :------: | :----------------------------------------------------------------------------------- |
| `name`        | `string` |    Có    | Không rỗng (`@NotBlank`), tối đa 120 ký tự, tự động `trim()`, duy nhất trong `homeId` (ignore-case) |
| `description` | `string` |  Không   | Tối đa 255 ký tự; tự động `trim()`, nếu chỉ chứa khoảng trắng được chuẩn hóa thành `null` |

- **Request Example:**

```json
{
  "name": "Phòng Ngủ",
  "description": "Phòng ngủ tầng 2"
}
```

- **Ví dụ `curl`:**

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/homes/1/rooms" \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"name":"Phòng Ngủ","description":"Phòng ngủ tầng 2"}'
```

- **Response (`201 Created`):**

```json
{
  "success": true,
  "message": "Tạo phòng thành công",
  "code": 201,
  "data": {
    "id": 3,
    "home_id": 1,
    "name": "Phòng Ngủ",
    "description": "Phòng ngủ tầng 2",
    "device_count": 0,
    "created_at": "2026-12-15T06:32:00Z",
    "updated_at": "2026-12-15T06:32:00Z"
  },
  "timestamp": "2026-12-15T06:32:00Z"
}
```

- **Lỗi thường gặp:** `400 Bad Request` (`name` rỗng hoặc vượt 120 ký tự), `403 Forbidden` (Home `MEMBER` hoặc user ngoài nhà), `404 Not Found` (`homeId` không tồn tại), `409 Conflict` (tên phòng đã tồn tại trong `homeId`).

---

### 3.4. `PUT /smarthome/api/v1/homes/{homeId}/rooms/{roomId}`

- **Mô tả:** Cập nhật **toàn phần** thông tin phòng (`name` bắt buộc; `description` bị ghi đè — nếu bỏ qua hoặc truyền `null`/chuỗi rỗng thì `description` được đặt về `null`).
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `HomeRole.ADMIN` của `homeId`)
- **Request Body (`UpdateRoomRequest`):**

| Trường        | Kiểu     | Bắt buộc | Quy tắc Validation                                                  |
| :------------ | :------- | :------: | :------------------------------------------------------------------ |
| `name`        | `string` |    Có    | Không rỗng (`@NotBlank`), tối đa 120 ký tự, duy nhất trong `homeId` |
| `description` | `string` |  Không   | Tối đa 255 ký tự (truyền `null` hoặc không gửi để xóa mô tả)        |

- **Request Example:**

```json
{
  "name": "Phòng Khách Chính",
  "description": "Khu vực sinh hoạt chung tầng 1"
}
```

- **Response (`200 OK`):**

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
    "updated_at": "2026-12-15T06:35:00Z"
  },
  "timestamp": "2026-12-15T06:35:00Z"
}
```

- **Lỗi thường gặp:** `400 Bad Request`, `403 Forbidden`, `404 Not Found` (`homeId` hoặc `roomId` không tồn tại/khác nhà), `409 Conflict` (trùng tên với phòng khác trong cùng nhà).

---

### 3.5. `PATCH /smarthome/api/v1/homes/{homeId}/rooms/{roomId}`

- **Mô tả:** Cập nhật **từng phần** thông tin phòng. Các trường không gửi trong payload sẽ được giữ nguyên giá trị hiện tại.
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `HomeRole.ADMIN` của `homeId`)
- **Request Body (`PatchRoomRequest`):**

| Trường              | Kiểu      | Bắt buộc | Quy tắc Validation / Hành vi                                                                  |
| :------------------ | :-------- | :------: | :-------------------------------------------------------------------------------------------- |
| `name`              | `string`  |  Không   | Độ dài `1..120` ký tự; nếu gửi phải không chỉ gồm khoảng trắng (`400 Bad Request`) và không trùng phòng khác (`409`) |
| `description`       | `string`  |  Không   | Tối đa 255 ký tự; tự động `trim()`                                                            |
| `clear_description` | `boolean` |  Không   | Đặt `true` để xóa `description` về `null` (ưu tiên hơn trường `description` nếu gửi đồng thời) |

- **Request Example (chỉ đổi tên):**

```json
{
  "name": "Phòng Làm Việc"
}
```

- **Request Example (xóa mô tả):**

```json
{
  "clear_description": true
}
```

- **Response (`200 OK`):** Trả cùng cấu trúc `ApiResponse<RoomResponse>`.
- **Lỗi thường gặp:** `400 Bad Request` (`name` rỗng hoặc toàn khoảng trắng), `403 Forbidden`, `404 Not Found`, `409 Conflict`.

---

### 3.6. `DELETE /smarthome/api/v1/homes/{homeId}/rooms/{roomId}`

- **Mô tả:** Xóa phòng khỏi ngôi nhà.
  - **Ảnh hưởng tới thiết bị (`devices`):** Mọi thiết bị đang gán vào `roomId` sẽ **không bị xóa** mà tự động được gỡ liên kết phòng (`room_id = null`), vẫn thuộc ngôi nhà `homeId` và vẫn giữ kết nối ThingsBoard.
- **Auth:** `Bearer <accessToken>` (`ROLE_ADMIN` hoặc `HomeRole.ADMIN` của `homeId`)
- **Ví dụ `curl`:**

```bash
curl -X DELETE "http://localhost:8090/smarthome/api/v1/homes/1/rooms/3" \
  -H "Authorization: Bearer <accessToken>"
```

- **Response (`200 OK`):**

```json
{
  "success": true,
  "message": "Xóa phòng thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-15T06:40:00Z"
}
```

- **Lỗi thường gặp:** `401 Unauthorized`, `403 Forbidden`, `404 Not Found` (`homeId` hoặc `roomId` không tồn tại / thuộc nhà khác).

---

## 4. Tích hợp với Home & Device API

1. **Đếm số phòng của ngôi nhà:** Các endpoint `GET /smarthome/api/v1/homes` và `GET /smarthome/api/v1/homes/{homeId}` trả trường `room_count` tự động phản ánh số phòng hiện có trong nhà.
2. **Lọc thiết bị theo phòng:** Client dùng `GET /smarthome/api/v1/devices?homeId={homeId}&roomId={roomId}` để lấy danh sách thiết bị thuộc một phòng cụ thể.
3. **Gán / đổi / gỡ phòng cho thiết bị:**
   - Khi ghép nối thiết bị mới (`POST /smarthome/api/v1/homes/{homeId}/devices/register-x509`), truyền `room_id` tùy chọn (bắt buộc thuộc cùng `homeId`, nếu sai nhà sẽ nhận `400 Bad Request`).
   - Sau khi thiết bị đã ghép nối, dùng `PUT /smarthome/api/v1/devices/{deviceId}` hoặc `PATCH /smarthome/api/v1/devices/{deviceId}` với `room_id` (hoặc `clear_room: true`) để chuyển phòng hoặc gỡ khỏi phòng.
   - Khi xóa phòng bằng `DELETE /smarthome/api/v1/homes/{homeId}/rooms/{roomId}`, các thiết bị thuộc phòng đó tự động chuyển về `room_id: null` (`room_name: null`).
