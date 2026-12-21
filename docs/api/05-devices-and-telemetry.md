# 05. Quản lý Thiết bị & Truy vấn Telemetry / Attributes (Devices)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Devices`
> **Controller:** `DeviceController.java`
> **Base Path:** `/smarthome/api/v1/devices`
> **Security:** `bearerAuth` (JWT bắt buộc cho toàn bộ endpoint)
> **Số lượng API:** 9 (6 API Quản lý thiết bị · 3 API Telemetry & Attributes)

> [!NOTE]
> Backend đã ngừng ghi dữ liệu time-series vào bảng `telemetry_records`. Mọi truy vấn lịch sử telemetry được đọc trực tiếp từ ThingsBoard CE REST API có lớp cache Redis ngắn hạn (`history-cache-ttl-seconds: 15s`, `attributes-cache-ttl-seconds: 30s`). Luồng nhận dữ liệu thời gian thực xem tại [10-websocket-realtime.md](10-websocket-realtime.md).

---

## Schemas dùng chung trong nhóm

### `DeviceResponse`

| Trường               | Kiểu OpenAPI                   | Mô tả                                                                       |
| :------------------- | :----------------------------- | :-------------------------------------------------------------------------- |
| `id`                 | `string` (UUID)                | ID thiết bị trong hệ thống SmartHome                                        |
| `home_id`            | `integer` (`int64`)            | ID ngôi nhà sở hữu                                                          |
| `room_id`            | `integer` (`int64`) \| `null`  | ID phòng đặt thiết bị                                                       |
| `room_name`          | `string \| null`               | Tên phòng đặt thiết bị                                                      |
| `name`               | `string`                       | Tên hiển thị thiết bị                                                       |
| `tb_device_id`       | `string` (UUID)                | ID thiết bị trên ThingsBoard CE                                             |
| `tb_device_name`     | `string`                       | Tên thiết bị trên ThingsBoard CE                                            |
| `serial_number`      | `string`                       | Số serial phần cứng (từ Subject CN chứng chỉ X.509)                         |
| `model_code`         | `string`                       | Mã dòng thiết bị (`ENV_NODE_V1`, `SEC_NODE_V1`, `SMART_SWITCH_1CH`, `TEST`) |
| `cert_serial_number` | `string`                       | Số serial chứng chỉ X.509 đang gắn                                          |
| `device_type`        | `DeviceType`                   | `ENVIRONMENT`, `SECURITY`, `SWITCH`, `TEST`, `OTHER`                        |
| `connection_status`  | `ConnectionStatus`             | `ONLINE` hoặc `OFFLINE`                                                     |
| `client_attributes`  | `object`                       | Snapshot client attributes gần nhất                                         |
| `latest_telemetry`   | `object`                       | Snapshot telemetry mới nhất                                                 |
| `last_telemetry_ts`  | `string \| null` (`date-time`) | Thời điểm telemetry gần nhất (UTC ISO-8601)                                 |
| `last_seen_at`       | `string \| null` (`date-time`) | Thời điểm thiết bị hoạt động gần nhất                                       |
| `provisioned_at`     | `string \| null` (`date-time`) | Thời điểm provision X.509                                                   |
| `created_at`         | `string` (`date-time`)         | Thời điểm tạo bản ghi                                                       |
| `updated_at`         | `string` (`date-time`)         | Thời điểm cập nhật bản ghi                                                  |

---

## A. Quản lý Thiết bị (6 API)

### 5.1. Danh sách thiết bị

| Thuộc tính       | Giá trị                                                                               |
| :--------------- | :------------------------------------------------------------------------------------ |
| `operationId`    | `listDevices`                                                                         |
| `Endpoint`       | `GET /smarthome/api/v1/devices`                                                       |
| `Phân quyền`     | `ROLE_ADMIN`; hoặc `ROLE_USER` (nếu có `home_id` thì phải là thành viên thuộc nhà đó) |
| `Success Status` | `200 OK` (`code: 200`)                                                                |

**Query Parameters:**

| Tên tham số         | Kiểu OpenAPI        | Bắt buộc | Mặc định | Mô tả                                                |
| :------------------ | :------------------ | :------: | :------- | :--------------------------------------------------- |
| `home_id`           | `integer` (`int64`) |  Không   | —        | Lọc theo ngôi nhà                                    |
| `room_id`           | `integer` (`int64`) |  Không   | —        | Lọc theo phòng                                       |
| `device_type`       | `DeviceType`        |  Không   | —        | `ENVIRONMENT`, `SECURITY`, `SWITCH`, `TEST`, `OTHER` |
| `connection_status` | `ConnectionStatus`  |  Không   | —        | `ONLINE`, `OFFLINE`                                  |
| `keyword`           | `string`            |  Không   | —        | Tìm theo tên, serial number hoặc model               |
| `page`              | `integer` (`int32`) |  Không   | `0`      | Chỉ số trang                                         |
| `size`              | `integer` (`int32`) |  Không   | `20`     | Kích thước trang                                     |
| `sort`              | `string`            |  Không   | `id,asc` | Trường & chiều sắp xếp                               |

