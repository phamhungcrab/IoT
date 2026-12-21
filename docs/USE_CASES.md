# TÀI LIỆU ĐẶC TẢ USE CASE VÀ PHÂN QUYỀN HỆ THỐNG SMART HOME IoT

> **Học phần:** IT4735 - IoT và Ứng dụng  
> **Đề tài:** Hệ thống nhà thông minh IoT dùng ESP32 và ứng dụng Android Kotlin: Giám sát môi trường, điều khiển thiết bị và tự động hóa cục bộ  
> **Nhóm thực hiện (Nhóm 9):**
>
> - Phạm Ngọc Hưng (20235342) – Thiết bị / Firmware ESP32 / Tích hợp phần cứng
> - Khương Anh Tài (20235421) – Backend / PostgreSQL / Mosquitto MQTT Broker / Deployment
> - Bùi Trung Hoàng (20235333) – Android Mobile App (Kotlin / Jetpack Compose) / Kiểm thử / Báo cáo
>
> **Tài liệu liên quan:**
>
> - [Đề cương chi tiết BT02](Bao_cao_BT02_IoT.docx)
> - [Kế hoạch phần cứng & firmware](PLAN_PHAN_CUNG_FIRMWARE.md)
> - [README tổng quan](../README.md)

---

## 1. TỔNG QUAN VÀ MỤC ĐÍCH

Tài liệu này xác định và đặc tả toàn bộ các trường hợp sử dụng (**Use Case**) của người dùng cuối (**End User**) đối với hệ thống Nhà thông minh IoT. Đây là cơ sở cốt lõi để:

1. Thiết kế giao diện người dùng (UI/UX) trên ứng dụng di động **Android (Kotlin / Jetpack Compose)**.
2. Thiết kế các điểm cuối REST API, kênh WebSocket và cấu trúc bảng cơ sở dữ liệu **PostgreSQL** ở tầng **Backend**.
3. Định nghĩa các tập lệnh MQTT, logic xử lý ngoại vi GPIO và luật tự động hóa biên (**Edge Rules**) trên **ESP32**.
4. Xây dựng các kịch bản kiểm thử tích hợp (End-to-End Test Plan) phục vụ nghiệm thu môn học.

---

## 2. XÁC ĐỊNH TÁC NHÂN (ACTORS) VÀ LÝ DO PHÂN QUYỀN

### 2.1. Danh sách Tác nhân

| Tác nhân (Actor)                                | Bản chất                | Mô tả vai trò                                                                                                                             |
| :---------------------------------------------- | :---------------------- | :---------------------------------------------------------------------------------------------------------------------------------------- |
| **Thành viên gia đình (Resident)**              | Con người (End User)    | Người sinh hoạt thường nhật trong nhà; có nhu cầu theo dõi vi khí hậu, bật/tắt thiết bị tiện nghi phục vụ sinh hoạt cá nhân.              |
| **Chủ nhà / Quản trị viên (Admin / Homeowner)** | Con người (End User)    | Người chịu trách nhiệm về an ninh, chi phí năng lượng và vận hành hệ thống nhà; quản lý cấu hình tự động hóa, tài khoản và an toàn chung. |
| **Hệ thống biên ESP32 (Edge Engine / System)**  | Hệ thống (System Actor) | Các vi điều khiển ESP32 (Node A và Node B) tự động thu thập cảm biến, tính toán và ra quyết định chấp hành tại chỗ độc lập với mạng.      |

---

## 3. SƠ ĐỒ USE CASE TỔNG QUÁT (USE CASE DIAGRAM)

