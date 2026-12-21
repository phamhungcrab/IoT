# 08. Phát hành Gói Firmware OTA (Device OTA)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Device OTA`
> **Controller:** `DeviceOtaController.java`
> **Base Path:** `/smarthome/api/v1/devices`
> **Security:** `bearerAuth` (`ROLE_ADMIN`)
> **Số lượng API:** 1

Tài liệu mô tả API tải gói firmware `.bin` kèm tệp đặc tả `rpc-manifest.json` lên ThingsBoard CE (`OTA_PACKAGE`) và lưu manifest chuẩn hóa vào `SERVER_SCOPE` attributes để phục vụ điều khiển RPC & giao diện động SDUI.

---

## 8.1. Tải lên gói firmware OTA kèm `rpc-manifest.json`

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `uploadOtaPackage` |
| `Tag` | `Device OTA` |
| `Endpoint` | `POST /smarthome/api/v1/devices/ota` |
| `Security` | `bearerAuth` (`ROLE_ADMIN`) |
| `Content-Type` | `multipart/form-data` |
| `Success Status` | `201 Created` (`code: 201`) |

### Headers

| Chiều | Header | Bắt buộc | Ví dụ |
| :--- | :--- | :---: | :--- |
| Request | `Authorization` | Có | `Bearer <admin_access_token>` |
| Request | `Content-Type` | Có | `multipart/form-data; boundary=...` |
| Response | `Content-Type`, `X-Request-Id`, `X-Trace-Id` | Có | `application/json` |

### Multipart Parts & Form/Query Parameters

> [!NOTE]
> Giới hạn tầng Spring Servlet Multipart (`application.yml`): `max-file-size: 10MB`, `max-request-size: 20MB`.
> Giới hạn nghiệp vụ chặt hơn (`smarthome.ota.*`): `firmware_file` ≤ **`4,194,304 bytes` (4 MB)**, `rpc_manifest` ≤ **`262,144 bytes` (256 KB)**.

| Vị trí | Tên | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :--- | :---: | :--- | :--- |
| Part | `firmware_file` | `string` (`binary`) | **Có** | Không rỗng, ≤ `4,194,304` bytes | Tệp nhị phân firmware (`.bin`) |
| Part | `rpc_manifest` | `string` (`binary`) | **Có** | Không rỗng, ≤ `262,144` bytes | Tệp JSON `rpc-manifest.json` hợp lệ |
| Query/Form | `tag` | `string` | Không | — | Nhãn phát hành (vd: `stable`, `beta`) |
| Query/Form | `release_notes` | `string` | Không | — | Ghi chú thay đổi của bản phát hành |

**Ví dụ Request (`curl`):**

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/devices/ota" \
  -H "Authorization: Bearer <ADMIN_ACCESS_TOKEN>" \
  -F "firmware_file=@env-node-v1.0.0.bin" \
  -F "rpc_manifest=@env-node-v1.rpc-manifest.json" \
  -F "tag=stable" \
  -F "release_notes=Phát hành bản đầu tiên hỗ trợ điều khiển đèn/quạt và ngưỡng hysteresis"
