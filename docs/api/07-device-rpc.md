# 07. Điều khiển Thiết bị qua RPC & Quản lý RPC Manifest (Device RPC)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Device RPC`
> **Controller:** `DeviceRpcController.java`
> **Base Path:** `/smarthome/api/v1/devices/rpc`
> **Security:** `bearerAuth` (JWT bắt buộc)
> **Số lượng API:** 4

Tài liệu mô tả API tra cứu danh sách RPC & cấu hình SDUI theo phiên bản firmware của thiết bị, gửi lệnh điều khiển RPC hai chiều/một chiều qua ThingsBoard CE (có kiểm định `params_schema`, `cross_field_rules`, `min_role` và ghi `control_logs`), cùng 2 API quản trị `rpc-manifest.json` cho gói OTA.

> [!NOTE]
> Vì Jackson cấu hình `property-naming-strategy: SNAKE_CASE`, toàn bộ Java `record` DTO trong module này đều được serialize sang JSON **`snake_case`** (`device_id`, `control_log_id`, `request_params`, `response_payload`, `latency_ms`, `executed_at`, `ota_package_id`, `device_profile_id`, `firmware_title`, `firmware_version`, `manifest_hash`, `rpc_schema`, `deleted_keys`, `deleted_at`, `release_notes`, `updated_at`).

---

## 7.1. Lấy danh sách RPC và cấu hình SDUI thiết bị hỗ trợ

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `getSupportedRpc` |
| `Endpoint` | `GET /smarthome/api/v1/devices/rpc/support` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa `device_id` |
| `Success Status` | `200 OK` (`code: 200`) |

**Query Parameters:**

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `device_id` | `string` | **Có** | ID thiết bị SmartHome |

**Ví dụ Request:**
`GET /smarthome/api/v1/devices/rpc/support?device_id=550e8400-e29b-41d4-a716-446655440000`

### Response thành công (`200 OK`)

`data`: `DeviceRpcSupportResponse` (có cache Redis `rpc:schema:{deviceId}`).

```json
{
  "success": true,
  "message": "Lấy danh sách RPC và cấu hình SDUI thành công",
  "code": 200,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "model_code": "ENV_NODE_V1",
    "ota_package_id": "8e1f2a30-4567-11f1-8abc-0242ac120002",
    "firmware_title": "smarthome-env-node",
    "firmware_version": "1.0.0",
    "manifest_hash": "a3f1c8d9...sha256...",
    "rpc_schema": {
      "schema_version": "1.0",
      "identity": {
        "model_code": "ENV_NODE_V1",
        "device_type": "ENVIRONMENT",
        "firmware_title": "smarthome-env-node",
        "firmware_version": "1.0.0"
      },
      "rpc_methods": [
        {
          "method": "setLamp",
          "aliases": ["setValue"],
          "visibility": "public",
          "direction": "two_way",
          "min_role": "MEMBER",
          "timeout_ms": 1800,
          "description": "Bật hoặc tắt đèn thủ công (tự động chuyển mode sang MANUAL).",
          "params_schema": {
            "type": "object",
            "required": ["enabled"],
            "additionalProperties": false,
            "properties": {
              "enabled": { "type": "boolean" }
            }
          }
        }
      ],
      "sdui": {
        "version": 1,
        "sections": [ "..." ]
      }
    }
  },
  "timestamp": "2026-12-20T08:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Thành công | `Lấy danh sách RPC và cấu hình SDUI thành công` |
| `400` | Bad Request | Thiếu query param `device_id` | `Sai định dạng: Required parameter 'device_id' is not present.` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không có quyền truy cập thiết bị | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy thiết bị hoặc thiết bị chưa có `rpc_schema` | `Không tìm thấy Device với id: '...'` / `Không tìm thấy rpc_schema cho thiết bị ...` |

---

## 7.2. Gửi lệnh điều khiển RPC tới thiết bị

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `sendRpcCommand` |
| `Endpoint` | `POST /smarthome/api/v1/devices/rpc/command` |
| `Phân quyền` | `ROLE_ADMIN` hoặc thành viên có quyền truy cập thiết bị; đồng thời phải thỏa `min_role` (`MEMBER` / `ADMIN`) khai báo trong `rpc_schema` của lệnh |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xác thực lệnh thuộc `rpc_schema`, chặn lệnh `visibility: internal`, kiểm tra `min_role`, validate `params` theo JSON Schema & `cross_field_rules`, chuyển tiếp sang ThingsBoard CE (timeout cấu hình tại `smarthome.thingsboard.rpc-timeout-ms`, mặc định `30000ms`), đồng thời lưu lịch sử vào bảng `control_logs`.

### Request Body (`RpcCommandRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `device_id` | `string` | Có | `NotBlank` | ID thiết bị SmartHome |
| `method` | `string` | Có | `NotBlank` | Tên phương thức RPC (hoặc `alias` hợp lệ) |
| `params` | `object` | Không | Theo `params_schema` của method | Tham số truyền cho lệnh RPC |