```mermaid
flowchart LR
    subgraph Actors ["Tác nhân (Actors)"]
        Resident["Thành viên gia đình<br/>(Resident)"]
        Admin["Chủ nhà / Quản trị viên<br/>(Admin / Homeowner)"]
        EdgeSys["Hệ thống biên ESP32<br/>(System Actor / Edge)"]
    end

    subgraph System ["HỆ THỐNG NHÀ THÔNG MINH IoT (ESP32 - BACKEND - ANDROID)"]
        subgraph F1 ["1. Giám sát Môi trường & Thiết bị (Node A)"]
            UC01["UC01: Giám sát môi trường thời gian thực (DHT11, BH1750)"]
            UC02["UC02: Trực quan hóa biểu đồ lịch sử môi trường (24h/7 ngày)"]
            UC03["UC03: Theo dõi trạng thái kết nối phần cứng (Online/Offline/LWT)"]
        end

        subgraph F2 ["2. Điều khiển Tiện nghi & Cơ cấu chấp hành"]
            UC04["UC04: Điều khiển bật/tắt Đèn và Quạt từ xa (Kèm phản hồi trạng thái)"]
            UC05["UC05: Chuyển đổi linh hoạt chế độ Auto / Manual"]
            UC06["UC06: Điều khiển đóng/mở chốt cửa phòng từ xa (Servo SG90)"]
        end

        subgraph F3 ["3. Giám sát An ninh & Báo động (Node B)"]
            UC07["UC07: Bật/Tắt chế độ An ninh (Chuyển đổi Home / Away)"]
            UC08["UC08: Giám sát trạng thái cửa (Reed switch) & chuyển động (PIR)"]
            UC09["UC09: Phát cảnh báo đột nhập khẩn cấp (Push Notification & Buzzer)"]
            UC10["UC10: Tra cứu nhật ký sự kiện an ninh & cảnh báo"]
        end

        subgraph F4 ["4. Tự động hóa thông minh & Xử lý biên"]
            UC11["UC11: Cấu hình ngưỡng tự động hóa (Hysteresis cho Đèn & Quạt)"]
            UC12["UC12: Thực thi tự động hóa cục bộ khi mất kết nối (Edge Rules)"]
        end

        subgraph F5 ["5. Quản trị hệ thống & Tài khoản"]
            UC13["UC13: Đăng nhập, xác thực và phân quyền tài khoản (JWT)"]
            UC14["UC14: Quản lý thành viên & cấu hình thiết bị"]
        end
    end

    %% Quan hệ giữa Resident và Use Cases
    Resident --> UC01
    Resident --> UC02
    Resident --> UC04
    Resident --> UC05
    Resident --> UC06
    Resident --> UC08
    Resident --> UC13

    %% Quan hệ giữa Admin và Use Cases
    Admin --> UC01
    Admin --> UC02
    Admin --> UC03
    Admin --> UC04
    Admin --> UC05
    Admin --> UC06
    Admin --> UC07
    Admin --> UC08
    Admin --> UC09
    Admin --> UC10
    Admin --> UC11
    Admin --> UC13
    Admin --> UC14

    %% Quan hệ Hệ thống / Edge
    EdgeSys --> UC03
    EdgeSys --> UC09
    EdgeSys --> UC12

    %% Quan hệ phụ thuộc
    UC11 -.->|cấu hình cho| UC12
    UC07 -.->|kích hoạt điều kiện| UC09
```

---

## 4. BẢNG DANH MỤC USE CASE VÀ MA TRẬN PHÂN QUYỀN

### 4.1. Bảng tóm tắt danh mục Use Case

