# Đặc tả API: Upload Gói Firmware OTA & Đính kèm `rpc-manifest.json`

> **Prefix chuẩn:** `/smarthome/api/v1`  
> **Endpoint duy nhất:** `POST /smarthome/api/v1/devices/ota`  
> **Quy chuẩn JSON:** `snake_case` xuyên suốt, lớp vỏ chuẩn `ApiResponse<T>` đồng nhất với [API_SPEC_AUTH_AND_DEVICE.md](API_SPEC_AUTH_AND_DEVICE.md).

---

## 1. Mục đích

Giao diện Web của **ThingsBoard CE** khi tạo gói OTA chỉ cho phép upload file nhị phân `.bin` và **không** hỗ trợ gắn `SERVER_SCOPE` attributes vào `OTA_PACKAGE`.

API `POST /smarthome/api/v1/devices/ota` giải quyết tập trung trong **1 lần gọi nguyên tử**:
1. Kiểm chứng cấu trúc & tham chiếu chéo của `rpc-manifest.json`, đồng thời tính `manifest_hash` (SHA-256).
2. Tự động tính mã băm `SHA-256` từ tệp nhị phân `firmware_file` (`.bin`).
3. Tạo bản ghi `OTA_PACKAGE` (`FIRMWARE`) trên ThingsBoard CE để lấy `otaPackageId`.
4. Upload nội dung `firmware_file` kèm checksum `SHA256` lên `OTA_PACKAGE/{otaPackageId}`.
5. Gắn toàn bộ `rpc_schema` cùng metadata (`manifest_hash`, `model_code`, `firmware_version`, `release_notes`) vào `SERVER_SCOPE` attributes của chính `OTA_PACKAGE/{otaPackageId}` đó.

> **Đảm bảo Rollback nguyên tử:** Nếu bước 4 hoặc bước 5 gặp bất kỳ lỗi nào, Backend tự động gọi `DELETE /api/otaPackage/{otaPackageId}` để xóa gói lỗi trên ThingsBoard CE, đảm bảo không bao giờ tồn tại gói OTA mồ côi hoặc thiếu `rpc_schema`.

Việc phân phối & cập nhật firmware xuống ESP32 tiếp tục sử dụng cơ chế **ThingsBoard Native OTA** sẵn có của ThingsBoard CE.

---

## 2. Sơ đồ Luồng Xử lý

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Kỹ sư Firmware / ROLE_ADMIN
    participant BE as Backend (DeviceOtaController)
    participant TB as ThingsBoard CE REST API

    Admin->>BE: POST /smarthome/api/v1/devices/ota (multipart/form-data)
    BE->>BE: Validate rpc_manifest + tính manifest_hash (SHA-256)
    BE->>BE: Tính checksum SHA-256 từ firmware_file (.bin)
    BE->>TB: Tra cứu DeviceProfileId theo model_code (tbProfileType)
    BE->>TB: POST /api/otaPackage (saveOtaPackageInfo)
    TB-->>BE: Trả về otaPackageId
    BE->>TB: POST /api/otaPackage/{otaPackageId} (saveOtaPackageData + SHA256)
    BE->>TB: POST /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/attributes/SERVER_SCOPE
    Note over BE,TB: Nếu bước upload .bin hoặc lưu SERVER_SCOPE lỗi → DELETE /api/otaPackage/{otaPackageId}
    BE-->>Admin: 201 Created ApiResponse<OtaPackageUploadResponse>