**Ví dụ Request:**

```json
{
  "device_id": "550e8400-e29b-41d4-a716-446655440000",
  "method": "setLamp",
  "params": {
    "enabled": true
  }
}
```

### Response thành công (`200 OK`)

`data`: `RpcCommandResponse`.

```json
{
  "success": true,
  "message": "Thực thi lệnh RPC thành công",
  "code": 200,
  "data": {
    "control_log_id": 108,
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "method": "setLamp",
    "status": "APPLIED",
    "request_params": {
      "enabled": true
    },
    "response_payload": {
      "success": true,
      "mode": "MANUAL",
      "lamp_on": true,
      "fan_on": false
    },
    "latency_ms": 142,
    "executed_at": "2026-12-20T08:02:10Z"
  },
  "timestamp": "2026-12-20T08:02:10Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Lệnh đã gửi thành công (`APPLIED` hoặc `REJECTED` từ thiết bị) | `Thực thi lệnh RPC thành công` |
| `400` | Bad Request | Method không được hỗ trợ, sai tham số `params_schema` hoặc vi phạm `cross_field_rules` | `Lệnh RPC 'foo' không được thiết bị này hỗ trợ` / `Tham số RPC không hợp lệ: ...` / `Vi phạm ràng buộc chéo tham số RPC: ...` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Method là `internal`, hoặc user không đủ `min_role` (vd: `MEMBER` gọi `setThresholds` yêu cầu `ADMIN`) | `Lệnh RPC 'getState' là lệnh nội bộ, không thể gọi từ bên ngoài` / `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy thiết bị hoặc `rpc_schema` | `Không tìm thấy rpc_schema cho thiết bị ...` |
| `408` | Request Timeout | Thiết bị không phản hồi trong thời gian chờ | `Lệnh RPC 'setLamp' hết thời gian chờ phản hồi từ thiết bị ...` |
| `502` | Bad Gateway | ThingsBoard upstream trả lỗi khi thực thi RPC | `Thực thi RPC qua ThingsBoard thất bại: ...` |

---

## 7.3. Cập nhật lại tệp `rpc-manifest.json` cho gói OTA đã tồn tại

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `updateRpcManifest` |
| `Endpoint` | `PUT /smarthome/api/v1/devices/rpc/manifest` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Content-Type` | `multipart/form-data` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xác thực cấu trúc `rpc-manifest.json`, cập nhật `SERVER_SCOPE` attributes trên `OTA_PACKAGE` tương ứng trên ThingsBoard CE và xóa cache Redis `rpc:schema:*` theo `model_code`.

### Multipart Parts & Query Parameters

| Vị trí | Tên | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :--- | :---: | :--- | :--- |
| Part | `rpc_manifest` | `string` (`binary`) | **Có** | Max `262,144` bytes (256 KB) | Tệp `rpc-manifest.json` hợp lệ theo JSON Schema |
| Query | `ota_package_id` | `string` (UUID) | Không | UUID hợp lệ | Nếu truyền, dùng để định vị trực tiếp gói OTA |
| Query | `tag` | `string` | Không | — | Nhãn phiên bản cập nhật kèm theo |
| Query | `release_notes` | `string` | Không | — | Ghi chú phát hành mới |

**Ví dụ `curl`:**

```bash
curl -X PUT "http://localhost:8090/smarthome/api/v1/devices/rpc/manifest?ota_package_id=8e1f2a30-4567-11f1-8abc-0242ac120002&tag=stable" \
  -H "Authorization: Bearer <ADMIN_ACCESS_TOKEN>" \
  -F "rpc_manifest=@env-node-v1.rpc-manifest.json"
