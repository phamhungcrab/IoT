# 10. Phụ lục: Real-Time Stream API (WebSocket STOMP / SockJS)

> [← Quay lại Tổng quan API](../API_SPECIFICATION.md)
> **Thành phần cấu hình:** `WebSocketConfig.java`, `StompAuthChannelInterceptor.java`
> **Endpoints:** `/smarthome/ws` (Native WebSocket STOMP) · `/smarthome/ws-sockjs` (SockJS fallback)

Tài liệu mô tả luồng đồng bộ dữ liệu thời gian thực từ **ThingsBoard CE → Apache Kafka → SmartHome Backend → WebSocket (STOMP / SockJS)**, bao gồm xác thực `CONNECT`, phân quyền `SUBSCRIBE`, cấu trúc payload JSON và hướng dẫn kiểm thử bằng script demo. Các REST API truy vấn lịch sử/mới nhất xem tại [05-devices-and-telemetry.md](05-devices-and-telemetry.md).

---

## 10.1. Kiến trúc luồng dữ liệu

```text
IoT Device (MQTT/HTTP)
  -> ThingsBoard CE (thingsboard-ce:8080)
       -> Lưu time-series & attributes vào tb-postgres (ts_kv, ts_kv_latest, attribute_kv)
       -> Kafka Rule Node (acks=all) -> kafka:9092
            ├── smarthome.tb.telemetry
            ├── smarthome.tb.lifecycle
            └── smarthome.security.alerts
  -> SmartHome Backend (Spring Boot)
       ├── Consumer Group `smarthome-ws-broadcaster` -> STOMP WebSocket (/smarthome/ws, /smarthome/ws-sockjs)
       └── Consumer Group `smarthome-state-updater`
            ├── `device_latest_state` (read model snapshot, có guard chống out-of-order)
            ├── `devices.connection_status` & `devices.last_seen_at`
            └── `security_alerts` (khi `alert_id == null`)
```

---

## 10.2. Endpoints & Tham số kết nối

| Giao thức | URL (local) | Mục đích |
| :--- | :--- | :--- |
| **Native WebSocket STOMP** | `ws://localhost:8090/smarthome/ws` | Mobile (Android/Flutter/iOS) và trình duyệt hiện đại |
| **SockJS Fallback STOMP** | `http://localhost:8090/smarthome/ws-sockjs` | Trình duyệt / mạng proxy chặn native WebSocket |

- **CORS Allowed Origins:** Cấu hình qua biến môi trường `CORS_ALLOWED_ORIGINS`.
- **Heartbeat:** Server / Client mặc định **`10000ms` / `10000ms`** (`smarthome.websocket.heartbeat-ms`).
- **Broker Prefixes:** Simple Broker `/topic`, `/queue`; Application prefix `/app`; User destination prefix `/user`.
- **Message Converter:** Jackson JSON (`SNAKE_CASE`, default MIME `application/json`).
- **Lọc sự kiện cũ:** `max-live-event-age-ms: 60000` (sự kiện Kafka quá hạn 60s không broadcast live).

---

## 10.3. Xác thực (`CONNECT` frame)

HTTP handshake cho phép công khai (`permitAll`), nhưng **bắt buộc** truyền JWT Access Token hợp lệ qua STOMP header `Authorization` trong frame `CONNECT` (không đặt token trên query string URL):

```text
CONNECT
accept-version:1.2
heart-beat:10000,10000
Authorization:Bearer <ACCESS_TOKEN>

^@
```

- Thiếu header, không đúng tiền tố `Bearer `, token rỗng, hết hạn, sai `typ=access`, hoặc tài khoản bị vô hiệu hóa → `StompAuthChannelInterceptor` từ chối kết nối (`AccessDeniedException` / STOMP `ERROR`).

---

## 10.4. Danh sách Destinations (`SUBSCRIBE`) & Phân quyền Whitelist

