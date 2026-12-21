# Hướng dẫn đồng bộ Timestamp UTC+7 (`Asia/Ho_Chi_Minh`) cho ThingsBoard, Database & Backend

Tài liệu này mô tả cấu hình chuẩn để đồng bộ múi giờ **UTC+7 (`Asia/Ho_Chi_Minh`)** trên toàn bộ hệ thống SmartHome IoT, bao gồm `thingsboard-ce` / `tb-postgres` ([`backend/docker/thingsboard.yml`](file:///c:/Users/ADMIN/Desktop/MyProject/IoT/backend/docker/thingsboard.yml)) và Rule Chain ([`backend/docker/thingsboard/smarthome-kafka-rule-chain.md`](file:///c:/Users/ADMIN/Desktop/MyProject/IoT/backend/docker/thingsboard/smarthome-kafka-rule-chain.md)).

---

## 1. Nguyên tắc kiến trúc thời gian

| Tầng | Định dạng lưu trữ / truyền tải | Múi giờ | Ghi chú |
| :--- | :--- | :--- | :--- |
| **ESP32 Firmware** | Epoch milliseconds (`ts`) | UTC-agnostic | Luôn đồng bộ SNTP chuẩn UTC và gửi epoch ms |
| **ThingsBoard CE (Internal DB & API)** | Epoch milliseconds (`BIGINT`) | UTC-agnostic | Không đổi `ts` sang wall-clock UTC+7 khi đẩy vào Kafka |
| **ThingsBoard Web UI & Container Log** | Hiển thị theo profile/OS | `Asia/Ho_Chi_Minh` (UTC+7) | Cấu hình `TZ`, `JAVA_OPTS`, và User/Tenant Timezone |
| **Kafka Events** (`smarthome.tb.*`) | Epoch milliseconds (`ts`) | UTC-agnostic | Backend dùng `Instant.ofEpochMilli(ts)` |
| **Backend REST JSON & STOMP WebSocket** | ISO-8601 kèm offset `+07:00` | `Asia/Ho_Chi_Minh` (`+07:00`) | Ví dụ: `2026-12-20T16:53:51.123+07:00` |
| **Backend PostgreSQL (`smarthome_app`)** | `TIMESTAMP WITHOUT TIME ZONE` | `Asia/Ho_Chi_Minh` (UTC+7) | Đồng bộ qua `TZ`, `PGTZ`, JVM default TZ, và `hibernate.jdbc.time_zone` |

> **Quan trọng**: Tuyệt đối **không cộng `+7 * 3600 * 1000`** vào field `ts` (epoch milliseconds) trong Rule Chain của ThingsBoard. Epoch ms luôn phải là UTC chuẩn để tránh lệch gấp đôi (+14 giờ) khi Backend/DB/UI chuyển đổi sang UTC+7.

---

## 2. Cấu hình Docker Compose cho `thingsboard-ce`

Trong file `docker-compose.yml` quản lý stack ThingsBoard (container `thingsboard-ce` và database riêng của ThingsBoard nếu có), bổ sung các biến môi trường sau:

```yaml
services:
  thingsboard-ce:
    image: thingsboard/tb-postgres:latest # hoặc tb-node nếu tách Postgres
    container_name: thingsboard-ce
    environment:
      TZ: Asia/Ho_Chi_Minh
      JAVA_OPTS: "-Duser.timezone=Asia/Ho_Chi_Minh"
      # Nếu ThingsBoard dùng container PostgreSQL tích hợp (tb-postgres),
      # PGTZ giúp các lệnh psql/CLI bên trong container hiển thị đúng UTC+7:
      PGTZ: Asia/Ho_Chi_Minh
```

Nếu ThingsBoard dùng **container PostgreSQL tách riêng** (`tb-postgres-db`), cấu hình thêm trên service DB đó:

```yaml
  tb-postgres-db:
    image: postgres:17
    environment:
      TZ: Asia/Ho_Chi_Minh
      PGTZ: Asia/Ho_Chi_Minh
```

Sau khi cập nhật, áp dụng lại container:

```bash
docker compose up -d thingsboard-ce
```

Kiểm tra múi giờ thực tế bên trong container:

```bash
docker exec thingsboard-ce date
# Kỳ vọng: ... +07 2026
```

---

## 3. Cấu hình Timezone trên ThingsBoard Web UI

Mặc dù container đã đặt `Asia/Ho_Chi_Minh`, **biểu đồ và bảng Telemetry trên ThingsBoard Web UI** lấy múi giờ từ **User Profile / Dashboard Timewindow** (mặc định thường là UTC hoặc theo trình duyệt).

Thực hiện cho cả **SysAdmin**, **Tenant Admin** và các **Customer Users**:

1. Đăng nhập ThingsBoard Web UI.
2. Nhấn vào biểu tượng tài khoản góc trên phải → **Account** (hoặc **Profile**).
3. Ở mục **General** / **Time zone**, chọn:
   ```text
   (UTC+07:00) Bangkok, Hanoi, Jakarta
   ```
4. Lưu thay đổi (**Save**).
5. Trên mỗi Dashboard, khi kiểm tra lịch sử/biểu đồ, mở **Timewindow** đảm bảo không bị ghim timezone khác.

---

## 4. Cấu hình ThingsBoard Rule Chain (đẩy sang Kafka)

### 4.1. Telemetry & Lifecycle Events
Khi Rule Chain đẩy message sang các topic Kafka:
- `smarthome.tb.telemetry`
- `smarthome.tb.lifecycle`
- `smarthome.security.alerts`

Giữ nguyên `ts` là **epoch milliseconds** (kiểu số nguyên `Long`):

```javascript
// Script Transformation (TBEL / JavaScript) trong Rule Chain đẩy telemetry sang Kafka
// Tham khảo mẫu đầy đủ tại backend/docker/thingsboard/smarthome-kafka-rule-chain.md
var payload = {
    schema_version: 1,
    event_id: (metadata.deviceName || "unknown") + "-" + (metadata.ts || Date.now()),
    msg_type: msgType,
    tb_device_id: metadata.originatorId || metadata.deviceId || null,
    tb_device_name: metadata.deviceName || null,
    ts: Number(metadata.ts || Date.now()),
    values: msg
};
return { msg: payload, metadata: metadata, msgType: msgType };
```

> Lưu ý: `metadata.ts` của ThingsBoard luôn là epoch milliseconds UTC chuẩn. Backend `StateSyncKafkaConsumer` và `RealTimeWsKafkaConsumer` đọc `Instant.ofEpochMilli(event.ts())`, sau đó:
> - Lưu vào PostgreSQL theo giờ `Asia/Ho_Chi_Minh` (`hibernate.jdbc.time_zone`).
> - Phát ra STOMP WebSocket và REST API theo chuẩn ISO-8601 có offset `+07:00`.

### 4.2. (Tùy chọn) Format chuỗi UTC+7 trong nội dung thông báo cảnh báo
Nếu có node gửi Email / Telegram / `message` cảnh báo cần hiển thị giờ dễ đọc cho người dùng Việt Nam, dùng `toLocaleString` hoặc `SimpleDateFormat` trong TBEL (không thay thế field `ts` số nguyên):

```javascript
// TBEL: chỉ dùng để hiển thị text trong field message/email
var tsMs = parseLong(metadata.ts || Date.now());
var vnTime = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+07:00'");
vnTime.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
var formattedVnTime = vnTime.format(new java.util.Date(tsMs));

msg.message = "Phát hiện chuyển động lúc " + formattedVnTime;
return { msg: msg, metadata: metadata, msgType: msgType };
```

---

## 5. Kiểm tra đồng bộ đầu-cuối (End-to-End Verification)

### 5.1. Kiểm tra PostgreSQL (`smarthome-postgres`)
```bash
docker exec -it smarthome-postgres psql -U smarthome -d smarthome_app -c "
  SHOW TIMEZONE;
  SELECT NOW() AS db_now, last_telemetry_ts, updated_at
  FROM device_latest_state
  ORDER BY updated_at DESC
  LIMIT 5;
"
```
Kỳ vọng:
- `TimeZone` = `Asia/Ho_Chi_Minh`
- `db_now` hiển thị offset `+07`
- `last_telemetry_ts` và `updated_at` khớp với giờ Việt Nam hiện tại (không lệch -7 giờ)

### 5.2. Kiểm tra Backend REST API
```bash
# 1. Kiểm tra field timestamp trong ApiResponse và last_telemetry_ts trả về có đuôi +07:00
curl -s -H "Authorization: Bearer <TOKEN>" \
  "http://localhost:8090/smarthome/api/v1/devices/<DEVICE_ID>/telemetry/latest"

# 2. Kiểm tra truyền query param không kèm offset (tự hiểu là UTC+7), có +07:00, hoặc Z
curl -s -H "Authorization: Bearer <TOKEN>" \
  "http://localhost:8090/smarthome/api/v1/devices/<DEVICE_ID>/telemetry/history?start_ts=2026-12-20T16:00:00&end_ts=2026-12-20T17:00:00&keys=temperature_c"
```
Kỳ vọng:
- JSON response trả về dạng `"2026-12-20T16:53:51.123+07:00"` (luôn có offset `+07:00`).
- `start_ts=2026-12-20T16:00:00` được hiểu là `2026-12-20T16:00:00+07:00` (`09:00:00Z`) khi truy vấn ThingsBoard.

### 5.3. Kiểm tra Backend container
```bash
docker exec smarthome-backend date
```
Kỳ vọng: hiển thị `+07`.