```

### Response Data Schema (`OtaPackageUploadResponse`)

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `ota_package_id` | `string` (UUID) | UUID gói OTA tạo trên ThingsBoard CE |
| `device_profile_id` | `string` (UUID) | UUID Device Profile tương ứng với `model_code` |
| `model_code` | `string` | Mã dòng thiết bị (từ `identity.model_code` trong manifest) |
| `device_type` | `DeviceType` | Loại thiết bị ánh xạ từ cấu hình `allowedModels` |
| `title` | `string` | Tên firmware (`identity.firmware_title`) |
| `version` | `string` | Phiên bản firmware (`identity.firmware_version`) |
| `tag` | `string \| null` | Nhãn phát hành |
| `file_name` | `string` | Tên file đã chuẩn hóa an toàn (sanitize) |
| `data_size` | `integer` (`int64`) | Kích thước file firmware (bytes) |
| `checksum_algorithm` | `string` | Thuật toán checksum (`SHA256`) |
| `checksum_sha256` | `string` | Chuỗi hex SHA-256 của file firmware |
| `manifest_hash` | `string` | Chuỗi hex SHA-256 của canonical `rpc-manifest.json` |
| `release_notes` | `string \| null` | Ghi chú phát hành |
| `created_at` | `string` (`date-time`) | Thời điểm tạo gói OTA (UTC ISO-8601) |

### Response thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Tải lên gói firmware OTA và đính kèm rpc-manifest thành công",
  "code": 201,
  "data": {
    "ota_package_id": "8e1f2a30-4567-11f1-8abc-0242ac120002",
    "device_profile_id": "1a2b3c4d-1234-11f1-8abc-0242ac120002",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "title": "smarthome-env-node",
    "version": "1.0.0",
    "tag": "stable",
    "file_name": "env-node-v1.0.0.bin",
    "data_size": 842160,
    "checksum_algorithm": "SHA256",
    "checksum_sha256": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
    "manifest_hash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    "release_notes": "Phát hành bản đầu tiên hỗ trợ điều khiển đèn/quạt và ngưỡng hysteresis",
    "created_at": "2026-12-20T09:00:00Z"
  },
  "timestamp": "2026-12-20T09:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Upload OTA & gắn manifest thành công | `Tải lên gói firmware OTA và đính kèm rpc-manifest thành công` |
| `400` | Bad Request | Thiếu file / vượt dung lượng; JSON manifest lỗi; sai schema; `device_type` không khớp cấu hình `model_code`; không tìm thấy Device Profile trên ThingsBoard | `Tệp firmware vượt quá dung lượng cho phép (4194304 bytes)` / `Cấu trúc rpc-manifest.json không hợp lệ: ...` / `Không tìm thấy Device Profile 'ENV_NODE_V1' trên ThingsBoard CE` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `409` | Conflict | Gói OTA cùng `(title, version)` đã tồn tại trên ThingsBoard CE | `Gói OTA 'smarthome-env-node' phiên bản '1.0.0' đã tồn tại trên ThingsBoard CE` |
| `415` | Unsupported Media Type | Không phải `multipart/form-data` | `Định dạng Content-Type '...' không được hỗ trợ` |
| `500` | Internal Server Error | Lỗi upload lên ThingsBoard CE | `ThingsBoard OTA upload failed (HTTP 500): ...` |

---

## Tóm tắt cấu trúc `rpc-manifest.json`

Tệp `rpc-manifest.json` tuân thủ nghiêm ngặt schema (`additionalProperties: false` tại các đối tượng chính):

- `$schema`, `schema_version` (`"1.0"`)
- `identity`: `model_code`, `device_type`, `firmware_title`, `firmware_version`, `hardware_constraints`
- `ota_policy`: `mode`, `checksum_algorithm`, `reported_title_attr`, `reported_version_attr`, `state_key`, `error_key`
- `data_sources`: khai báo các trường `telemetry` và `attributes` (`client`, `shared`)
- `rpc_methods[]`: `method`, `aliases`, `visibility` (`public` / `internal`), `direction` (`two_way` / `one_way`), `min_role` (`MEMBER` / `ADMIN`), `timeout_ms`, `params_schema`, `cross_field_rules`, `response_schema`, `side_effects`
- `sdui`: cấu trúc giao diện động (`version`, `sections[]`, `components[]`)

Tài liệu chi tiết và JSON Schema chuẩn:
- [RPC_MANIFEST_AND_SDUI_SPEC.md](../RPC_MANIFEST_AND_SDUI_SPEC.md)
- [rpc-manifest.schema.json](../schemas/rpc-manifest.schema.json)
- Ví dụ thực tế: [env-node-v1.rpc-manifest.json](../schemas/examples/env-node-v1.rpc-manifest.json), [sec-node-v1.rpc-manifest.json](../schemas/examples/sec-node-v1.rpc-manifest.json)
