# SmartHome Telemetry & Real-Time WebSocket API Documentation

Tài liệu mô tả luồng đồng bộ dữ liệu từ **ThingsBoard CE local → Apache Kafka → SmartHome Backend → WebSocket (STOMP / SockJS)** và các API REST truy vấn telemetry / attributes của thiết bị.

---

## 1. Tổng quan Kiến trúc & Dữ liệu

```text
IoT Device (MQTT/HTTP)
  -> ThingsBoard CE (thingsboard-ce:8080)
       -> Lưu time-series & attributes vào tb-postgres (ts_kv, ts_kv_latest, attribute_kv)
       -> Kafka Rule Node (acks=all) -> kafka:9092
            ├── smarthome.tb.telemetry
            ├── smarthome.tb.lifecycle
            └── smarthome.security.alerts
  -> SmartHome Backend (Spring Boot 4.1.1)
       ├── Consumer Group `smarthome-ws-broadcaster` -> STOMP WebSocket (/smarthome/ws, /smarthome/ws-sockjs)
       └── Consumer Group `smarthome-state-updater`
            ├── `device_latest_state` (read model snapshot, có guard chống out-of-order)
            ├── `devices.connection_status` & `devices.last_seen_at`
            └── `security_alerts` (khi `alert_id == null`)
```

> **Lưu ý Phase 1 (`telemetry_records`)**: Backend đã **ngừng ghi** dữ liệu time-series vào bảng `telemetry_records`. Mọi truy vấn lịch sử được đọc trực tiếp từ ThingsBoard REST API (có cache Redis ngắn hạn). Bảng `telemetry_records` tạm giữ nguyên schema để đảm bảo an toàn rollback.

---

## 2. Biến môi trường ThingsBoard (đã đồng bộ)

| Biến cũ | Biến mới | Docker Compose (`backend-entry.yml`) | Host dev (`.env.example`) |
| :--- | :--- | :--- | :--- |
| `TB_CLOUD_BASE_URL` | `TB_BASE_URL` | `http://thingsboard-ce:8080` | `http://localhost:8080` |
| `TB_CLOUD_API_KEY` | `TB_API_KEY` | `<tb-local-api-key>` | `<tb-local-api-key>` |
| `TB_CLOUD_USERNAME` | `TB_USERNAME` | `tenant@thingsboard.org` | `tenant@thingsboard.org` |
| `TB_CLOUD_PASSWORD` | `TB_PASSWORD` | `<tb-local-password>` | `<tb-local-password>` |
| `TB_WEBHOOK_SECRET` | *(Đã xóa)* | — | — |
| `TB_MQTT_HOST` | `TB_MQTT_HOST` | `thingsboard-ce` | `localhost` |
| `TB_MQTT_PORT` | `TB_MQTT_PORT` | `1883` | `1883` |
| `TB_MQTT_SCHEME` | `TB_MQTT_SCHEME` | `tcp` | `tcp` |

> **Chú ý**: Nhớ cập nhật file `.env` local trên máy tương ứng với `.env.example` mới.

---

## 3. WebSocket STOMP API (Real-Time Stream)

### 3.1. Endpoints
| Giao thức | URL (local) | Mục đích |
| :--- | :--- | :--- |
| **Native WebSocket STOMP** | `ws://localhost:8090/smarthome/ws` | Mobile (Flutter/Android/iOS) và web hiện đại |
| **SockJS Fallback STOMP** | `http://localhost:8090/smarthome/ws-sockjs` | Trình duyệt/mạng proxy chặn native WebSocket |

- **CORS**: Sử dụng danh sách origin cấu hình tại `CORS_ALLOWED_ORIGINS`.
- **Heartbeat**: Server/Client mặc định `10000ms` / `10000ms` (`smarthome.websocket.heartbeat-ms`).
- **Tách biệt MQTT-over-WS**: Container `mqtt-websocket-proxy` (cổng `8081`) chỉ dành cho thiết bị/MQTT client kết nối ThingsBoard, không dùng cho app.

