# Đặc tả API: Quản lý Gói Firmware OTA & `rpc-manifest.json`

> **Prefix chuẩn:** `/smarthome/api/v1`  
> **Các Endpoint:**
> - `POST /smarthome/api/v1/devices/ota` — Upload gói firmware `.bin` mới kèm `rpc-manifest.json`
> - `PUT /smarthome/api/v1/devices/rpc/manifest` — Cập nhật lại `rpc-manifest.json` mà không cần upload lại firmware
> - `DELETE /smarthome/api/v1/devices/rpc/manifest` — Gỡ bỏ `rpc_schema` và manifest attributes khỏi gói `OTA_PACKAGE` mà không xóa firmware  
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

---

## 5. `PUT /smarthome/api/v1/devices/rpc/manifest` — Cập nhật `rpc-manifest.json` không cần upload lại firmware

Cho phép `ROLE_ADMIN` cập nhật lại `SERVER_SCOPE` attributes (`rpc_schema`, `manifest_hash`, `model_code`, `firmware_version`, `manifest_updated_at`, và tùy chọn `release_tag`, `release_notes`) trên một gói `OTA_PACKAGE` (`type = FIRMWARE`) đã tồn tại mà **không chạm vào tệp nhị phân `.bin`**. Sau khi ghi thành công lên ThingsBoard CE, Backend **xóa ngay cache Redis `rpc:schema:{deviceId}`** cho toàn bộ thiết bị thuộc `identity.model_code`.

> **Bảo toàn dữ liệu:** Không ghi đè `uploaded_at` ban đầu, không xóa `OTA_PACKAGE` nếu gặp lỗi khi gọi ThingsBoard.

### Sơ đồ Luồng Xử lý

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Kỹ sư Firmware / ROLE_ADMIN
    participant BE as Backend (DeviceRpcController)
    participant TB as ThingsBoard CE REST API
    participant DB as PostgreSQL (devices)
    participant Redis as Redis Cache

    Admin->>BE: PUT /smarthome/api/v1/devices/rpc/manifest (multipart/form-data)
    BE->>BE: Validate rpc_manifest + tính manifest_hash (SHA-256)
    alt Có ota_package_id
        BE->>TB: GET /api/otaPackage/info/{otaPackageId}
        BE->>BE: Đối chiếu type=FIRMWARE, deviceProfileId, title, version
    else Không có ota_package_id
        BE->>TB: Tra cứu DeviceProfileId theo model_code
        BE->>TB: Phân trang GET /api/otaPackages/{deviceProfileId}/FIRMWARE tìm khớp chính xác (title, version)
    end
    BE->>TB: POST /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/attributes/SERVER_SCOPE
    BE->>DB: SELECT id FROM devices WHERE model_code = ?
    BE->>Redis: DEL rpc:schema:{deviceId}...
    BE-->>Admin: 200 OK ApiResponse<RpcManifestUpdateResponse>
```

### Chi tiết Endpoint

- **Auth:** `Bearer <accessToken>`
- **RBAC:** Chỉ `ROLE_ADMIN` (`403 Forbidden` với `ROLE_USER`; `401 Unauthorized` nếu thiếu/sai token).
- **Content-Type:** `multipart/form-data`
- **Giới hạn dung lượng:** `rpc_manifest <= 256 KB` (`smarthome.ota.max-manifest-size-bytes`).

#### Các trường `multipart/form-data`

| Trường | Loại | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `rpc_manifest` | `file` | Có | Tệp JSON tuân thủ [rpc-manifest.schema.json](schemas/rpc-manifest.schema.json). |
| `ota_package_id` | `string` (UUID) | Không | Chỉ định tường minh gói OTA cần cập nhật. Nếu truyền, Backend bắt buộc đối chiếu `type = FIRMWARE`, `device_profile_id`, `title`, `version` khớp với khối `identity` trong manifest. Nếu bỏ trống, Backend tự tìm gói khớp chính xác `(model_code -> deviceProfileId, firmware_title, firmware_version)`. |
| `tag` | `string` | Không | Cập nhật `release_tag` trong `SERVER_SCOPE` (bỏ trống sẽ giữ nguyên giá trị cũ). |
| `release_notes` | `string` | Không | Cập nhật `release_notes` trong `SERVER_SCOPE` (bỏ trống sẽ giữ nguyên giá trị cũ). |

#### Ví dụ `cURL`

```bash
curl -X PUT "http://localhost:8090/smarthome/api/v1/devices/rpc/manifest" \
  -H "Authorization: Bearer <ROLE_ADMIN_ACCESS_TOKEN>" \
  -F "rpc_manifest=@./docs/schemas/examples/env-node-v1.rpc-manifest.json;type=application/json" \
  -F "release_notes=Cập nhật nhãn hiển thị SDUI không cần upload lại firmware"