**Response thành công (`200 OK`):** `data`: `PageResponse<DeviceResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "id": "550e8400-e29b-41d4-a716-446655440000",
        "home_id": 1,
        "room_id": 1,
        "room_name": "Phòng Khách",
        "name": "Cảm biến môi trường phòng khách",
        "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
        "tb_device_name": "SN-ENV-001",
        "serial_number": "SN-ENV-001",
        "model_code": "ENV_NODE_V1",
        "cert_serial_number": "4A2F9C01E8B3D712",
        "device_type": "ENVIRONMENT",
        "connection_status": "ONLINE",
        "client_attributes": { "firmware_version": "1.0.0" },
        "latest_telemetry": { "temperature_c": 27.5, "humidity_pct": 64.2 },
        "last_telemetry_ts": "2026-12-20T00:05:12Z",
        "last_seen_at": "2026-12-20T00:05:12Z",
        "provisioned_at": "2026-12-15T06:10:00Z",
        "created_at": "2026-12-15T06:10:00Z",
        "updated_at": "2026-12-20T00:05:12Z"
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T00:06:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (sai kiểu enum), `401`, `403` (không có quyền truy cập `home_id`).

---

### 5.2. Chi tiết thiết bị

| Thuộc tính       | Giá trị                                                                            |
| :--------------- | :--------------------------------------------------------------------------------- |
| `operationId`    | `getDevice`                                                                        |
| `Endpoint`       | `GET /smarthome/api/v1/devices/{deviceId}`                                         |
| `Phân quyền`     | `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa thiết bị (`@homePerm.canAccessDevice`) |
| `Success Status` | `200 OK` (`code: 200`)                                                             |

**Path Parameters:** `deviceId` (`string`, bắt buộc).

**Response thành công (`200 OK`):** `data`: `DeviceResponse`.

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404` (`Không tìm thấy Device với id: '...'`).

---

### 5.3. Cập nhật toàn phần thiết bị

| Thuộc tính       | Giá trị                                                                            |
| :--------------- | :--------------------------------------------------------------------------------- |
| `operationId`    | `updateDevice`                                                                     |
| `Endpoint`       | `PUT /smarthome/api/v1/devices/{deviceId}`                                         |
| `Phân quyền`     | `ROLE_ADMIN` hoặc Home `ADMIN` của nhà chứa thiết bị (`@homePerm.canManageDevice`) |
| `Content-Type`   | `application/json`                                                                 |
| `Success Status` | `200 OK` (`code: 200`)                                                             |

**Request Body (`UpdateDeviceRequest`):**

| Trường    | Kiểu OpenAPI        | Bắt buộc | Ràng buộc             | Mô tả                                          |
| :-------- | :------------------ | :------: | :-------------------- | :--------------------------------------------- |
| `name`    | `string`            |    Có    | `NotBlank`, max `120` | Tên thiết bị mới                               |
| `room_id` | `integer` (`int64`) |  Không   | Phải thuộc cùng nhà   | ID phòng đặt thiết bị (`null` để bỏ gán phòng) |

**Ví dụ Request:**

```json
{
  "name": "Node môi trường trung tâm",
  "room_id": 2
}
```

**Response thành công (`200 OK`):** `data`: `DeviceResponse`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Phòng {roomId} không thuộc ngôi nhà {homeId}` / validation), `401`, `403`, `404` (device hoặc room không tồn tại).

---

### 5.4. Cập nhật từng phần thiết bị

| Thuộc tính       | Giá trị                                      |
| :--------------- | :------------------------------------------- |
| `operationId`    | `patchDevice`                                |
| `Endpoint`       | `PATCH /smarthome/api/v1/devices/{deviceId}` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc Home `ADMIN`               |
| `Content-Type`   | `application/json`                           |
| `Success Status` | `200 OK` (`code: 200`)                       |

**Request Body (`PatchDeviceRequest`):**

| Trường       | Kiểu OpenAPI        | Bắt buộc | Ràng buộc           | Mô tả                                                   |
| :----------- | :------------------ | :------: | :------------------ | :------------------------------------------------------ |
| `name`       | `string`            |  Không   | `1..120`            | Tên mới của thiết bị                                    |
| `room_id`    | `integer` (`int64`) |  Không   | Phải thuộc cùng nhà | Phòng mới                                               |
| `clear_room` | `boolean`           |  Không   | —                   | Đặt `true` để gỡ thiết bị khỏi phòng (`room_id = null`) |

