# THIẾT KẾ DỮ LIỆU & KIẾN TRÚC LƯU TRỮ HỆ THỐNG SMART HOME IoT
## KẾT HỢP SPRING BOOT BACKEND VÀ NỀN TẢNG THINGSBOARD CE (NHÓM 9 - IT4735)

> **Nhận định kiến trúc đột phá:**  
> Hệ thống **KHÔNG CẦN CƠ SỞ DỮ LIỆU NGOÀI (MONGODB/CASSANDRA)** để lưu trữ log và lịch sử telemetry, bởi vì **ThingsBoard Community Edition (CE)** bản chất là một IoT Platform hoàn chỉnh đã tích hợp sẵn toàn bộ các cơ chế:
> 1. **Cơ chế Retain & Quản lý trạng thái thông qua ThingsBoard Attributes (Shared & Client Attributes).**
> 2. **Lưu trữ dữ liệu chuỗi thời gian (Timeseries Telemetry) tự động trong bảng `ts_kv` và `ts_kv_latest` (trên PostgreSQL của ThingsBoard).**
> 3. **Công cụ điều khiển hai chiều Two-way RPC có cơ chế đo timeout và phản hồi trạng thái phần cứng.**
> 4. **Hệ thống cảnh báo an ninh và nhật ký sự kiện thông qua ThingsBoard Rule Engine & Alarms.**
>
> Việc tận dụng ThingsBoard giúp **tối ưu hóa tài nguyên phần cứng (không lo tràn RAM máy demo)**, tránh việc thiết kế dư thừa (over-engineering), bám sát tiêu chuẩn kiến trúc IoT chuyên nghiệp.

---

## 1. PHÂN CÔNG KIẾN TRÚC LƯU TRỮ (SEPARATION OF CONCERNS)

```mermaid
flowchart TB
    subgraph EdgeDevices ["Tầng Thiết bị (ESP32)"]
        NodeA["🤖 Node A (Môi trường & Actuator)<br/>DHT11, BH1750, Quạt, Đèn"]
        NodeB["🤖 Node B (An ninh & Edge)<br/>Reed Switch, PIR, Buzzer, Servo"]
    end

    subgraph IoTPlatform ["TẦNG IOT PLATFORM (THINGSBOARD CE + POSTGRESQL)"]
        TB_Engine["⚡ ThingsBoard Core Engine"]
        subgraph TBNativeStore ["Cơ chế Lưu trữ & Retain có sẵn của ThingsBoard"]
            TB_Attr["📌 Attributes (Cơ chế Retain)<br/>• Shared: Ngưỡng Hysteresis, Chế độ Home/Away<br/>• Client: Firmware, IP, Trạng thái Node"]
            TB_TS["📈 Timeseries Data (`ts_kv`)<br/>• Nhiệt độ, độ ẩm, độ sáng định kỳ<br/>• Hỗ trợ Aggregation (AVG, MIN, MAX) vẽ biểu đồ 7 ngày"]
            TB_RPC["🔄 Two-way RPC Engine<br/>• Lệnh điều khiển Quạt, Đèn, Servo<br/>• Đo độ trễ phản hồi <= 2s"]
            TB_Alarm["🚨 Alarm & Rule Engine<br/>• Tự động sinh Alarm khi mở cửa trong AWAY<br/>• Lưu vết sự kiện an ninh"]
        end
    end

    subgraph AppBackend ["TẦNG APPLICATION BACKEND (SPRING BOOT)"]
        SpringBoot["☕ Spring Boot 4.x (BFF - Backend For Frontend)<br/>• Spring Security + JWT Authentication<br/>• Phân quyền RBAC (ROLE_ADMIN vs ROLE_RESIDENT)<br/>• Quản lý Ngôi nhà, Phòng, Thành viên gia đình<br/>• Proxy trung chuyển REST API / WebSocket cho Mobile App"]
        AppDB[("🐘 PostgreSQL App Schema<br/>(Bảng: users, refresh_tokens, homes, rooms, home_members)")]
    end

    subgraph MobileClient ["Tầng Người dùng (Android App)"]
        Android["📱 Android Kotlin / Jetpack Compose"]
    end

    %% Luồng kết nối
    NodeA <-->|"MQTT (v1/devices/me/telemetry, attributes, rpc)"| TB_Engine
    NodeB <-->|"MQTT (v1/devices/me/telemetry, attributes, rpc)"| TB_Engine
    TB_Engine --- TB_Attr
    TB_Engine --- TB_TS
    TB_Engine --- TB_RPC
    TB_Engine --- TB_Alarm

    SpringBoot <-->|"ThingsBoard REST API & WebSocket Client"| TB_Engine
    SpringBoot <--> AppDB
    Android <-->|"REST API (JWT) & WebSocket"| SpringBoot
```