| Mã UC    | Tên Use Case                                   | Phân hệ / Thiết bị         | Tác nhân chính  | Mức độ ưu tiên  |
| :------- | :--------------------------------------------- | :------------------------- | :-------------- | :-------------: |
| **UC01** | Giám sát môi trường thời gian thực             | Node A / DHT11, BH1750     | Resident, Admin |  **Must Have**  |
| **UC02** | Xem biểu đồ lịch sử môi trường                 | Backend / PostgreSQL       | Resident, Admin |  **Must Have**  |
| **UC03** | Theo dõi trạng thái phần cứng (Online/Offline) | Node A, B / MQTT LWT       | Admin           |  **Must Have**  |
| **UC04** | Điều khiển bật/tắt Đèn & Quạt từ xa            | Node A / LED, MOSFET Quạt  | Resident, Admin |  **Must Have**  |
| **UC05** | Chuyển đổi chế độ Auto / Manual                | Node A / Edge Logic        | Resident, Admin |  **Must Have**  |
| **UC06** | Điều khiển chốt cửa phòng (Servo SG90)         | Node B / Servo             | Resident, Admin | **Should Have** |
| **UC07** | Bật/Tắt chế độ an ninh (Home / Away)           | Node B / App, Switch       | Admin           |  **Must Have**  |
| **UC08** | Giám sát cửa và chuyển động thời gian thực     | Node B / Reed switch, PIR  | Resident, Admin |  **Must Have**  |
| **UC09** | Nhận thông báo cảnh báo đột nhập               | Node B / Buzzer, App Alert | Admin, Resident |  **Must Have**  |
| **UC10** | Tra cứu nhật ký an ninh & cảnh báo             | Backend / PostgreSQL       | Admin           | **Should Have** |
| **UC11** | Cấu hình ngưỡng tự động hóa (Hysteresis)       | Node A / Backend / App     | Admin           |  **Must Have**  |
| **UC12** | Tự động hóa cục bộ khi mất mạng (Edge Rules)   | Node A, Node B (ESP32)     | Edge System     |  **Must Have**  |
| **UC13** | Đăng nhập và xác thực phiên làm việc           | Backend / Spring Security  | Resident, Admin |  **Must Have**  |
| **UC14** | Quản lý thiết bị & phân quyền tài khoản        | Backend / Database         | Admin           | **Could Have**  |

### 4.2. Ma trận phân quyền chi tiết (Access Control Matrix)

| Chức năng chi tiết                                       | Thành viên (Resident) | Chủ nhà (Admin) | Ghi chú an toàn & kỹ thuật                    |
| :------------------------------------------------------- | :-------------------: | :-------------: | :-------------------------------------------- |
| Xem Dashboard nhiệt độ, độ ẩm, độ sáng                   |      ✔ Cho phép       |   ✔ Cho phép    | Phục vụ tiện nghi cá nhân.                    |
| Bật/tắt Đèn LED, Quạt 5V ở chế độ MANUAL                 |      ✔ Cho phép       |   ✔ Cho phép    | Phản hồi trạng thái xác nhận $\le 2$s.        |
| Chuyển Auto/Manual cho Đèn và Quạt                       |      ✔ Cho phép       |   ✔ Cho phép    | Chuyển tạm thời theo nhu cầu cá nhân.         |
| Mở chốt cửa phòng bằng Servo SG90                        |    ⚠️ Cần xác thực    |  ✔ Toàn quyền   | Tránh trẻ nhỏ mở cửa tùy tiện.                |
| Bật/Tắt chế độ an ninh AWAY                              |      ❌ Bị chặn       |  ✔ Toàn quyền   | Ngăn ngừa việc vô tình kích hoạt báo động.    |
| Tắt chuông còi báo động (Buzzer) khi đang hú             |    ⚠️ Nhập mã PIN     |  ✔ Toàn quyền   | Xử lý khẩn cấp khi xảy ra báo động nhầm.      |
| Điều chỉnh ngưỡng $T_{high}, T_{low}, L_{low}, L_{high}$ |      ❌ Bị chặn       |  ✔ Toàn quyền   | Cấu hình tham số vận hành tự động của Node A. |
| Xem lịch sử telemetry vi khí hậu (7 ngày)                |      ✔ Cho phép       |   ✔ Cho phép    | Biểu đồ trực quan hóa dữ liệu.                |
| Xem nhật ký vi phạm an ninh (Audit Logs)                 |      ❌ Bị chặn       |  ✔ Toàn quyền   | Bảo vệ dữ liệu giám sát của chủ hộ.           |
| Thêm/bớt Node ESP32 hoặc cấp quyền tài khoản             |      ❌ Bị chặn       |  ✔ Toàn quyền   | Quản trị hạ tầng hệ thống.                    |

