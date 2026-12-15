# Hướng Dẫn Vận Hành PKI 2 Tầng Nội Bộ & Hợp Đồng BLE GATT (ESP32 ↔ Android ↔ Backend)

## 1. Kiến trúc PKI Phân cấp 2 Tầng (ECDSA P-256)

```text
Offline Root CA (pathLen=1, lưu ngoại tuyến)
   └── Factory Intermediate CA (pathLen=0, trạm nạp firmware nhà máy)
         ├── Device Cert: CN=node-a, OU=ENV_NODE_V1 (CA=false)
         └── Device Cert: CN=node-b, OU=SEC_NODE_V1 (CA=false)
```

- **Thuật toán:** ECDSA trên đường cong **P-256 (`secp256r1` / `prime256v1`)**, hàm băm ký **`SHA256withECDSA`**.
- **Bảo toàn gốc tin cậy:** Khóa `root-ca.key.pem` **không bao giờ** đặt trên trạm nạp nhà máy hay máy chủ Backend. Backend chỉ cấu hình duy nhất tệp công khai `root-ca.cert.pem` qua biến môi trường `PKI_ROOT_CA_CERT_PATH` (hoặc `PKI_ROOT_CA_CERT_PEM`).
- **Ứng phó lộ khóa trạm nhà máy:** Khi trạm nạp `factory-g1` bị xâm nhập:
  1. `ROLE_ADMIN` gọi `POST /smarthome/api/v1/pki/revocations` với `cert_level = "INTERMEDIATE_CA"` và `cert_serial_number` của `factory-g1`.
  2. Toàn bộ thiết bị chưa ghép nối thuộc nhánh `factory-g1` sẽ bị từ chối ngay lập tức (`403 Forbidden`).
  3. Dùng Offline Root CA phát hành nhánh mới `factory-g2` (`issue-intermediate-ca --name factory-g2`) mà không cần thay Root CA trên Backend.

---

## 2. Công cụ CLI Cấp Phát Chứng Chỉ Nhà Máy (`:pki-cli`)

### 2.1. Khởi tạo nhanh cho môi trường Demo / Dev (Windows PowerShell)

```powershell
.\scripts\pki-factory.ps1 -Action BootstrapDemo
```

Lệnh trên tạo thư mục `.pki-secrets/` (đã được `.gitignore` chặn tuyệt đối):
- `.pki-secrets/root/root-ca.cert.pem` (gắn vào `PKI_ROOT_CA_CERT_PATH` của Backend)
- `.pki-secrets/intermediate/factory-g1/intermediate.cert.pem`
- `.pki-secrets/devices/node-a/` và `.pki-secrets/devices/node-b/`:
  - `device.key.der` & `device.cert.der` (~650–700 bytes, tối ưu truyền BLE & lưu NVS ESP32)
  - `intermediate.cert.der`
  - `device-chain.cert.pem` (chuỗi 2 chứng chỉ gửi thẳng lên `/register-x509`)
  - `device_pki_provision.h` (hằng số C++ `uint8_t[]` nạp nhanh cho ESP32)
  - `qr_payload.json` (dữ liệu in mã QR trên vỏ thiết bị)

### 2.2. Ký thử Nonce khi test API bằng Postman / cURL

```powershell
.\scripts\pki-factory.ps1 -Action SignNonce -SerialNumber node-a -Nonce "<nonce_64_hex_from_api>"
```

---

## 3. Hợp Đồng Nhị Phân BLE GATT cho Firmware ESP32 (`mbedTLS`) & Android

### 3.1. Bước 1 — Quét QR & Xin Nonce
1. Android đọc mã QR trên thiết bị (ví dụ `sn = "node-a"`).
2. Android gọi `POST /smarthome/api/v1/homes/{homeId}/devices/provision-challenge` với `{"serial_number": "node-a"}`.
3. Backend trả về chuỗi `nonce` 64 ký tự hex UTF-8 (hiệu lực 180 giây).

### 3.2. Bước 2 — Giao thức Ký Proof-of-Possession trên ESP32 (`mbedTLS`)
1. Android gửi **đúng chuỗi ASCII/UTF-8 64 bytes của `nonce`** xuống ESP32 qua BLE GATT Characteristic `PROV_CHALLENGE`.
2. ESP32 thực hiện trên `mbedTLS`:
   - Tính `sha256_hash = mbedtls_sha256(nonce_utf8_bytes, 64)` (**chú ý:** băm trên 64 byte ASCII/UTF-8 của chuỗi hex `nonce`, không decode hex thành 32 byte thô).
   - Ký `mbedtls_pk_sign(&device_priv_key, MBEDTLS_MD_SHA256, sha256_hash, 32, sig_der, &sig_len, ...)` tạo chữ ký **ASN.1 DER** (khoảng 70–72 bytes). *(Backend cũng chấp nhận định dạng Raw 64-byte `r || s` nếu firmware tự đóng gói).*
3. ESP32 trả qua BLE GATT Characteristic `PROV_ATTESTATION`:
   - `device.cert.der` (~650–700 bytes)
   - `intermediate.cert.der` (~650–700 bytes, có thể bỏ qua nếu Backend đã cấu hình `trusted-intermediate-cert-paths`)
   - `sig_der` (70–72 bytes)

### 3.3. Bước 3 — Android Đóng Gói Gửi Backend & Nạp Wi-Fi/Access Token
1. Android mã hóa **Base64 chuẩn (không xuống dòng)** cho `device.cert.der` (đặt vào `device_cert`), `intermediate.cert.der` (đặt vào `intermediate_cert`) và `sig_der` (đặt vào `signature`).
2. Android gọi `POST /smarthome/api/v1/homes/{homeId}/devices/register-x509`.
3. Nhận về `mqtt_host`, `mqtt_port`, `access_token` → Android gửi xuống ESP32 qua BLE GATT Characteristic `PROV_WIFI_MQTT` cùng `ssid` / `wifi_password`.
4. ESP32 lưu `access_token` vào phân vùng **NVS**, đóng BLE và kết nối ThingsBoard MQTT chuẩn bằng `access_token`.