**Ví dụ Request:**

```json
{
  "clear_room": true
}
```

**Response thành công (`200 OK`):** `data`: `DeviceResponse`.

**Mã trạng thái HTTP & Lỗi:** `200`, `400`, `401`, `403`, `404`.

---

### 5.5. Xoay vòng ThingsBoard `ACCESS_TOKEN`

| Thuộc tính       | Giá trị                                                  |
| :--------------- | :------------------------------------------------------- |
| `operationId`    | `rotateDeviceToken`                                      |
| `Endpoint`       | `POST /smarthome/api/v1/devices/{deviceId}/rotate-token` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc Home `ADMIN`                           |
| `Success Status` | `200 OK` (`code: 200`)                                   |

**Mô tả nghiệp vụ:** Thu hồi `ACCESS_TOKEN` cũ và sinh token mới trên ThingsBoard CE cho thiết bị (dùng khi nghi lộ khóa MQTT). Từ chối nếu chứng chỉ X.509 của thiết bị đã bị thu hồi trong CRL.

**Response thành công (`200 OK`):** `data`: `RotateDeviceTokenResponse`.

```json
{
  "success": true,
  "message": "Cấp lại Access Token thiết bị thành công",
  "code": 200,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "mqtt_host": "localhost",
    "mqtt_port": 1883,
    "access_token": "TB_NEW_TOKEN_XYZ123",
    "rotated_at": "2026-12-20T06:00:00Z"
  },
  "timestamp": "2026-12-20T06:00:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403` (`Chứng chỉ của thiết bị '...' đã bị thu hồi` hoặc không có quyền), `404`, `500` (lỗi ThingsBoard API).

---

### 5.6. Unbind thiết bị khỏi nhà

| Thuộc tính       | Giá trị                                       |
| :--------------- | :-------------------------------------------- |
| `operationId`    | `deleteDevice`                                |
| `Endpoint`       | `DELETE /smarthome/api/v1/devices/{deviceId}` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc Home `ADMIN`                |
| `Success Status` | `200 OK` (`code: 200`)                        |

**Mô tả nghiệp vụ:** Gỡ thiết bị khỏi ngôi nhà và thu hồi `ACCESS_TOKEN` trên ThingsBoard CE.

**Response thành công (`200 OK`):**

```json
{
  "success": true,
  "message": "Xóa thiết bị thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T06:05:00Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`, `500` (lỗi ThingsBoard API).

---

## B. Truy vấn Telemetry & Attributes (3 API)

### 5.7. Lấy lịch sử Telemetry

| Thuộc tính       | Giá trị                                                      |
| :--------------- | :----------------------------------------------------------- |
| `operationId`    | `getTelemetryHistory`                                        |
| `Endpoint`       | `GET /smarthome/api/v1/devices/{deviceId}/telemetry/history` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa thiết bị         |
| `Success Status` | `200 OK` (`code: 200`)                                       |

**Mô tả nghiệp vụ:** Truy vấn dữ liệu time-series lịch sử trực tiếp từ ThingsBoard CE REST API (có cache Redis TTL `15s`).

**Path & Query Parameters:**

| Vị trí | Tên           | Kiểu OpenAPI                  | Bắt buộc | Mặc định | Mô tả                                                               |
| :----- | :------------ | :---------------------------- | :------: | :------- | :------------------------------------------------------------------ |
| Path   | `deviceId`    | `string`                      |    Có    | —        | ID thiết bị SmartHome                                               |
| Query  | `keys`        | `string`                      |  Không   | tất cả   | Danh sách key cách nhau dấu phẩy (vd: `temperature_c,humidity_pct`) |
| Query  | `start_ts`    | `string` (`offset-date-time`) |  **Có**  | —        | Mốc bắt đầu UTC ISO-8601, có thể có offset (`start_ts < end_ts`)    |
| Query  | `end_ts`      | `string` (`offset-date-time`) |  **Có**  | —        | Mốc kết thúc UTC ISO-8601, có thể có offset                         |
| Query  | `interval_ms` | `integer` (`int64`)           |  Không   | —        | Độ rộng bucket (ms), dùng khi `agg != NONE`                         |
| Query  | `agg`         | `string`                      |  Không   | `NONE`   | `NONE`, `MIN`, `MAX`, `AVG`, `SUM`, `COUNT`                         |
| Query  | `limit`       | `integer` (`int32`)           |  Không   | `500`    | Số điểm tối đa khi `agg = NONE` (max `1000`)                        |