---

## 5. ĐẶC TẢ CHI TIẾT CÁC USE CASE (BACKEND VERSION)

### 5.0. Sơ đồ Use Case chi tiết cho các Use Case trọng tâm

Dưới đây là sơ đồ Use Case UML chuẩn cho 4 cụm chức năng cốt lõi đã được tinh chỉnh theo kiến trúc Backend & IoT Platform (ThingsBoard):

```mermaid
flowchart TB
    %% Actors
    Resident["👤 Thành viên gia đình<br/>(Resident)"]
    Admin["👤 Chủ nhà / Quản trị viên<br/>(Admin / Homeowner)"]
    NodeA["🤖 ESP32 Node A<br/>(Môi trường & Actuator)"]
    NodeB["🤖 ESP32 Node B<br/>(An ninh & Edge)"]
    Intruder["🥷 Kẻ xâm nhập<br/>(Physical Trigger)"]

    subgraph Boundaries ["HỆ THỐNG SMART HOME IoT (BACKEND & PLATFORM)"]
        %% UC01
        subgraph GroupUC01 ["Phân hệ Giám sát Môi trường"]
            UC01(["UC01: Giám sát môi trường thời gian thực"])
            UC01_Config(["UC01.1: Cấu hình chu kỳ đọc/gửi Telemetry"])
            UC01_DB(["UC01.2: Lưu bản ghi Telemetry vào DB"])
            UC01_WS(["UC01.3: Đẩy dữ liệu qua WebSocket tới App"])
            UC01_Warn(["UC01.4: Cảnh báo mất tín hiệu cảm biến (valid=false)"])
        end

        %% UC04
        subgraph GroupUC04 ["Phân hệ Điều khiển Thiết bị"]
            UC04(["UC04: Điều khiển bật/tắt thiết bị thủ công"])
            UC_Auth(["Xác thực quyền hạn (JWT)"])
            UC04_RPC(["UC04.1: Gửi lệnh RPC đến IoT Platform"])
            UC04_Resp(["UC04.2: Nhận phản hồi trạng thái thực tế từ phần cứng"])
            UC04_Timeout(["UC04.3: Xử lý Timeout (>= 3s) và rollback"])
        end

        %% UC07 & UC09
        subgraph GroupSecurity ["Phân hệ An ninh & Báo động"]
            UC07(["UC07: Đặt chế độ an ninh AWAY"])
            UC09(["UC09: Phát cảnh báo đột nhập khẩn cấp"])
            UC09_Edge(["UC09.1: Xử lý biên tại chỗ (Buzzer hú & LED chớp)"])
            UC09_Pub(["UC09.2: Publish sự kiện khẩn cấp qua MQTT"])
            UC09_Push(["UC09.3: Đẩy Alert qua WebSocket/Push tới App"])
            UC09_Log(["UC09.4: Ghi nhật ký vi phạm an ninh"])
            UC09_Offline(["UC09.5: Cảnh báo độc lập khi mất mạng (Edge Fallback)"])
        end

        %% UC11 & UC12
        subgraph GroupAutomation ["Phân hệ Tự động hóa & Luật biên"]
            UC11(["UC11: Cấu hình ngưỡng tự động hóa"])
            UC12(["UC12: Thực thi tự động hóa cục bộ tại Edge"])
            UC12_Fan(["UC12.1: Tự động điều khiển Quạt theo nhiệt độ (Hysteresis)"])
            UC12_Lamp(["UC12.2: Tự động điều khiển Đèn theo độ sáng (Hysteresis)"])
            UC12_Offline(["UC12.3: Hoạt động tự động khi offline"])
        end
    end

    %% Tương tác UC01
    Resident --> UC01
    Admin --> UC01
    Admin --> UC01_Config
    NodeA --> UC01
    UC01 -.->|"<<include>>"| UC01_DB
    UC01 -.->|"<<include>>"| UC01_WS
    UC01_Warn -.->|"<<extend>>"| UC01
    UC01_Config -.->|"<<extend>>"| UC01

    %% Tương tác UC04
    Resident --> UC04
    Admin --> UC04
    UC04 -.->|"<<include>>"| UC_Auth
    UC04 -.->|"<<include>>"| UC04_RPC
    UC04_RPC --> NodeA
    NodeA --> UC04_Resp
    UC04 -.->|"<<include>>"| UC04_Resp
    UC04_Timeout -.->|"<<extend>>"| UC04

    %% Tương tác UC07 & UC09
    Admin --> UC07
    UC07 --> NodeB
    Intruder --> UC09
    UC09 --> NodeB
    UC09 -.->|"<<include>>"| UC09_Edge
    UC09 -.->|"<<include>>"| UC09_Pub
    UC09 -.->|"<<include>>"| UC09_Push
    UC09 -.->|"<<include>>"| UC09_Log
    UC09_Offline -.->|"<<extend>>"| UC09
    UC09_Push --> Resident
    UC09_Push --> Admin

    %% Tương tác UC11 & UC12
    Admin --> UC11
    UC11 --> NodeA
    UC11 -.->|cấu hình cho| UC12
    NodeA --> UC12
    UC12 -.->|"<<include>>"| UC12_Fan
    UC12 -.->|"<<include>>"| UC12_Lamp
    UC12_Offline -.->|"<<extend>>"| UC12
```

