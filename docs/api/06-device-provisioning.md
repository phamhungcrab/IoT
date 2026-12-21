# 06. Khởi tạo & Xác thực Thiết bị X.509 PKI (Device Provisioning)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Swagger Tag:** `Device Provisioning`
> **Controller:** `DeviceProvisioningController.java`
> **Base Path:** `/smarthome/api/v1/homes/{homeId}/devices`
> **Security:** `bearerAuth` (JWT bắt buộc)
> **Số lượng API:** 2 (API `register-x509` hỗ trợ 3 định dạng `Content-Type`)

Tài liệu mô tả quy trình Challenge-Response Proof-of-Possession (PoP) sử dụng chuỗi chứng chỉ **X.509 PKI 2 tầng (Root CA → Intermediate CA → Device Cert ECDSA P-256)** để xác thực thiết bị thật và cấp phát `ACCESS_TOKEN` MQTT từ ThingsBoard CE. Hướng dẫn chi tiết quy trình BLE xem tại [PKI_AND_BLE_PROVISIONING_GUIDE.md](../PKI_AND_BLE_PROVISIONING_GUIDE.md).

---

## 6.1. Xin nonce thử thách Proof-of-Possession

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `createChallenge` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/devices/provision-challenge` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` của `homeId` |
| `Content-Type` | `application/json` |
| `Success Status` | `200 OK` (`code: 200`) |

**Mô tả nghiệp vụ:** Phát hành một chuỗi `nonce` ngẫu nhiên dùng một lần (lưu trên Redis với TTL mặc định `180s`, cấu hình qua `PKI_CHALLENGE_TTL_SECONDS`) gắn với `(user, homeId, serial_number)` để thiết bị ký ECDSA P-256 chứng minh quyền sở hữu private key.

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `homeId` | `integer` (`int64`) | Có | ID ngôi nhà sẽ gắn thiết bị |

### Request Body (`ProvisionChallengeRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `serial_number` | `string` | Có | `NotBlank`, max `64`, regex `^[A-Za-z0-9][A-Za-z0-9._-]{1,63}$` | Số serial duy nhất của thiết bị |

**Ví dụ Request:**

```json
{
  "serial_number": "SN-ENV-001"
}
```

### Response thành công (`200 OK`)

`data`: `ProvisionChallengeResponse`.

```json
{
  "success": true,
  "message": "Tạo chuỗi thử thách xác thực X.509 thành công",
  "code": 200,
  "data": {
    "nonce": "f9a8c7e6d5b4a3f2e1d0c9b8a7f6e5d4",
    "expires_in_seconds": 180
  },
  "timestamp": "2026-12-20T07:00:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `200` | OK | Cấp nonce thành công | `Tạo chuỗi thử thách xác thực X.509 thành công` |
| `400` | Bad Request | Sai định dạng `serial_number` | `Sai định dạng: serial_number: Invalid serial number format` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Không có quyền quản lý `homeId`, hoặc serial đã bị thu hồi | `Chứng chỉ của thiết bị 'SN-ENV-001' đã bị thu hồi` |
| `404` | Not Found | Không tìm thấy `homeId` | `Không tìm thấy Home với id: '99'` |
| `409` | Conflict | `serial_number` đã được gắn vào một ngôi nhà | `Thiết bị có serial 'SN-ENV-001' đã được gắn vào một ngôi nhà` |

---

## 6.2. Xác thực X.509 2 tầng & Cấp phát ThingsBoard `ACCESS_TOKEN`

| Thuộc tính | Giá trị |
| :--- | :--- |
| `operationId` | `registerX509Json` / `registerX509Form` |
| `Endpoint` | `POST /smarthome/api/v1/homes/{homeId}/devices/register-x509` |
| `Phân quyền` | `ROLE_ADMIN` hoặc Home `ADMIN` của `homeId` |
| `Content-Type` | Hỗ trợ 3 định dạng: `application/json`, `multipart/form-data`, `application/x-www-form-urlencoded` |
| `Success Status` | `201 Created` (`code: 201`) |

**Mô tả nghiệp vụ:** Xác thực nonce trên Redis (consume một lần), kiểm định chuỗi chứng chỉ **Root CA → Intermediate CA → Device Cert**, thuật toán khóa công khai ECDSA P-256 (`secp256r1`), Subject DN (`CN` = serial, `OU` = `model_code`), đối chiếu CRL, kiểm tra chữ ký PoP trên `nonce`, sau đó tạo thiết bị trên ThingsBoard CE và trả thông tin kết nối MQTT kèm `access_token`.

> [!NOTE]
> Khi gửi `multipart/form-data`, mỗi part tệp/field tối đa **`32,768 bytes`** (`MAX_PART_BYTES`). Các trường `device_cert`, `intermediate_cert`, `signature` có thể gửi dưới dạng chuỗi PEM/Base64 DER hoặc upload trực tiếp file nhị phân (nếu `signature` đúng 64 byte raw r||s, server tự mã hóa Base64).

### Path Parameters

| Tên | Kiểu OpenAPI | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `homeId` | `integer` (`int64`) | Có | ID ngôi nhà |

### Request Body / Form Fields (`RegisterX509DeviceRequest`)

| Trường | Kiểu OpenAPI | Bắt buộc | Ràng buộc | Mô tả |
| :--- | :--- | :---: | :--- | :--- |
| `device_name` | `string` | Có | `NotBlank`, max `120` | Tên hiển thị đặt cho thiết bị |
| `room_id` | `integer` (`int64`) | Không | Phải thuộc `homeId` | ID phòng gán ban đầu |
| `nonce` | `string` | Có | `NotBlank`, max `128` | Nonce nhận từ API 6.1 |
| `device_cert` | `string` (hoặc binary file) | Có | `NotBlank`, max `16384` chars / `32768` bytes | Chứng chỉ thiết bị X.509 (PEM hoặc Base64 DER) |
| `intermediate_cert` | `string` (hoặc binary file) | Tùy cấu hình* | max `8192` chars / `32768` bytes | Chứng chỉ Intermediate CA (PEM hoặc Base64 DER) |
| `signature` | `string` (hoặc binary file) | Có | `NotBlank`, max `512` chars | Chữ ký ECDSA PoP (DER Base64 hoặc raw 64-byte Base64) ký lên UTF-8 bytes của `nonce` |

*\* Bắt buộc nếu server chưa cấu hình sẵn Intermediate CA tin cậy tương ứng.*

**Ví dụ Request (`application/json`):**

```json
{
  "device_name": "Cảm biến môi trường phòng khách",
  "room_id": 1,
  "nonce": "f9a8c7e6d5b4a3f2e1d0c9b8a7f6e5d4",
  "device_cert": "-----BEGIN CERTIFICATE-----\nMIIC...\n-----END CERTIFICATE-----",
  "intermediate_cert": "-----BEGIN CERTIFICATE-----\nMIIC...\n-----END CERTIFICATE-----",
  "signature": "MEUCIQDx...Base64..."
}
```

**Ví dụ Request (`multipart/form-data` với `curl`):**

```bash
curl -X POST "http://localhost:8090/smarthome/api/v1/homes/1/devices/register-x509" \
  -H "Authorization: Bearer <ACCESS_TOKEN>" \
  -F "device_name=Cảm biến môi trường phòng khách" \
  -F "room_id=1" \
  -F "nonce=f9a8c7e6d5b4a3f2e1d0c9b8a7f6e5d4" \
  -F "device_cert=@device.cert.pem" \
  -F "intermediate_cert=@intermediate.cert.pem" \
  -F "signature=@signature.sig"