---

## 2. THINGSBOARD NATIVE ENGINE GIẢI QUYẾT CÁC USE CASE NHƯ THẾ NÀO?

### 2.1. Cơ chế RETAIN và Đồng bộ trạng thái qua ThingsBoard Attributes
Trong giao thức MQTT chuẩn, cờ `retain = true` giúp broker lưu lại bản tin cuối cùng để gửi ngay cho client mới subscribe. ThingsBoard nâng cấp cơ chế này thành **Attributes Management**:

1. **Shared Attributes (Do Admin / Backend cài đặt -> Đẩy xuống ESP32):**
   * Được lưu vĩnh viễn trên ThingsBoard, đóng vai trò như bản tin Retained.
   * Áp dụng trực tiếp cho **UC11 & UC12 (Cấu hình ngưỡng tự động hóa)**:
     ```json
     {
       "temp_high_threshold": 30.0,
       "temp_low_threshold": 28.0,
       "light_low_threshold": 100.0,
       "light_high_threshold": 150.0,
       "telemetry_interval_sec": 5,
       "security_mode": "AWAY"
     }
     ```
   * **Khả năng phục hồi khi ESP32 mất mạng/khởi động lại:** ESP32 chỉ cần publish bản tin rỗng lên topic `v1/devices/me/attributes/request/1`, ThingsBoard sẽ tự động trả về toàn bộ thông số cấu hình gần nhất. Thiết bị không bao giờ bị mất ngưỡng cấu hình.

2. **Client-side Attributes (Do ESP32 gửi lên -> ThingsBoard lưu):**
   * ESP32 gửi thông tin thiết bị: `firmware_version: "1.0.0"`, `ip_address: "192.168.1.50"`, `wifi_rssi: -55`.
   * Phục vụ **UC03 (Giám sát trạng thái phần cứng)**.

---

### 2.2. Lưu trữ dữ liệu chuỗi thời gian (Timeseries Telemetry)
*Ánh xạ Use Case:* **UC01 (Giám sát realtime), UC02 (Biểu đồ lịch sử 24h / 7 ngày)**

* Khi Node A publish dữ liệu lên `v1/devices/me/telemetry`:
  ```json
  {"temperature": 29.5, "humidity": 60.5, "light_lux": 140.0, "is_valid": true}
  ```
* ThingsBoard tự động bóc tách và lưu vào các bảng:
  * `ts_kv_latest`: Lưu giá trị tức thời mới nhất để hiển thị Dashboard tức thời.
  * `ts_kv`: Lưu trữ toàn bộ lịch sử kèm timestamp dạng epoch miliseconds.
* **Truy vấn vẽ biểu đồ 7 ngày trên Android App:**
  * Backend Spring Boot không cần query SQL phức tạp, chỉ cần gọi REST API có sẵn của ThingsBoard:
    ```http
    GET /api/plugins/telemetry/DEVICE/{deviceId}/values/timeseries?keys=temperature,humidity,light_lux&startTs={start}&endTs={end}&interval=3600000&agg=AVG
    ```
  * ThingsBoard tự động nén và gom nhóm trung bình (Aggregation: `AVG`, `MIN`, `MAX`) theo từng giờ, giúp ứng dụng Android render biểu đồ 7 ngày cực mượt mà không lo tải hàng chục nghìn điểm ảnh gây đơ máy.

---

### 2.3. Điều khiển thiết bị và Xác nhận trạng thái (Two-way RPC)
*Ánh xạ Use Case:* **UC04 (Điều khiển đèn/quạt), UC06 (Điều khiển chốt cửa Servo)**

ThingsBoard có sẵn engine **Two-way RPC (Remote Procedure Call)**:
1. Người dùng bấm công tắc trên Android App.
2. Spring Boot gọi API ThingsBoard:
   ```http
   POST /api/plugins/telemetry/DEVICE/{deviceId}/rpc/twoway
   Content-Type: application/json
   
   {
     "method": "setDeviceState",
     "params": {"actuator": "FAN_5V", "state": true},
     "timeout": 2000
   }
   ```
3. ThingsBoard tạo một `requestId` và gửi bản tin MQTT xuống ESP32 qua topic:  
   `v1/devices/me/rpc/request/{requestId}`.
4. ESP32 kích mở MOSFET chân GPIO25, đọc lại chân trạng thái và phản hồi lại qua topic:  
   `v1/devices/me/rpc/response/{requestId}` với payload `{"success": true, "fan_on": true}`.