---

### 5.1. UC01: Giám sát môi trường thời gian thực

- **Mục tiêu:** Cung cấp dữ liệu vi khí hậu realtime tới người dùng và lưu trữ dữ liệu chuỗi thời gian.
- **Tác nhân:** Thành viên gia đình (Resident), Chủ nhà (Admin), ESP32 Node A.
- **Sơ đồ tuần tự (Sequence Diagram):**

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng (App)
    participant App as Android Client
    participant BE as Spring Boot Backend
    participant DB as PostgreSQL
    participant NodeA as ESP32 Node A

    Note over NodeA: Chu kỳ do người xem cấu hình (vd: 5s)
    NodeA->>NodeA: Đọc DHT11 (GPIO16) & BH1750 (I2C)
    alt Dữ liệu hợp lệ (valid = true)
        NodeA->>BE: MQTT Publish (smarthome/v1/node-a/telemetry)
        BE->>DB: INSERT INTO telemetry (temp, hum, lux, recorded_at)
        BE->>App: WebSocket Broadcast (telemetry payload)
        App->>User: Cập nhật giao diện Dashboard
    else Cảm biến trả về NaN / Lỗi (valid = false)
        NodeA->>BE: MQTT Publish (valid: false, error_code)
        BE->>App: WebSocket Push: "Cảm biến mất tín hiệu"
        App->>User: Hiển thị cảnh báo sensor lỗi (giữ giá trị cũ)
    end