```

### Response thành công (`201 Created`)

`data`: `ProvisionedDeviceCredentialsResponse`.

```json
{
  "success": true,
  "message": "Xác thực X.509 và khởi tạo thiết bị thành công",
  "code": 201,
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
    "serial_number": "SN-ENV-001",
    "model_code": "ENV_NODE_V1",
    "device_type": "ENVIRONMENT",
    "mqtt_host": "localhost",
    "mqtt_port": 1883,
    "mqtt_scheme": "tcp",
    "access_token": "TB_DEVICE_ACCESS_TOKEN_ABC"
  },
  "timestamp": "2026-12-20T07:01:00Z"
}
```

### Bảng mã trạng thái HTTP & Lỗi

| Mã (`code`) | Ý nghĩa | Điều kiện phát sinh | Thông điệp mẫu (`vi`) |
| :---: | :--- | :--- | :--- |
| `201` | Created | Xác thực X.509 & cấp phát token thành công | `Xác thực X.509 và khởi tạo thiết bị thành công` |
| `400` | Bad Request | Validation lỗi; `nonce` thiếu/hết hạn/đã dùng; `model_code` không hỗ trợ; `room_id` sai kiểu hoặc không thuộc nhà; part vượt 32KB | `Nonce không tồn tại, đã hết hạn hoặc đã sử dụng` / `Mã dòng thiết bị '...' không được hỗ trợ` / `Phòng {roomId} không thuộc ngôi nhà {homeId}` |
| `401` | Unauthorized | Thiếu / sai JWT | `Chưa xác thực hoặc phiên đăng nhập không hợp lệ` |
| `403` | Forbidden | Nonce không khớp user/home; chưa cấu hình Root CA; sai định dạng/chuỗi X.509; hết hạn; không phải ECDSA P-256; sai Subject DN; sai chữ ký PoP; chứng chỉ thiết bị/Intermediate CA đã bị thu hồi | `Chuỗi chứng chỉ X.509 không hợp lệ hoặc không do CA tin cậy ký` / `Chữ ký Proof-of-Possession ECDSA trên nonce không hợp lệ` / `Chứng chỉ Intermediate CA '...' đã bị thu hồi` |
| `404` | Not Found | Không tìm thấy `homeId` hoặc `room_id` | `Không tìm thấy Home với id: '99'` |
| `409` | Conflict | Serial, chứng chỉ X.509 hoặc `tb_device_name` đã tồn tại | `Thiết bị có serial 'SN-ENV-001' đã được gắn vào một ngôi nhà` / `Chứng chỉ X.509 '...' đã được đăng ký cho một thiết bị khác` |
| `415` | Unsupported Media Type | `Content-Type` không thuộc 3 loại hỗ trợ | `Định dạng Content-Type 'text/plain' không được hỗ trợ` |
| `500` | Internal Server Error | Lỗi giao tiếp ThingsBoard CE API | `ThingsBoard saveDevice failed (HTTP 500)` |
