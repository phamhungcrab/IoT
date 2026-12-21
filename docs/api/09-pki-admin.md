# 09. Quản trị Thu hồi Chứng chỉ X.509 — CRL (PKI Admin)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `PKI Admin (CRL)`
> **Controller:** `PkiAdminController.java`
> **Base Path:** `/smarthome/api/v1/pki/revocations`
> **Security:** `bearerAuth` (`ROLE_ADMIN` áp dụng ở cấp class cho toàn bộ API)
> **Số lượng API:** 3

Tài liệu mô tả các API quản lý danh sách thu hồi chứng chỉ X.509 (Certificate Revocation List — CRL) ở mức **thiết bị (`DEVICE`)** và mức **nhánh CA trung gian (`INTERMEDIATE_CA`)**.

---

## Schema `RevokedCertificateResponse`

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `cert_serial_number` | `string` | Số serial chứng chỉ X.509 (đã chuẩn hóa hex viết hoa) |
| `cert_level` | `RevokedCertLevel` | `DEVICE` hoặc `INTERMEDIATE_CA` |
| `device_serial_number` | `string \| null` | Số serial phần cứng thiết bị liên quan (nếu có) |
| `subject_dn` | `string \| null` | Subject Distinguished Name của chứng chỉ |
| `reason` | `string` | Lý do thu hồi chứng chỉ |
| `revoked_by` | `integer` (`int64`) | ID tài khoản `ROLE_ADMIN` thực hiện thu hồi |
| `revoked_at` | `string` (`date-time`) | Thời điểm thu hồi (UTC ISO-8601) |
| `unbound_device_count` | `integer` (`int32`) | Số lượng thiết bị đang hoạt động đã bị unbind & thu hồi ThingsBoard token |

---

## 9.1. Danh sách chứng chỉ đang bị thu hồi

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `listRevocations` |
| `Endpoint` | `GET /smarthome/api/v1/pki/revocations` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

### Query Parameters

| Tên tham số | Kiểu OpenAPI | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `page` | `integer` (`int32`) | Không | `0` | Chỉ số trang |
| `size` | `integer` (`int32`) | Không | `20` | Kích thước trang |
| `sort` | `string` | Không | — | Trường & chiều sắp xếp (vd: `revokedAt,desc`) |

### Response thành công (`200 OK`)

`data`: `PageResponse<RevokedCertificateResponse>`.

```json
{
  "success": true,
  "message": "Lấy danh sách thành công",
  "code": 200,
  "data": {
    "items": [
      {
        "cert_serial_number": "4A2F9C01E8B3D712",
        "cert_level": "DEVICE",
        "device_serial_number": "SN-ENV-001",
        "subject_dn": "CN=SN-ENV-001,OU=ENV_NODE_V1,O=HUST-SmartHome",
        "reason": "Thiết bị thất lạc, nghi lộ khóa riêng",
        "revoked_by": 1,
        "revoked_at": "2026-12-20T10:00:00Z",
        "unbound_device_count": 1
      }
    ],
    "page": 0,
    "size": 20,
    "total_elements": 1,
    "total_pages": 1,
    "has_next": false
  },
  "timestamp": "2026-12-20T10:05:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

`200`, `401`, `403` (không phải `ROLE_ADMIN`).

---

## 9.2. Thu hồi chứng chỉ thiết bị hoặc Intermediate CA

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `revokeCertificate` |
| `Endpoint` | `POST /smarthome/api/v1/pki/revocations` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Content-Type` | `application/json` |
| `Success Status` | `201 Created` (`code: 201`) |

**Mô tả nghiệp vụ:** Thêm chứng chỉ vào bảng CRL. Khi `unbind_active_devices` là `true` (hoặc theo logic mặc định cho thiết bị liên quan), hệ thống đồng thời unbind các thiết bị đang hoạt động sử dụng chứng chỉ đó và thu hồi toàn bộ `access_token` trên ThingsBoard CE.

### Request Body (`RevokeCertificateRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `cert_serial_number` | `string` | Có | `NotBlank`, max `128` | Số serial chứng chỉ (hex) |
| `cert_level` | `RevokedCertLevel` | Có | `NotNull` | `DEVICE` hoặc `INTERMEDIATE_CA` |
| `device_serial_number` | `string` | Không | max `64` | Số serial phần cứng thiết bị (nếu áp dụng) |
| `subject_dn` | `string` | Không | max `255` | Subject DN của chứng chỉ |
| `reason` | `string` | Có | `NotBlank`, max `255` | Lý do thu hồi |
| `unbind_active_devices` | `boolean` | Không | — | `true` để đồng thời unbind thiết bị & thu hồi token trên ThingsBoard |

**Ví dụ Request:**

```json
{
  "cert_serial_number": "4A2F9C01E8B3D712",
  "cert_level": "DEVICE",
  "device_serial_number": "SN-ENV-001",
  "subject_dn": "CN=SN-ENV-001,OU=ENV_NODE_V1,O=HUST-SmartHome",
  "reason": "Thiết bị thất lạc, nghi lộ khóa riêng",
  "unbind_active_devices": true
}
```

### Response thành công (`201 Created`)

```json
{
  "success": true,
  "message": "Thu hồi chứng chỉ X.509 thành công",
  "code": 201,
  "data": {
    "cert_serial_number": "4A2F9C01E8B3D712",
    "cert_level": "DEVICE",
    "device_serial_number": "SN-ENV-001",
    "subject_dn": "CN=SN-ENV-001,OU=ENV_NODE_V1,O=HUST-SmartHome",
    "reason": "Thiết bị thất lạc, nghi lộ khóa riêng",
    "revoked_by": 1,
    "revoked_at": "2026-12-20T10:00:00Z",
    "unbound_device_count": 1
  },
  "timestamp": "2026-12-20T10:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Thu hồi thành công | `Thu hồi chứng chỉ X.509 thành công` |
| `400` | Bad Request | Validation lỗi hoặc `cert_serial_number` không hợp lệ | `Số serial chứng chỉ không hợp lệ` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `409` | Conflict | Chứng chỉ đã nằm trong CRL | `Chứng chỉ '4A2F9C01E8B3D712' đã nằm trong danh sách thu hồi` |

---

## 9.3. Gỡ bỏ bản ghi thu hồi chứng chỉ khỏi CRL

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `unrevokeCertificate` |
| `Endpoint` | `DELETE /smarthome/api/v1/pki/revocations/{certSerialNumber}` |
| `Phân quyền` | `ROLE_ADMIN` |
| `Success Status` | `200 OK` (`code: 200`) |

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `certSerialNumber` | `string` | Có | Số serial chứng chỉ cần gỡ khỏi CRL |

### Response thành công (`200 OK`)

```json
{
  "success": true,
  "message": "Gỡ chứng chỉ khỏi danh sách thu hồi thành công",
  "code": 200,
  "data": null,
  "timestamp": "2026-12-20T10:15:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Gỡ bỏ thành công | `Gỡ chứng chỉ khỏi danh sách thu hồi thành công` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không phải `ROLE_ADMIN` | `Bạn không có quyền truy cập vào tài nguyên này` |
| `404` | Not Found | Không tìm thấy `certSerialNumber` trong CRL | `Không tìm thấy RevokedCertificate với cert_serial_number: '...'` |