```

#### Response Thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Cập nhật rpc-manifest thành công",
  "code": 200,
  "data": {
    "ota_package_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "device_profile_id": "2c8a4b10-1234-11f1-8abc-0242ac120001",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "firmware_title": "smarthome-env-node",
    "firmware_version": "1.0.0",
    "manifest_hash": "a1b2c3d4e5f6...",
    "tag": "smarthome-env-node 1.0.0",
    "release_notes": "Cập nhật nhãn hiển thị SDUI không cần upload lại firmware",
    "updated_at": "2026-12-21T15:50:00Z"
  },
  "timestamp": "2026-12-21T15:50:00Z"
}
```

#### Bảng Mã Lỗi (`PUT /devices/rpc/manifest`)

| Code | Tình huống phát sinh |
| :---: | :--- |
| `400` | Thiếu/rỗng part `rpc_manifest`; vượt ngưỡng dung lượng; JSON/schema/cross-reference không hợp lệ; `ota_package_id` sai định dạng UUID; gói OTA không phải `FIRMWARE`; `identity` lệch với gói OTA chỉ định; không tìm thấy `DeviceProfile`. |
| `401` | Thiếu hoặc hết hạn JWT `access_token`. |
| `403` | Tài khoản không có quyền `ROLE_ADMIN`. |
| `404` | Không tìm thấy gói OTA theo `ota_package_id` hoặc theo cặp `(firmware_title, firmware_version)` trong `DeviceProfile`. |
| `500` | Lỗi giao tiếp với ThingsBoard CE khi tra cứu hoặc lưu `SERVER_SCOPE` (không xóa gói OTA). |

---

## 6. `DELETE /smarthome/api/v1/devices/rpc/manifest` — Gỡ `rpc_schema` khỏi gói OTA mà không xóa firmware

Cho phép `ROLE_ADMIN` gỡ bỏ các thuộc tính manifest (`rpc_schema`, `manifest_hash`, `manifest_updated_at`) trong `SERVER_SCOPE` của thực thể `OTA_PACKAGE/{otaPackageId}` trên ThingsBoard CE mà **không xóa gói OTA hay tệp nhị phân `.bin`**. Các metadata phát hành khác (`model_code`, `firmware_version`, `uploaded_at`, `release_tag`, `release_notes`) được giữ nguyên. Sau khi xóa thành công, Backend **xóa ngay cache Redis `rpc:schema:{deviceId}`** của các thiết bị thuộc `model_code` tương ứng.

### Sơ đồ Luồng Xử lý

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Kỹ sư Firmware / ROLE_ADMIN
    participant BE as Backend (DeviceRpcController)
    participant TB as ThingsBoard CE REST API
    participant DB as PostgreSQL (devices)
    participant Redis as Redis Cache

    Admin->>BE: DELETE /smarthome/api/v1/devices/rpc/manifest?ota_package_id=... (hoặc model_code + firmware_title + firmware_version)
    BE->>BE: Validate tham số định vị & model_code (nếu có)
    alt Có ota_package_id
        BE->>TB: GET /api/otaPackage/info/{otaPackageId}
        BE->>BE: Kiểm tra type=FIRMWARE (& đối chiếu identity nếu truyền kèm)
    else Dùng (model_code, firmware_title, firmware_version)
        BE->>TB: Tra cứu DeviceProfileId & tìm khớp chính xác (title, version)
    end
    BE->>TB: GET /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/values/attributes/SERVER_SCOPE?keys=rpc_schema,manifest_hash,model_code
    BE->>BE: Xác nhận tồn tại rpc_schema (nếu thiếu -> 404)
    BE->>TB: DELETE /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/SERVER_SCOPE?keys=rpc_schema,manifest_hash,manifest_updated_at
    BE->>DB: SELECT id FROM devices WHERE model_code = ?
    BE->>Redis: DEL rpc:schema:{deviceId}...
    BE-->>Admin: 200 OK ApiResponse<RpcManifestDeleteResponse>