```

---

## 3. Chi tiết Endpoint

### `POST /smarthome/api/v1/devices/ota`

- **Auth:** `Bearer <accessToken>`
- **RBAC:** Chỉ `ROLE_ADMIN` (`403 Forbidden` với `ROLE_USER` kể cả Home `ADMIN`; `401 Unauthorized` nếu thiếu/sai token).
- **Content-Type:** `multipart/form-data`
- **Giới hạn dung lượng mặc định:** `firmware_file <= 4 MB` (`smarthome.ota.max-firmware-size-bytes`), `rpc_manifest <= 256 KB` (`smarthome.ota.max-manifest-size-bytes`).

#### Các trường `multipart/form-data`

| Trường | Loại | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `firmware_file` | `file` | Có | Tệp nhị phân firmware ESP32 (thường có đuôi `.bin`). |
| `rpc_manifest` | `file` | Có | Tệp JSON tuân thủ [rpc-manifest.schema.json](schemas/rpc-manifest.schema.json). `model_code`, `title` (`firmware_title`) và `version` (`firmware_version`) được trích xuất trực tiếp từ khối `identity` để chống lệch version. |
| `tag` | `string` | Không | Nhãn phụ lưu kèm trong `SERVER_SCOPE` (tùy chọn). |
| `release_notes` | `string` | Không | Ghi chú thay đổi của bản phát hành, lưu kèm trong `SERVER_SCOPE`. |

#### Ví dụ `cURL`

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/devices/ota" \
  -H "Authorization: Bearer <ROLE_ADMIN_ACCESS_TOKEN>" \
  -F "firmware_file=@./firmware.bin;type=application/octet-stream" \
  -F "rpc_manifest=@./docs/schemas/examples/env-node-v1.rpc-manifest.json;type=application/json" \
  -F "tag=stable" \
  -F "release_notes=Phát hành baseline ENV_NODE_V1 v1.0.0 kèm RPC & SDUI manifest"
```

#### Response Thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Tải lên gói firmware OTA và đính kèm rpc-manifest thành công",
  "code": 201,
  "data": {
    "ota_package_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "device_profile_id": "2c8a4b10-1234-11f1-8abc-0242ac120001",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "title": "smarthome-env-node",
    "version": "1.0.0",
    "tag": "smarthome-env-node 1.0.0",
    "file_name": "firmware.bin",
    "data_size": 918432,
    "checksum_algorithm": "SHA256",
    "checksum_sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    "manifest_hash": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
    "release_notes": "Phát hành baseline ENV_NODE_V1 v1.0.0 kèm RPC & SDUI manifest",
    "created_at": "2026-12-21T00:10:00Z"
  },
  "timestamp": "2026-12-21T00:10:00Z"
}
```

#### Dữ liệu ghi vào `SERVER_SCOPE` của `OTA_PACKAGE/{otaPackageId}` trên ThingsBoard CE

```json
{
  "rpc_schema": { "...": "Toàn bộ nội dung rpc-manifest.json đã validate" },
  "manifest_hash": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
  "model_code": "ENV_NODE_V1",
  "firmware_version": "1.0.0",
  "uploaded_at": "2026-12-21T00:10:00Z",
  "release_notes": "Phát hành baseline ENV_NODE_V1 v1.0.0 kèm RPC & SDUI manifest"
}
```

#### Bảng Mã Lỗi HTTP

| HTTP Code | Tình huống phát sinh |
| :---: | :--- |
| `400` | Thiếu/rỗng `firmware_file` hoặc `rpc_manifest`; vượt ngưỡng dung lượng; JSON sai cú pháp; sai `schema_version`/SemVer; `model_code` không hỗ trợ; `device_type` lệch với `allowedModels`; lỗi tham chiếu chéo giữa `sdui` / `rpc_methods` / `data_sources`; không tìm thấy `DeviceProfile` tương ứng trên ThingsBoard CE. |
| `401` | Thiếu hoặc hết hạn JWT `access_token`. |
| `403` | Tài khoản không có quyền `ROLE_ADMIN`. |
| `409` | Gói OTA với cùng `(deviceProfileId, title, version)` đã tồn tại trên ThingsBoard CE. |
| `500` | Lỗi gọi ThingsBoard CE ở bước tạo gói, upload binary hoặc lưu `SERVER_SCOPE` (đã kích hoạt rollback `DELETE /api/otaPackage/{otaPackageId}`). |

---

## 4. Kiểm chứng thủ công trên ThingsBoard CE

Sau khi gọi `POST /smarthome/api/v1/devices/ota` thành công, có thể kiểm tra trực tiếp trên ThingsBoard CE:
1. Mở giao diện ThingsBoard CE → **OTA updates** → xác nhận gói mới có đúng `Title`, `Version`, `Checksum (SHA256)` và kích thước file.
2. Gọi API ThingsBoard:
   ```http
   GET /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/values/attributes/SERVER_SCOPE
   ```
   Xác nhận trả về đầy đủ các khóa `rpc_schema`, `manifest_hash`, `model_code`, `firmware_version`.