5. ThingsBoard tự động khớp `requestId` và trả về kết quả cho Spring Boot trong vòng $\le 2$ giây.
6. Nếu quá 2 giây ESP32 không phản hồi, ThingsBoard trả về HTTP 408 Request Timeout -> Spring Boot rollback công tắc trên Android App.

---

### 2.4. Quản lý An ninh và Cảnh báo (ThingsBoard Rule Engine & Alarms)
*Ánh xạ Use Case:* **UC07, UC08, UC09, UC10**

ThingsBoard có sẵn hệ thống **Rule Engine** và **Alarms**:
1. Khi Node B phát hiện mở cửa (Reed switch) hoặc chuyển động (PIR) trong khi Shared Attribute `security_mode == 'AWAY'`.
2. Rule Engine của ThingsBoard tự động kích hoạt node `Create Alarm`:
   * **Alarm Type:** `INTRUSION_DETECTED`
   * **Severity:** `CRITICAL`
   * **Details:** `{"sensor": "REED_SWITCH", "message": "Phát hiện mở cửa khi đang ở chế độ AWAY!"}`
3. ThingsBoard lưu bản ghi vào bảng `alarm` (lưu lịch sử vi phạm để phục vụ **UC10**).
4. Spring Boot đăng ký WebSocket hoặc nhận thông báo từ ThingsBoard để gửi Push Notification / Rung chuông cảnh báo tới ứng dụng Android của cả gia đình (**UC09**).

---

## 3. CƠ SỞ DỮ LIỆU CỦA SPRING BOOT BACKEND (POSTGRESQL APP SCHEMA)

Vì ThingsBoard đã gánh toàn bộ Telemetry, Retain và Alarms, cơ sở dữ liệu nội bộ của Spring Boot chỉ cần tập trung vào việc **Quản lý Định danh (Identity), Xác thực (JWT), Phân quyền (RBAC) và Cấu trúc Nhà ở (Home Topology)**:

### 3.1. Sơ đồ ERD tối giản cho Spring Boot Backend

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : "has"
    USERS ||--o{ HOMES : "owns"
    HOMES ||--o{ HOME_MEMBERS : "includes"
    USERS ||--o{ HOME_MEMBERS : "joined_as"
    HOMES ||--o{ ROOMS : "contains"
    ROOMS ||--o{ DEVICE_MAPPINGS : "contains"

    USERS {
        bigserial id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar role "ROLE_ADMIN | ROLE_RESIDENT"
        boolean is_active
        timestamp created_at
    }

    REFRESH_TOKENS {
        bigserial id PK
        bigint user_id FK
        varchar token UK
        timestamp expiry_date
        boolean revoked
    }

    HOMES {
        bigserial id PK
        varchar name
        varchar address
        bigint owner_id FK
        varchar tb_customer_id "ID trên ThingsBoard"
        timestamp created_at
    }

    HOME_MEMBERS {
        bigserial id PK
        bigint home_id FK
        bigint user_id FK
        varchar role_in_home "OWNER | RESIDENT"
        timestamp joined_at
    }

    ROOMS {
        bigserial id PK
        bigint home_id FK
        varchar name
        varchar description
    }

    DEVICE_MAPPINGS {
        varchar id PK "node-a | node-b"
        bigint room_id FK
        varchar name "Tên hiển thị tiếng Việt"
        varchar tb_device_id "ThingsBoard UUID"
        varchar access_token "MQTT Access Token"
        varchar device_type "ENVIRONMENT | SECURITY"
    }
```

### 3.2. Script DDL cho Flyway (`backend/src/main/resources/db/migration/V1__init_schema.sql`)

```sql
-- 1. BẢNG USERS (Quản lý tài khoản đăng nhập)
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('ROLE_ADMIN', 'ROLE_RESIDENT')),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

-- 2. BẢNG REFRESH_TOKENS (Quản lý phiên JWT)
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(255) UNIQUE NOT NULL,
    expiry_date TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN DEFAULT FALSE
);

-- 3. BẢNG HOMES (Ngôi nhà)
CREATE TABLE IF NOT EXISTS homes (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    address VARCHAR(255),
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    tb_customer_id VARCHAR(64),
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

-- 4. BẢNG HOME_MEMBERS (Phân quyền người dùng thuộc nhà nào)
CREATE TABLE IF NOT EXISTS home_members (
    id BIGSERIAL PRIMARY KEY,
    home_id BIGINT NOT NULL REFERENCES homes(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_in_home VARCHAR(20) DEFAULT 'RESIDENT',
    joined_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_home_user UNIQUE (home_id, user_id)
);

-- 5. BẢNG ROOMS (Phòng trong nhà)
CREATE TABLE IF NOT EXISTS rooms (
    id BIGSERIAL PRIMARY KEY,
    home_id BIGINT NOT NULL REFERENCES homes(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255)
);

-- 6. BẢNG DEVICE_MAPPINGS (Liên kết thiết bị với ThingsBoard Device ID)
CREATE TABLE IF NOT EXISTS device_mappings (
    id VARCHAR(32) PRIMARY KEY, -- 'node-a', 'node-b'
    room_id BIGINT REFERENCES rooms(id) ON DELETE SET NULL,
    name VARCHAR(100) NOT NULL,
    tb_device_id VARCHAR(64) NOT NULL, -- UUID thiết bị trên ThingsBoard
    access_token VARCHAR(64) NOT NULL, -- Access Token dùng để ESP32 kết nối MQTT
    device_type VARCHAR(30) NOT NULL CHECK (device_type IN ('ENVIRONMENT', 'SECURITY'))
);

-- INDEXES
CREATE INDEX IF NOT EXISTS idx_home_members_lookup ON home_members (user_id, home_id);

-- DỮ LIỆU KHỞI TẠO MẪU (SEED DATA)
INSERT INTO users (id, username, email, password_hash, full_name, role)
VALUES 
(1, 'admin', 'admin@smarthome.local', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'Chủ Nhà (Admin)', 'ROLE_ADMIN'),
(2, 'resident', 'member@smarthome.local', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'Thành Viên (Resident)', 'ROLE_RESIDENT')
ON CONFLICT (id) DO NOTHING;

INSERT INTO homes (id, name, address, owner_id)
VALUES (1, 'Nhà Nhóm 9 - HUST', 'Tòa nhà B1 - Đại học Bách Khoa Hà Nội', 1)
ON CONFLICT (id) DO NOTHING;

INSERT INTO home_members (home_id, user_id, role_in_home)
VALUES 
(1, 1, 'OWNER'),
(1, 2, 'RESIDENT')
ON CONFLICT (home_id, user_id) DO NOTHING;

INSERT INTO rooms (id, home_id, name, description)
VALUES 
(1, 1, 'Phòng Khách', 'Khu vực đặt Node A (Môi trường & Tiện nghi)'),
(2, 1, 'Cửa Ra Vào', 'Khu vực đặt Node B (An ninh & Giám sát)')
ON CONFLICT (id) DO NOTHING;

INSERT INTO device_mappings (id, room_id, name, tb_device_id, access_token, device_type)
VALUES 
('node-a', 1, 'ESP32 Node A - Môi trường', 'node-a-tb-uuid', 'NODE_A_ACCESS_TOKEN', 'ENVIRONMENT'),
('node-b', 2, 'ESP32 Node B - An ninh', 'node-b-tb-uuid', 'NODE_B_ACCESS_TOKEN', 'SECURITY')
ON CONFLICT (id) DO NOTHING;
```

---

## 4. TỔNG KẾT LỢI ÍCH CỦA PHƯƠNG ÁN NÀY

1. **Hiệu năng nhẹ & Không ngốn RAM máy demo:**
   * Tệp `backend/docker-compose.yml` chỉ cần chạy **2 container**: `postgres:18` và `thingsboard-ce`.
   * Không cần dựng thêm MongoDB (tiết kiệm ~500MB–1GB RAM, giảm thiểu tối đa rủi ro laptop sinh viên bị treo khi thuyết trình).
2. **Không cần viết code thừa (No Wheel Reinvention):**
   * Toàn bộ thuật toán nén thời gian thực (Aggregation) để vẽ biểu đồ 7 ngày, cơ chế kiểm tra kết nối (LWT), lưu cờ Retain (Attributes) và hàng đợi RPC hai chiều $\le 2$s đều do ThingsBoard đảm nhiệm.
3. **Phân vai rõ ràng giữa 3 thành viên Nhóm 9:**
   * **Phạm Ngọc Hưng (Firmware ESP32):** Dùng Access Token của ThingsBoard, gửi telemetry lên `v1/devices/me/telemetry`, subscribe nhận lệnh RPC tại `v1/devices/me/rpc/request/+`, và đồng bộ Shared Attributes qua `v1/devices/me/attributes`.
   * **Khương Anh Tài (Backend):** Vận hành `docker-compose.yml` (ThingsBoard + Postgres), viết API Spring Boot cho Android App (Đăng nhập, Quản lý phòng) và gọi sang ThingsBoard REST Client để điều khiển và lấy biểu đồ.
   * **Bùi Trung Hoàng (Android):** Gọi các REST API tiếng Việt đơn giản từ Spring Boot Backend để dựng UI Jetpack Compose mượt mà.