**Ví dụ Request:**
`GET /smarthome/api/v1/devices/550e8400-e29b-41d4-a716-446655440000/telemetry/history?keys=temperature_c&start_ts=2026-12-19T00:00:00Z&end_ts=2026-12-20T00:00:00Z&agg=AVG&interval_ms=60000`

**Response thành công (`200 OK`):** `data`: `TelemetryHistoryResponse`.

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "start_ts": "2026-12-19T00:00:00Z",
    "end_ts": "2026-12-20T00:00:00Z",
    "agg": "AVG",
    "interval_ms": 60000,
    "series": {
      "temperature_c": [
        { "ts": "2026-12-19T00:01:00Z", "value": 26.8 },
        { "ts": "2026-12-19T00:02:00Z", "value": 27.1 }
      ]
    }
  },
  "timestamp": "2026-12-20T00:06:30Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`start_ts` ≥ `end_ts`, `limit > 1000`, `agg` không hợp lệ, thiếu `start_ts`/`end_ts`), `401`, `403`, `404`, `500` (lỗi ThingsBoard API).

---

### 5.8. Lấy Telemetry mới nhất

| Thuộc tính       | Giá trị                                                     |
| :--------------- | :---------------------------------------------------------- |
| `operationId`    | `getLatestTelemetry`                                        |
| `Endpoint`       | `GET /smarthome/api/v1/devices/{deviceId}/telemetry/latest` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa thiết bị        |
| `Success Status` | `200 OK` (`code: 200`)                                      |

**Path & Query Parameters:**

| Vị trí | Tên        | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả                                                                                                                                       |
| :----- | :--------- | :----------- | :------: | :------- | :------------------------------------------------------------------------------------------------------------------------------------------ |
| Path   | `deviceId` | `string`     |    Có    | —        | ID thiết bị SmartHome                                                                                                                       |
| Query  | `keys`     | `string`     |  Không   | tất cả   | Danh sách key cách nhau dấu phẩy                                                                                                            |
| Query  | `refresh`  | `boolean`    |  Không   | `false`  | `false`: đọc nhanh `device_latest_state` (`source=LOCAL_READ_MODEL`); `true`: gọi trực tiếp ThingsBoard REST API (`source=THINGSBOARD_API`) |

**Response thành công (`200 OK`):** `data`: `DeviceLatestTelemetryResponse`.

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "source": "LOCAL_READ_MODEL",
    "last_telemetry_ts": "2026-12-20T00:05:12Z",
    "values": {
      "temperature_c": 27.5,
      "humidity_pct": 64.2
    }
  },
  "timestamp": "2026-12-20T00:06:35Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `401`, `403`, `404`, `500` (khi `refresh=true` và ThingsBoard lỗi).

---

### 5.9. Lấy Attributes thiết bị từ ThingsBoard

| Thuộc tính       | Giá trị                                               |
| :--------------- | :---------------------------------------------------- |
| `operationId`    | `getDeviceAttributes`                                 |
| `Endpoint`       | `GET /smarthome/api/v1/devices/{deviceId}/attributes` |
| `Phân quyền`     | `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa thiết bị  |
| `Success Status` | `200 OK` (`code: 200`)                                |

**Mô tả nghiệp vụ:** Lấy thuộc tính thiết bị trên ThingsBoard CE theo scope (có cache Redis TTL `30s`).

**Path & Query Parameters:**

| Vị trí | Tên         | Kiểu OpenAPI | Bắt buộc | Mặc định       | Mô tả                                               |
| :----- | :---------- | :----------- | :------: | :------------- | :-------------------------------------------------- |
| Path   | `device_id` | `string`     |    Có    | —              | ID thiết bị SmartHome                               |
| Query  | `scope`     | `string`     |  Không   | `CLIENT_SCOPE` | `CLIENT_SCOPE`, `SERVER_SCOPE`, hoặc `SHARED_SCOPE` |
| Query  | `keys`      | `string`     |  Không   | tất cả         | Danh sách key cách nhau dấu phẩy                    |

**Response thành công (`200 OK`):** `data`: `DeviceAttributesResponse`.

```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "code": 200,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "scope": "SERVER_SCOPE",
    "attributes": {
      "active": true,
      "lastActivityTime": 1766164000000
    }
  },
  "timestamp": "2026-12-20T00:06:40Z"
}
```

**Mã trạng thái HTTP & Lỗi:** `200`, `400` (`Phạm vi attribute scope không được hỗ trợ: ...`), `401`, `403`, `404`, `500` (lỗi ThingsBoard API).