```

- **Luồng sự kiện chính (Main Flow):**
  1. Cứ mỗi chu kỳ do người xem cấu hình, Node A đọc dữ liệu từ cảm biến DHT11 (GPIO16) và BH1750 (I2C SDA-21, SCL-22).
  2. Backend nhận bản tin, kiểm tra tính toàn vẹn, lưu một bản ghi vào bảng `telemetry` trong PostgreSQL, đồng thời đẩy dữ liệu qua WebSocket tới các ứng dụng Android đang lắng nghe.
  3. Ứng dụng Android cập nhật tức thời các widget đo nhiệt độ, độ ẩm và độ sáng trên giao diện Dashboard.
- **Luồng ngoại lệ (Exception Flow):**
  - _Lỗi đọc cảm biến:_ Nếu cảm biến DHT11 trả về `NaN` hoặc lỗi giao tiếp, firmware gắn cờ `valid = false`. Backend ghi nhận lỗi; ứng dụng Android hiển thị chỉ số cũ kèm cảnh báo _"Cảm biến đang mất tín hiệu"_, không hiển thị số 0 giả mạo.

---

### 5.2. UC04: Điều khiển bật/tắt thiết bị thủ công kèm xác nhận trạng thái

- **Mục tiêu:** Thay đổi trạng thái đèn hoặc quạt qua điện thoại và phản hồi trạng thái thực tế từ phần cứng trong vòng $\le 2$ giây.
- **Tác nhân:** Resident, Admin, ESP32 Node A.
- **Sơ đồ tuần tự (Sequence Diagram):**

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng
    participant App as Android Client
    participant BE as Spring Boot Backend
    participant TB as ThingsBoard / Broker
    participant NodeA as ESP32 Node A (MOSFET/LED)

    User->>App: Bấm nút bật/tắt Quạt hoặc Đèn (component SDUI "switch")
    App->>BE: HTTP POST /smarthome/api/v1/devices/rpc/command (JWT, {"device_id": "...", "method": "setFan", "params": {"enabled": true}})
    BE->>BE: Xác thực JWT, RBAC (thành viên nhà) + đối chiếu rpc-manifest (min_role, params_schema)
    BE->>TB: ThingsBoard two-way RPC (method: setFan, params: {enabled: true}, timeout 9s)
    TB->>NodeA: MQTT v1/devices/me/rpc/request/{requestId}
    NodeA->>NodeA: Kích GPIO25 (MOSFET quạt) hoặc GPIO26 (LED), tự chuyển MANUAL
    NodeA->>NodeA: Đọc lại chân output để kiểm tra trạng thái thực tế
    NodeA->>TB: MQTT v1/devices/me/rpc/response/{requestId} ({"success": true, "mode": "MANUAL", "fan_on": true, ...})
    TB->>BE: Kết quả RPC phản hồi từ phần cứng
    BE->>BE: Ghi control_logs (status APPLIED/REJECTED/TIMEOUT, latency_ms)
    BE-->>App: HTTP 200 (status: APPLIED, response_payload: {fan_on: true, ...}, latency_ms)
    App->>User: Cập nhật công tắc theo trạng thái thiết bị báo về

    Note over App,NodeA: Luồng ngoại lệ: Quá thời gian chờ
    alt Không nhận được phản hồi trong thời gian chờ
        BE-->>App: HTTP 408 (rpc.error.timeout) / 502 (upstream lỗi)
        App->>User: Giữ nguyên trạng thái cũ & thông báo thiết bị không phản hồi
    end
```

- **Luồng sự kiện chính (Main Flow):**
  1. Người dùng bấm công tắc bật Quạt trên thẻ "Điều khiển thiết bị" (giao diện do `rpc-manifest` quy định).
  2. Ứng dụng gửi `POST /smarthome/api/v1/devices/rpc/command` với token JWT hợp lệ.
  3. Backend xác thực quyền, kiểm tra tham số theo `rpc-manifest`, gửi two-way RPC qua ThingsBoard.
  4. Nhận dữ liệu phản hồi từ phần cứng qua kênh phản hồi trạng thái.
  5. Backend nhận phản hồi, đối chiếu thời gian phản hồi và chuyển tiếp về ứng dụng.
- **Luồng ngoại lệ (Exception Flow):**
  - _Quá thời gian chờ (Timeout):_ Nếu sau 3 giây ứng dụng không nhận được bản tin xác nhận (do mất kết nối hoặc ESP32 mất nguồn), công tắc sẽ tự gạt về trạng thái cũ kèm thông báo: _"Không thể điều khiển thiết bị, vui lòng kiểm tra kết nối phần cứng!"_.

---

### 5.3. UC07 & UC09: Kích hoạt chế độ Vắng nhà và Cảnh báo đột nhập