```

### Chi tiết Endpoint

- **Auth:** `Bearer <accessToken>`
- **RBAC:** Chỉ `ROLE_ADMIN` (`403 Forbidden` với `ROLE_USER`; `401 Unauthorized` nếu thiếu/sai token).

#### Query Parameters

Cần cung cấp `ota_package_id` **hoặc** đầy đủ bộ 3 `(model_code, firmware_title, firmware_version)`. Nếu truyền đồng thời cả `ota_package_id` và các trường định danh, Backend sẽ đối chiếu khớp trước khi xóa.

| Tham số | Loại | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `ota_package_id` | `string` (UUID) | Điều kiện | Mã UUID của `OTA_PACKAGE` trên ThingsBoard CE. |
| `model_code` | `string` | Điều kiện | Mã model trong `smarthome.pki.allowed-models` (vd `ENV_NODE_V1`). |
| `firmware_title` | `string` | Điều kiện | Tên gói firmware (`title`). |
| `firmware_version` | `string` | Điều kiện | Phiên bản SemVer (`version`). |

#### Ví dụ `cURL`

```bash
# Cách 1: Xóa theo ota_package_id
curl -X DELETE "http://localhost:8090/smarthome/api/v1/devices/rpc/manifest?ota_package_id=7f3c1e20-1234-11f1-8abc-0242ac120002" \
  -H "Authorization: Bearer <ROLE_ADMIN_ACCESS_TOKEN>"

# Cách 2: Xóa theo bộ định danh firmware
curl -X DELETE "http://localhost:8090/smarthome/api/v1/devices/rpc/manifest?model_code=ENV_NODE_V1&firmware_title=smarthome-env-node&firmware_version=1.0.0" \
  -H "Authorization: Bearer <ROLE_ADMIN_ACCESS_TOKEN>"
```

#### Response Thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Xóa rpc-manifest khỏi gói OTA thành công",
  "code": 200,
  "data": {
    "ota_package_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "device_profile_id": "2c8a4b10-1234-11f1-8abc-0242ac120001",
    "model_code": "ENV_NODE_V1",
    "firmware_title": "smarthome-env-node",
    "firmware_version": "1.0.0",
    "deleted_keys": [
      "rpc_schema",
      "manifest_hash",
      "manifest_updated_at"
    ],
    "deleted_at": "2026-12-21T15:55:00Z"
  },
  "timestamp": "2026-12-21T15:55:00Z"
}
```

#### Bảng Mã Lỗi (`DELETE /devices/rpc/manifest`)

| Code | Tình huống phát sinh |
| :---: | :--- |
| `400` | Thiếu cả `ota_package_id` lẫn bộ `(model_code, firmware_title, firmware_version)`; `model_code` không được hỗ trợ; `ota_package_id` sai định dạng UUID; gói OTA không phải `FIRMWARE`; tham số định danh truyền kèm bị lệch với gói OTA. |
| `401` | Thiếu hoặc hết hạn JWT `access_token`. |
| `403` | Tài khoản không có quyền `ROLE_ADMIN`. |
| `404` | Không tìm thấy gói OTA, hoặc gói OTA tồn tại nhưng hiện không có `rpc_schema` được gắn. |
| `500` | Lỗi giao tiếp với ThingsBoard CE khi đọc hoặc xóa `SERVER_SCOPE` attributes (gói OTA và `.bin` vẫn được bảo toàn). |

#### Kiểm chứng thủ công sau `DELETE` / `PUT`

1. Sau khi gọi `DELETE`, gọi `GET /api/plugins/telemetry/OTA_PACKAGE/{otaPackageId}/values/attributes/SERVER_SCOPE` trên ThingsBoard CE → xác nhận không còn `rpc_schema`, `manifest_hash`, `manifest_updated_at`, nhưng file `.bin` và `checksum` của gói OTA vẫn nguyên vẹn.
2. Gọi ngay `GET /smarthome/api/v1/devices/rpc/support?deviceId=<id>` → xác nhận trả về lỗi `404` (`rpc.error.schema_not_found`) tức thì do cache Redis đã bị xóa.
3. Gọi lại `PUT /smarthome/api/v1/devices/rpc/manifest` → xác nhận có thể gắn lại manifest mới cho chính gói OTA đó mà không cần upload lại `.bin`.