### 3.2. Xác thực (`CONNECT` frame)
Truyền JWT access token qua **STOMP header** `Authorization` (không đặt token trên URL query string):

```text
CONNECT
accept-version:1.2
heart-beat:10000,10000
Authorization:Bearer <ACCESS_TOKEN>

^@
```

- Thiếu header, token hết hạn, sai `typ=access`, hoặc tài khoản bị vô hiệu hóa → server từ chối kết nối (`AccessDeniedException` / STOMP `ERROR`).

### 3.3. Danh sách Destinations (`SUBSCRIBE` frame) & Phân quyền

| Destination | Quyền yêu cầu | Dữ liệu nhận được |
| :--- | :--- | :--- |
| `/topic/homes/{homeId}/telemetry` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | Telemetry của tất cả thiết bị trong nhà |
| `/topic/homes/{homeId}/devices/{deviceId}/telemetry` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` và `deviceId` thuộc đúng `homeId` | Telemetry của riêng 1 thiết bị |
| `/topic/homes/{homeId}/lifecycle` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | Trạng thái kết nối (`ONLINE` / `OFFLINE`) & `last_seen_at` |
| `/topic/homes/{homeId}/alerts` | `ROLE_ADMIN` hoặc thành viên thuộc `homeId` | Cảnh báo an ninh của nhà |
| `/user/queue/errors` | Đã đăng nhập | Thông báo lỗi riêng cho user |

Mọi destination khác ngoài whitelist trên đều bị từ chối.

### 3.4. Ví dụ Payload WebSocket (snake_case)

#### Telemetry (`TELEMETRY`)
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

#### Lifecycle (`LIFECYCLE`)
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

#### Security Alert (`SECURITY_ALERT`)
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

### 3.5. Ví dụ Kết nối Client (JavaScript / `@stomp/stompjs`)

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

## 4. REST API Endpoints (Telemetry & Attributes)

Tất cả endpoint yêu cầu header `Authorization: Bearer <ACCESS_TOKEN>` và quyền `ROLE_ADMIN` hoặc thành viên thuộc nhà chứa thiết bị (`@homePerm.canAccessDevice`).

### 4.1. Lấy lịch sử Telemetry (ThingsBoard REST API)
`GET /smarthome/api/v1/devices/{deviceId}/telemetry/history`

| Query Param | Kiểu | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :--- | :--- | :--- |
| `keys` | string | Không | tất cả | Danh sách key cách nhau dấu phẩy, vd: `temperature_c,humidity_pct` |
| `start_ts` | ISO-8601 `Instant` | **Có** | — | Thời điểm bắt đầu UTC, vd: `2026-12-19T00:00:00Z` |
| `end_ts` | ISO-8601 `Instant` | **Có** | — | Thời điểm kết thúc UTC (`start_ts < end_ts`) |
| `interval_ms` | long | Không | — | Độ rộng bucket (ms), chỉ dùng khi `agg != NONE` |
| `agg` | string | Không | `NONE` | Một trong: `NONE`, `MIN`, `MAX`, `AVG`, `SUM`, `COUNT` |
| `limit` | integer | Không | `500` | Số điểm tối đa (chỉ dùng khi `agg = NONE`, max `1000`) |

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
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
  }
}
```
> **Cache**: Kết quả được cache ngắn hạn trên Redis (`smarthome.telemetry.history-cache-ttl-seconds`, mặc định `15s`).

### 4.2. Lấy Telemetry mới nhất
`GET /smarthome/api/v1/devices/{deviceId}/telemetry/latest`