| Destination | Quyền yêu cầu | Payload Type | Mô tả |
| :--- | :--- | :--- | :--- |
| `/topic/homes/{homeId}/telemetry` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | `TelemetryStreamMessage` | Telemetry thời gian thực của toàn bộ thiết bị trong nhà |
| `/topic/homes/{homeId}/devices/{deviceId}/telemetry` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId`, đồng thời `deviceId` phải thuộc đúng `homeId` | `TelemetryStreamMessage` | Telemetry thời gian thực của riêng 1 thiết bị |
| `/topic/homes/{homeId}/lifecycle` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | `LifecycleStreamMessage` | Trạng thái kết nối (`ONLINE` / `OFFLINE`) & `last_seen_at` |
| `/topic/homes/{homeId}/alerts` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | `SecurityAlertStreamMessage` | Cảnh báo an ninh của ngôi nhà |
| `/user/queue/errors` | Đã xác thực | JSON error | Thông báo lỗi riêng cho phiên người dùng |

Mọi destination khác ngoài whitelist trên đều bị từ chối bằng `AccessDeniedException`.

---

## 10.5. Schemas & Ví dụ Payload (JSON `snake_case`)

### A. Sự kiện Telemetry (`TelemetryStreamMessage`)

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `event_type` | `string` | Hằng số `"TELEMETRY"` |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `room_id` | `integer` (`int64`) \| `null` | ID phòng đặt thiết bị |
| `device_id` | `string` (UUID) | ID thiết bị SmartHome |
| `tb_device_id` | `string` (UUID) | ID thiết bị ThingsBoard CE |
| `ts` | `string` (`date-time`) | Thời điểm đo (UTC ISO-8601) |
| `values` | `object` | Cặp key-value telemetry |

```json
{
  "event_type": "TELEMETRY",
  "home_id": 1,
  "room_id": 3,
  "device_id": "550e8400-e29b-41d4-a716-446655440000",
  "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
  "ts": "2026-12-20T00:05:12Z",
  "values": {
    "temperature_c": 27.5,
    "humidity_pct": 64.2
  }
}
```

### B. Sự kiện Lifecycle (`LifecycleStreamMessage`)

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `event_type` | `string` | Hằng số `"LIFECYCLE"` |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `room_id` | `integer` (`int64`) \| `null` | ID phòng |
| `device_id` | `string` (UUID) | ID thiết bị SmartHome |
| `tb_device_id` | `string` (UUID) | ID thiết bị ThingsBoard CE |
| `connection_status` | `ConnectionStatus` | `ONLINE` hoặc `OFFLINE` |
| `last_seen_at` | `string` (`date-time`) | Lần cuối nhìn thấy thiết bị |
| `ts` | `string` (`date-time`) | Thời điểm phát sinh sự kiện |

```json
{
  "event_type": "LIFECYCLE",
  "home_id": 1,
  "room_id": 3,
  "device_id": "550e8400-e29b-41d4-a716-446655440000",
  "tb_device_id": "7f3c1e20-1234-11f1-8abc-0242ac120002",
  "connection_status": "OFFLINE",
  "last_seen_at": "2026-12-20T00:06:00Z",
  "ts": "2026-12-20T00:06:00Z"
}
```

### C. Sự kiện Cảnh báo an ninh (`SecurityAlertStreamMessage`)

| Trường | Kiểu OpenAPI | Mô tả |
| :--- | :--- | :--- |
| `event_type` | `string` | Hằng số `"SECURITY_ALERT"` |
| `alert_id` | `integer \| null` (`int64`) | ID cảnh báo trong DB |
| `home_id` | `integer` (`int64`) | ID ngôi nhà |
| `device_id` | `string` (UUID) | ID thiết bị SmartHome |
| `alert_type` | `AlertType` | `INTRUSION_MOTION`, `ALARM_TRIGGERED`, `DEVICE_OFFLINE` |
| `severity` | `AlertSeverity` | `CRITICAL`, `WARNING`, `INFO` |
| `message` | `string` | Nội dung cảnh báo |
| `raw_context` | `object` | Ngữ cảnh thô kèm theo |
| `created_at` | `string` (`date-time`) | Thời điểm tạo cảnh báo (UTC ISO-8601) |

```json
{
  "event_type": "SECURITY_ALERT",
  "alert_id": null,
  "home_id": 1,
  "device_id": "550e8400-e29b-41d4-a716-446655440000",
  "alert_type": "INTRUSION_MOTION",
  "severity": "CRITICAL",
  "message": "Phát hiện chuyển động khi nhà ở chế độ AWAY",
  "raw_context": {
    "motion_detected": true
  },
  "created_at": "2026-12-20T00:07:10Z"
}
```

---

## 10.6. Ví dụ kết nối Client (`@stomp/stompjs`)

```javascript
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

const useSockJs = false; // đổi true nếu mạng chặn native WebSocket

const client = new Client({
  brokerURL: useSockJs ? undefined : 'ws://localhost:8090/smarthome/ws',
  webSocketFactory: useSockJs ? () => new SockJS('http://localhost:8090/smarthome/ws-sockjs') : undefined,
  connectHeaders: {
    Authorization: `Bearer ${accessToken}`,
  },
  heartbeatIncoming: 10000,
  heartbeatOutgoing: 10000,
  reconnectDelay: 5000,
  onConnect: () => {
    client.subscribe('/topic/homes/1/telemetry', (msg) => {
      console.log('Telemetry:', JSON.parse(msg.body));
    });
    client.subscribe('/topic/homes/1/lifecycle', (msg) => {
      console.log('Lifecycle:', JSON.parse(msg.body));
    });
    client.subscribe('/topic/homes/1/alerts', (msg) => {
      console.log('Alert:', JSON.parse(msg.body));
    });
  },
});

client.activate();
```

---

## 10.7. Kafka Topics & Script kiểm thử nhanh

| Topic | DLT Topic | Partitions | `acks` (TB producer) | Key |
| :--- | :--- | :--- | :--- | :--- |
| `smarthome.tb.telemetry` | `smarthome.tb.telemetry.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |
| `smarthome.tb.lifecycle` | `smarthome.tb.lifecycle.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |
| `smarthome.security.alerts` | `smarthome.security.alerts.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |

Chi tiết cấu hình Rule Chain ThingsBoard CE: [smarthome-kafka-rule-chain.md](../thingsboard/smarthome-kafka-rule-chain.md).

**Script bắn event giả vào Kafka (chạy từ thư mục `backend/`):**

```powershell
# PowerShell — bắn cả 3 event
.\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode all

# Stream telemetry mỗi 2 giây (10 lần)
.\scripts\demo-kafka-events.ps1 -TbDeviceName "SN-ENV-001" -Mode stream -IntervalSec 2 -Count 10

# Bắn riêng sự kiện OFFLINE
.\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode lifecycle -LifecycleType DISCONNECT_EVENT
```

```bash
# Bash — bắn cả 3 event
./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode all

# Bắn riêng sự kiện cảnh báo
./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode alert --alert-type INTRUSION_MOTION --severity CRITICAL
```