- **Mục tiêu:** Bảo vệ ngôi nhà khi không có người; tự động kích hoạt còi báo động tại chỗ và báo động về điện thoại khi có sự cố mở cửa hoặc phát hiện chuyển động.
- **Tác nhân:** Chủ nhà (Admin), Kẻ xâm nhập (tác động vật lý), ESP32 Node B.
- **Sơ đồ tuần tự (Sequence Diagram):**

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Chủ nhà (Admin)
    actor Intruder as Kẻ xâm nhập
    participant App as Android Client
    participant BE as Spring Boot Backend
    participant TB as ThingsBoard / Broker
    participant NodeB as ESP32 Node B (Reed / PIR / Buzzer)

    Note over Admin,NodeB: Giai đoạn 1: Đặt chế độ AWAY
    Admin->>App: Gạt công tắc chuyển sang chế độ AWAY
    App->>BE: HTTP POST /api/v1/security/mode ({"mode": "AWAY"})
    BE->>TB: RPC / Command đặt chế độ an ninh
    TB->>NodeB: MQTT Message (security_mode: "AWAY")
    NodeB->>NodeB: Cập nhật cờ nội bộ AWAY=true & Bật LED đỏ báo hiệu

    Note over Intruder,NodeB: Giai đoạn 2: Xâm nhập & Cảnh báo tức thì
    Intruder->>NodeB: Cạy cửa (Reed switch hở) HOẶC Chuyển động (PIR)
    critical Xử lý biên tức thời (Edge Rule)
        NodeB->>NodeB: Kích hoạt Active Buzzer (GPIO18) hú dồn dập & LED chớp
    end

    alt Trạng thái Online (Có kết nối mạng)
        NodeB->>TB: MQTT Publish Event (smarthome/v1/node-b/event)
        TB->>BE: Chuyển tiếp bản tin sự kiện an ninh
        BE->>BE: Lưu sự kiện vào bảng security_events
        BE->>App: WebSocket / Push Notification khẩn cấp
        App->>Admin: Phát âm thanh báo động lớn & Popup cảnh báo đột nhập!
    else Trạng thái Offline (Mất mạng Internet/Wi-Fi)
        Note over NodeB: Còi Buzzer vẫn hú tại chỗ để xua đuổi kẻ gian!
        Note over NodeB: Lưu cờ sự kiện; khi mạng phục hồi tự kết nối lại & đồng bộ lên Backend
    end