```

### Response thành công (`200 OK`)

`data`: `RpcManifestUpdateResponse`.

```json
{
  "success": true,
  "message": "Cập nhật rpc-manifest thành công",
  "code": 200,
  "data": {
    "ota_package_id": "8e1f2a30-4567-11f1-8abc-0242ac120002",
    "device_profile_id": "1a2b3c4d-1234-11f1-8abc-0242ac120002",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "firmware_title": "smarthome-env-node",
    "firmware_version": "1.0.0",
    "manifest_hash": "b7e2f4a1...sha256...",
    "tag": "stable",
    "release_notes": "Bổ sung mô tả SDUI",
    "updated_at": "2026-12-20T08:10:00Z"
  },
  "timestamp": "2026-12-20T08:10:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Cập nhật thành công | `Cập nhật rpc-manifest thành công` |
| `400` | Bad Request | File trống/vượt 256KB, JSON sai, sai schema, `ota_package_id` sai UUID, sai `device_type`, không khớp identity, gói không phải `FIRMWARE` | `Cấu trúc rpc-manifest.json không hợp lệ: ...` / `Mã gói OTA '...' không đúng định dạng UUID` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy gói OTA | `Không tìm thấy gói OTA với mã '...' trên ThingsBoard CE` |
| `415` | Unsupported Media Type | Không phải `multipart/form-data` | `Định dạng Content-Type '...' không được hỗ trợ` |
| `500` | Internal Server Error | Lỗi ThingsBoard CE API | — |

---

## 7.4. Xóa `rpc_schema` và manifest attributes gắn trên gói OTA

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `deleteRpcManifest` |
| `Endpoint` | `DELETE /smarthome/api/v1/devices/rpc/manifest` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Xóa các attribute liên quan tới `rpc-manifest` khỏi `SERVER_SCOPE` của `OTA_PACKAGE` trên ThingsBoard CE và xóa cache Redis tương ứng.

### Query Parameters

Phải cung cấp **`ota_package_id`** HOẶC đầy đủ bộ 3 **`model_code` + `firmware_title` + `firmware_version`**.

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `ota_package_id` | `string` (UUID) | Không* | UUID gói OTA trên ThingsBoard CE |
| `model_code` | `string` | Không* | Mã dòng thiết bị (vd: `ENV_NODE_V1`) |
| `firmware_title` | `string` | Không* | Tên firmware (vd: `smarthome-env-node`) |
| `firmware_version` | `string` | Không* | Phiên bản firmware (vd: `1.0.0`) |

**Ví dụ Request:**
`DELETE /smarthome/api/v1/devices/rpc/manifest?model_code=ENV_NODE_V1&firmware_title=smarthome-env-node&firmware_version=1.0.0`

### Response thành công (`200 OK`)

`data`: `RpcManifestDeleteResponse`.

```json
{
  "success": true,
  "message": "Xóa rpc-manifest khỏi gói OTA thành công",
  "code": 200,
  "data": {
    "ota_package_id": "8e1f2a30-4567-11f1-8abc-0242ac120002",
    "device_profile_id": "1a2b3c4d-1234-11f1-8abc-0242ac120002",
    "model_code": "ENV_NODE_V1",
    "firmware_title": "smarthome-env-node",
    "firmware_version": "1.0.0",
    "deleted_keys": [
      "rpc_schema",
      "manifest_hash",
      "model_code"
    ],
    "deleted_at": "2026-12-20T08:15:00Z"
  },
  "timestamp": "2026-12-20T08:15:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Xóa thành công | `Xóa rpc-manifest khỏi gói OTA thành công` |
| `400` | Bad Request | Thiếu tham số định danh, `model_code` không hỗ trợ, `ota_package_id` sai UUID, gói không phải `FIRMWARE` | `Vui lòng cung cấp ota_package_id hoặc đầy đủ model_code, firmware_title và firmware_version` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy gói OTA hoặc gói hiện không có `rpc-manifest` | `Gói OTA '...' hiện không có rpc-manifest nào được gắn` |
| `500` | Internal Server Error | Lỗi ThingsBoard CE API | — |