| Query Param | Kiểu | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :--- | :--- | :--- |
| `keys` | string | Không | tất cả | Lọc theo danh sách key |
| `refresh` | boolean | Không | `false` | `false`: đọc nhanh `device_latest_state` (`source=LOCAL_READ_MODEL`); `true`: gọi trực tiếp ThingsBoard REST API (`source=THINGSBOARD_API`) |

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "source": "LOCAL_READ_MODEL",
    "last_telemetry_ts": "2026-12-20T00:05:12Z",
    "values": {
      "temperature_c": 27.5,
      "humidity_pct": 64.2
    }
  }
}
```

### 4.3. Lấy Attributes thiết bị từ ThingsBoard
`GET /smarthome/api/v1/devices/{deviceId}/attributes`

| Query Param | Kiểu | Bắt buộc | Mặc định | Mô tả |
| :--- | :--- | :--- | :--- | :--- |
| `scope` | string | Không | `CLIENT_SCOPE` | Một trong: `CLIENT_SCOPE`, `SERVER_SCOPE`, `SHARED_SCOPE` |
| `keys` | string | Không | tất cả | Danh sách key cách nhau dấu phẩy (vd với `SERVER_SCOPE`: `active,lastActivityTime`) |

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Lấy thông tin thành công",
  "data": {
    "device_id": "550e8400-e29b-41d4-a716-446655440000",
    "scope": "SERVER_SCOPE",
    "attributes": {
      "active": true,
      "lastActivityTime": 1766164000000
    }
  }
}
```
> **Cache**: Kết quả được cache ngắn hạn trên Redis (`smarthome.telemetry.attributes-cache-ttl-seconds`, mặc định `30s`).

---

## 5. Kafka Topics & Schema

| Topic | DLT Topic | Partitions | `acks` (TB producer) | Key |
| :--- | :--- | :--- | :--- | :--- |
| `smarthome.tb.telemetry` | `smarthome.tb.telemetry.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |
| `smarthome.tb.lifecycle` | `smarthome.tb.lifecycle.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |
| `smarthome.security.alerts` | `smarthome.security.alerts.DLT` | 3 (DLT: 1) | `all` | `tb_device_id` |

Chi tiết cấu hình Root Rule Chain trên ThingsBoard CE xem tại [backend/docker/thingsboard/smarthome-kafka-rule-chain.md](../backend/docker/thingsboard/smarthome-kafka-rule-chain.md).

---

## 6. Script Bắn Event Demo Giả vào Kafka

Dự án có sẵn 2 script tương đương nhau để test nhanh cả 3 topic mà không cần phần cứng hay ThingsBoard Rule Chain:

- **Windows PowerShell**: [backend/scripts/demo-kafka-events.ps1](../backend/scripts/demo-kafka-events.ps1)
- **Linux / macOS / WSL / Git Bash**: [backend/scripts/demo-kafka-events.sh](../backend/scripts/demo-kafka-events.sh)

> Chạy các lệnh dưới đây từ thư mục `backend/`. `tb_device_id` hoặc `tb_device_name` phải khớp 1 thiết bị đã có trong bảng `devices`. Script tự sinh `ts` theo UTC epoch ms hiện tại để không bị `RealTimeWsKafkaConsumer` lọc do quá hạn `max-live-event-age-ms`.

### Ví dụ nhanh (PowerShell)
```powershell
# Bắn cả 3 event (lifecycle + telemetry + alert)
.\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode all

# Stream telemetry mỗi 2 giây (10 lần; -Count 0 để chạy liên tục)
.\scripts\demo-kafka-events.ps1 -TbDeviceName "SN-ENV-001" -Mode stream -IntervalSec 2 -Count 10

# Bắn riêng sự kiện OFFLINE
.\scripts\demo-kafka-events.ps1 -TbDeviceId "<TB_DEVICE_UUID>" -Mode lifecycle -LifecycleType DISCONNECT_EVENT
```

### Ví dụ nhanh (Bash)
```bash
chmod +x ./scripts/demo-kafka-events.sh

# Bắn cả 3 event (lifecycle + telemetry + alert)
./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode all

# Stream telemetry mỗi 2 giây (10 lần; --count 0 để chạy liên tục)
./scripts/demo-kafka-events.sh --tb-device-name "SN-ENV-001" --mode stream --interval 2 --count 10

# Bắn riêng sự kiện cảnh báo
./scripts/demo-kafka-events.sh --tb-device-id "<TB_DEVICE_UUID>" --mode alert --alert-type INTRUSION_MOTION --severity CRITICAL
```