```

- **Luồng sự kiện chính (Main Flow):**
  1. Một request yêu cầu đặt chế độ AWAY của nhà thông minh từ Chủ nhà.
  2. Node B chuyển cờ an ninh nội bộ sang `AWAY` và bật LED đỏ báo hiệu trạng thái sẵn sàng bảo vệ.
  3. **Kịch bản có xâm nhập:** Kẻ gian cạy cửa, nam châm tách khỏi cảm biến từ Reed switch (GPIO32 chuyển sang mức logic OPEN), hoặc cảm biến PIR (GPIO27) phát hiện chuyển động.
  4. **Xử lý biên tức thời (Edge Rule):** Node B lập tức kích hoạt Active Buzzer (GPIO18) kêu ngắt quãng dồn dập và nhấp nháy LED cảnh báo để xua đuổi kẻ gian.
  5. Node B publish sự kiện khẩn cấp lên topic `smarthome/v1/node-b/event` với payload: `{"event": "INTRUSION_DETECTED", "sensor": "REED_SWITCH"}`.
  6. Backend ghi nhật ký vào bảng `security_events` và phát tín hiệu báo động khẩn cấp về ứng dụng Android qua dịch vụ thông báo đẩy / WebSocket.
  7. Điện thoại của Admin và các thành viên gia đình phát âm thanh cảnh báo lớn và hiển thị popup cảnh báo đột nhập.
- **Luồng sự kiện thay thế (Alternative Flow - Mất mạng Internet/Wi-Fi):**
  - Tại bước 6, nếu đường truyền mạng hoặc broker bị gián đoạn, bản tin MQTT không gửi đi được. **Tuy nhiên bước 4 vẫn hoạt động 100% độc lập tại chỗ**: còi Buzzer vẫn hú to và đèn vẫn chớp. Khi mạng phục hồi, Node B tự kết nối lại và gửi bản tin sự kiện tồn đọng về server.

---

### 5.4. UC11 & UC12: Cấu hình ngưỡng tự động hóa và Thực thi luật biên cục bộ

- **Mục tiêu:** Tự động duy trì môi trường sống thoải mái, tiết kiệm điện năng và không bao giờ bị gián đoạn do đứt cáp quang hay mất Internet.
- **Tác nhân:** Chủ nhà (Admin), ESP32 Node A (Edge Engine).
- **Tiền điều kiện:** Node A đang ở chế độ `AUTO`.
- **Quy tắc trễ (Hysteresis Rules) được cấu hình:**
  - _Tự động làm mát:_ Bật quạt khi nhiệt độ $T \ge 30^\circ\text{C}$; Tắt quạt khi $T < 28^\circ\text{C}$ (ngăn quạt đóng ngắt liên tục quanh ngưỡng $30^\circ\text{C}$).
  - _Tự động chiếu sáng:_ Bật đèn khi ánh sáng $L < 100\text{ lux}$; Tắt đèn khi $L > 150\text{ lux}$.
- **Sơ đồ tuần tự (Sequence Diagram):**

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Chủ nhà (Admin)
    participant App as Android Client
    participant BE as Spring Boot Backend
    participant TB as ThingsBoard / Broker
    participant NodeA as ESP32 Node A (Edge Rules)

    Admin->>App: Cài đặt ngưỡng: T_high=30, T_low=28, L_low=100, L_high=150
    App->>BE: HTTP PUT /api/v1/devices/node-a/thresholds
    BE->>BE: Lưu ngưỡng vào DB (bảng automation_configs)
    BE->>TB: Publish cấu hình mới
    TB->>NodeA: MQTT Command cập nhật thông số ngưỡng
    NodeA->>NodeA: Lưu ngưỡng vào RAM/NVS Flash

    Note over NodeA: Vận hành tự động tại biên (Edge Engine)
    loop Mỗi chu kỳ đọc cảm biến
        NodeA->>NodeA: Đọc nhiệt độ T và độ sáng L
        alt T >= 30°C và Quạt đang tắt
            NodeA->>NodeA: Bật quạt (GPIO25 HIGH qua MOSFET)
            NodeA->>TB: Publish state: fan_on=true (nếu có mạng)
        else T < 28°C và Quạt đang bật
            NodeA->>NodeA: Tắt quạt (GPIO25 LOW)
            NodeA->>TB: Publish state: fan_on=false (nếu có mạng)
        end
    end
    Note over NodeA: Khi mất mạng / Broker sập: Logic trên vẫn chạy 100% độc lập!
```

- **Luồng sự kiện chính (Main Flow):**
  1. Admin truy cập màn hình Cài đặt tự động hóa trên Android App, điều chỉnh ngưỡng và bấm **Lưu cấu hình**.
  2. Backend gửi thông số ngưỡng mới xuống Node A qua topic `smarthome/v1/node-a/command`.
  3. Node A cập nhật các biến ngưỡng vào bộ nhớ RAM (hoặc flash NVS) và áp dụng ngay trong vòng lặp điều khiển tiếp theo.
  4. Khi cảm biến DHT11 ghi nhận nhiệt độ phòng tăng lên $30.5^\circ\text{C}$, logic so sánh ngưỡng trên ESP32 tự động kích hoạt GPIO25 bật quạt mà không cần chờ lệnh từ Backend.
  5. Node A phát bản tin cập nhật trạng thái `fan_on: true` về Backend và App để người dùng quan sát.
- **Khả năng chịu lỗi khi mất mạng (Edge Resilience - Nghiệm thu BT02):**
  - Ngắt Access Point Wi-Fi hoặc tắt dịch vụ Mosquitto.
  - Tác động nhiệt độ (dùng máy sấy) hoặc che cảm biến ánh sáng BH1750.
  - Node A vẫn tự động bật/tắt tải ngoại vi bình thường, chứng minh tính độc lập của tầng Edge.

---
