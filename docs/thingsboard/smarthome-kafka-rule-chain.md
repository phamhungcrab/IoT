# Cấu hình ThingsBoard CE Root Rule Chain đẩy trực tiếp vào Kafka

`thingsboard-ce` và `kafka` đều chạy chung Docker network `smarthome-net`, vì vậy ThingsBoard đẩy trực tiếp vào **`kafka:9092`** qua **Kafka Rule Node** (không cần HTTP webhook trung gian).

## Sơ đồ Luồng trong Root Rule Chain

```text
[Message Type Switch]
   ├── Post telemetry ──────────────────────► [Save Timeseries] ──Success──► [Transform: Telemetry Envelope] ──► [Kafka: smarthome.tb.telemetry]
   ├── Connect / Disconnect / Activity / Inactivity Event
   │                                          ─────────────────────────────► [Transform: Lifecycle Envelope] ──► [Kafka: smarthome.tb.lifecycle]
   └── Alarm (hoặc Script lọc cảnh báo) ─────► [Transform: Alert Envelope] ──► [Kafka: smarthome.security.alerts]
```

> Đặt node Kafka **sau** `Save Timeseries` (nhánh `Success`) để ThingsBoard DB (`tb-postgres`) luôn là nguồn sự thật được ghi trước khi phát event.

## Cấu hình chung cho cả 3 Kafka Rule Node

| Tham số | Giá trị |
| :--- | :--- |
| **Bootstrap servers** | `kafka:9092` |
| **Key pattern** | `${originatorId}` |
| **Acks** | **`all`** |
| **Retries** | `3` |
| **Encoding** | `UTF-8` (JSON) |

*(Tùy chọn: nối nhánh `Failure` của Kafka Rule Node sang `Log` node hoặc `Queue` retry để quan sát lỗi gửi Kafka.)*

## 1. Telemetry → `smarthome.tb.telemetry`

- **Topic pattern**: `smarthome.tb.telemetry`
- **Script Transformation (JavaScript / TBEL)**:
```javascript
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

## 2. Lifecycle → `smarthome.tb.lifecycle`

Nối 4 nhánh từ `Message Type Switch`: `CONNECT_EVENT`, `DISCONNECT_EVENT`, `ACTIVITY_EVENT`, `INACTIVITY_EVENT`.

- **Topic pattern**: `smarthome.tb.lifecycle`
- **Script Transformation**:
```javascript
var payload = {
    schema_version: 1,
    event_id: (metadata.deviceName || "unknown") + "-" + Date.now() + "-" + msgType,
    msg_type: msgType,
    tb_device_id: metadata.originatorId || metadata.deviceId || null,
    tb_device_name: metadata.deviceName || null,
    ts: Number(metadata.ts || Date.now())
};
return { msg: payload, metadata: metadata, msgType: msgType };
```

## 3. Security Alerts → `smarthome.security.alerts`

- **Topic pattern**: `smarthome.security.alerts`
- **Script Transformation**:
```javascript
var payload = {
    schema_version: 1,
    alert_id: null,
    home_id: metadata.ss_homeId ? Number(metadata.ss_homeId) : null,
    tb_device_id: metadata.originatorId || metadata.deviceId || null,
    tb_device_name: metadata.deviceName || null,
    alert_type: msg.alert_type || "ALARM_TRIGGERED",
    severity: msg.severity || "WARNING",
    message: msg.message || "Security alert triggered",
    raw_context: msg,
    ts: Number(metadata.ts || Date.now())
};
return { msg: payload, metadata: metadata, msgType: msgType };
```

> **Lưu ý bảo mật**: Dù có gửi `home_id` trong metadata, backend vẫn luôn tra ngược `tb_device_id` (fallback `tb_device_name`) trong DB/cache nội bộ để xác định đúng `home_id` và `device_id`.

## Kiểm tra nhanh trên Kafka

```powershell
docker exec -it smarthome-kafka /opt/kafka/bin/kafka-console-consumer.sh `
  --bootstrap-server localhost:9092 `
  --topic smarthome.tb.telemetry `
  --from-beginning `
  --max-messages 5
```
