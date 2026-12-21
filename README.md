# Hệ thống nhà thông minh IoT với ESP32 và Android Kotlin

> **Đề tài của Nhóm 9:** Giám sát môi trường, điều khiển thiết bị và tự động hóa cục bộ bằng ESP32, ThingsBoard, Spring Boot và ứng dụng Android.
>
> **Trạng thái (cập nhật 21/12/2026):** Hệ thống đã chạy end-to-end trên môi trường thật: 2 ESP32 (`Node A Môi trường`, `Node B An ninh`) → **ThingsBoard CE** (MQTT over WSS `broker.taika.id.vn`) → **Kafka** → **Spring Boot BFF** (`https://api.taika.id.vn`) → **Android Kotlin/Compose** (REST + WebSocket STOMP). Chi tiết công nghệ & luồng dữ liệu cho người mới: [docs/BACKEND_STACK_AND_RPC_SDUI_GUIDE.md](docs/BACKEND_STACK_AND_RPC_SDUI_GUIDE.md).

> **Ghi chú lịch sử kiến trúc:**
>
> Các mô tả dùng **Mosquitto + Node.js/Express + 12 custom topic `smarthome/v1/{device_id}/...`** trong [contracts/mqtt-v1.md](contracts/mqtt-v1.md) là kiến trúc **`LEGACY / REFERENCE`** của giai đoạn đề cương BT02, chỉ giữ để đối chiếu ngữ nghĩa dữ liệu. Kiến trúc đang chạy dùng **ThingsBoard built-in MQTT API** (`v1/devices/me/telemetry`, `v1/devices/me/attributes`, `v1/devices/me/rpc/request/+`) và Backend Spring Boot (mã nguồn trên nhánh `origin/smarthome-backend`, đã deploy live nhưng chưa merge vào `main`).

## 1. Giới thiệu

Dự án hướng tới xây dựng một hệ thống nhà thông minh cho phép người dùng theo dõi các thông số môi trường, quan sát trạng thái thiết bị và điều khiển các cơ cấu chấp hành bằng điện thoại Android.

Hệ thống sử dụng các nút **ESP32** để thu thập dữ liệu cảm biến và gửi lên nền tảng IoT **ThingsBoard CE** qua **MQTT (WSS/TLS)**. **Backend Spring Boot** (BFF) quản lý người dùng/nhà/phòng/thiết bị trong **PostgreSQL**, nhận luồng telemetry qua **Kafka**, đẩy realtime xuống app qua **WebSocket STOMP**, và chuyển lệnh điều khiển xuống thiết bị bằng **ThingsBoard two-way RPC**. Ứng dụng **Android viết bằng Kotlin/Jetpack Compose** cung cấp giao diện giám sát và điều khiển. **Node A sử dụng DHT11 có sẵn** để đo nhiệt độ/độ ẩm; đây là điều chỉnh thực tế so với phương án cảm biến ghi trong đề cương BT02.

Điểm nhấn của đề tài là **tự động hóa cục bộ (edge rules)**: ESP32 có thể xử lý một số quy tắc ngay trên thiết bị để tiếp tục phản ứng với điều kiện cảm biến khi kết nối đến backend hoặc Internet bị gián đoạn.

Tài liệu định hướng chung: [Báo cáo BT02 – Đề cương thuyết minh chi tiết đề tài](docs/Bao_cao_BT02_IoT.docx). **Kế hoạch phần cứng/firmware chi tiết**: [docs/PLAN_PHAN_CUNG_FIRMWARE.md](docs/PLAN_PHAN_CUNG_FIRMWARE.md).

## 2. Mục tiêu và đối tượng sử dụng

- **Thành viên gia đình:** Xem nhiệt độ, độ ẩm, độ sáng, trạng thái an ninh/chuyển động và điều khiển đèn/quạt trên điện thoại.
- **Chủ nhà / quản trị viên:** Chuyển chế độ **Home/Away**, cấu hình ngưỡng tự động, xem lịch sử dữ liệu và nhận cảnh báo an ninh.
- **Mục tiêu kỹ thuật:** Kết nối cảm biến – ESP32 – MQTT – backend – ứng dụng; hỗ trợ phản hồi trạng thái, lưu lịch sử và tự kết nối lại sau gián đoạn mạng.

## 3. Chức năng dự kiến

| Nhóm chức năng | Mô tả |
| --- | --- |
| Thu thập dữ liệu | Đọc **nhiệt độ, độ ẩm, độ sáng và chuyển động** từ các cảm biến. |
| Giám sát | Hiển thị dữ liệu gần thời gian thực và trạng thái **online/offline** của các nút ESP32 trên Android. |
| Điều khiển từ xa | Bật/tắt hoặc điều khiển **LED, quạt mini 12V, servo, buzzer** qua ứng dụng và nhận phản hồi trạng thái. |
| Tự động hóa cục bộ | Thực thi **edge rules** trên ESP32, không phụ thuộc hoàn toàn vào backend. |
| Chế độ an ninh | Hỗ trợ **Home/Away**; phát cảnh báo khi phát hiện chuyển động (PIR) trong chế độ **Away**. |
| Lịch sử và thống kê | Lưu dữ liệu cảm biến, trạng thái thiết bị; truy vấn theo khoảng thời gian qua API. |
| Phục hồi kết nối | Tự kết nối lại **Wi-Fi/MQTT** sau khi Access Point hoặc broker hoạt động trở lại. |
| Xác thực và hiển thị | Dự kiến xác thực thiết bị, kiểm soát truy cập và trực quan hóa dữ liệu trên ứng dụng. |

## 4. Kiến trúc hệ thống (đang chạy)

Hệ thống gồm bốn lớp **thiết bị/edge – mạng/kết nối – nền tảng/middleware – ứng dụng**. Hai nút ESP32 được tách theo chức năng để firmware phát triển độc lập; chúng chỉ nói chuyện với ThingsBoard, **không cần nối dây trực tiếp với nhau**.

```mermaid
flowchart TB
    subgraph E["1. THIẾT BỊ / EDGE"]
        direction LR
        SA["DHT11 thực · BH1750 / LDR"] --> A["ESP32 NODE A<br/>Môi trường · Tiện nghi<br/>AUTO/MANUAL · Edge rules"]
        A --> OA["LED · Quạt 12V (D4184)"]
        SB["PIR · Home/Away"] --> B["ESP32 NODE B<br/>An ninh · Cửa<br/>AWAY · Edge rules"]
        B --> OB["Buzzer · Servo · LED"]
    end
    subgraph P["2-3. NỀN TẢNG / MIDDLEWARE (Docker Compose)"]
        TB["ThingsBoard CE<br/>MQTT/WSS · RPC · OTA"] -->|"Rule Chain → Kafka"| KF["Apache Kafka"]
        KF --> API["Spring Boot 4 BFF<br/>REST /smarthome/api/v1 · STOMP /smarthome/ws"]
        API <--> DB[("PostgreSQL 17 + Flyway")]
        API <--> RD[("Redis cache / nonce")]
        API -->|"REST client: provision, attributes,<br/>timeseries, two-way RPC"| TB
    end
    subgraph U["4. ỨNG DỤNG"]
        APP["Android Kotlin<br/>Jetpack Compose · MVVM"]
    end
    A <-->|"MQTT over WSS"| TB
    B <-->|"MQTT over WSS"| TB
    API <-->|"HTTPS REST + WSS STOMP (Cloudflare)"| APP
```

**Phân chia phần cứng:**

| Node | Đầu vào | Đầu ra | Hoạt động tự động cục bộ |
| --- | --- | --- | --- |
| **Node A – Môi trường** | **DHT11 thật**, BH1750 thật / LDR mô phỏng; **DHT22 chỉ thay thế mô phỏng Wokwi** | LED, quạt mini 12V qua MOSFET D4184 | Bật/tắt đèn/quạt theo ngưỡng có hysteresis; Auto/Manual |
| **Node B – An ninh** | PIR HC-SR501, công tắc Home/Away dự kiến *(đã bỏ reed switch)* | Buzzer, servo SG90, LED trạng thái | Cảnh báo khi PIR phát hiện chuyển động trong Away ngay cả khi broker không hoạt động |

**Luồng chính:**
- **Giám sát:** ESP32 → ThingsBoard → Kafka → Spring Boot (lưu snapshot vào PostgreSQL + broadcast STOMP `/topic/homes/{homeId}/telemetry`) → Android.
- **Điều khiển:** Android → `POST /smarthome/api/v1/devices/rpc/command` → Spring Boot kiểm tra quyền + `rpc-manifest` → ThingsBoard two-way RPC → ESP32 → phản hồi **trạng thái thực tế** về app.
- Khi mất ThingsBoard/backend, quy tắc cục bộ của từng ESP32 vẫn hoạt động; thông báo từ xa có thể bị gián đoạn.

**Phạm vi MVP:** Wi-Fi 2,4 GHz, router/AP trong nhà; không yêu cầu gateway Zigbee/Thread. Phân chia node, chân GPIO, vật tư và trạng thái thiết kế xem [**Kế hoạch phần cứng & firmware – Phạm Ngọc Hưng**](docs/PLAN_PHAN_CUNG_FIRMWARE.md).

## 5. Công nghệ đang sử dụng

| Thành phần | Công nghệ / công cụ |
| --- | --- |
| Vi điều khiển | **2 ESP32 DevKit**: Node A môi trường, Node B an ninh |
| Kết nối thiết bị | **Wi-Fi 2,4 GHz**, **MQTT over WSS/TLS** tới ThingsBoard, payload **JSON**; cấp phát thiết bị bằng **X.509 + chữ ký ECDSA** (qua Serial hoặc **BLE GATT**) |
| Firmware và mô phỏng | **PlatformIO (Arduino C++)**, **Wokwi**; OTA qua **ThingsBoard Native OTA** |
| Nền tảng IoT | **ThingsBoard CE** (device, telemetry, attributes, two-way RPC, OTA package) |
| Backend | **Java 21 · Spring Boot 4.1** (Web, Security + JWT `jjwt`, Data JPA, Validation, WebSocket STOMP, Kafka, Data Redis, Actuator), **SpringDoc OpenAPI**, `thingsboard-ce-client 4.4.2`, **BouncyCastle** (PKI X.509) |
| Dữ liệu & hàng đợi | **PostgreSQL** + **Flyway** migration, **Apache Kafka** (luồng telemetry/lifecycle/alert), **Redis** (cache rpc-schema, nonce provisioning) |
| Ứng dụng Android | **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, Repository, Retrofit/OkHttp, OkHttp WebSocket **STOMP 1.2**, CameraX + ML Kit (QR), BLE GATT |
| Triển khai | **Docker Compose** (backend, ThingsBoard, Kafka, PostgreSQL, Redis), public qua **Cloudflare** `https://api.taika.id.vn` |
| Bảo mật | JWT access + refresh token rotation, RBAC (`ROLE_ADMIN` / Chủ nhà `ADMIN` / Thành viên `MEMBER`), TLS 1.3, token thiết bị không lưu trong repo |

Bảng trên phản ánh mã nguồn thực tế trên `main` (firmware, Android) và nhánh `origin/smarthome-backend` (backend) tại thời điểm cập nhật.

## 6. Phần cứng và kinh phí

BOM gốc được xác định trong BT02. **Điều chỉnh quan trọng:** BT02 đề xuất SHT31 hoặc DHT22, nhưng mảng firmware đã chọn **DHT11 có sẵn**, không mua DHT22 cho phần cứng thật. Ngoài ra, nhóm **bỏ reed switch** trên Node B (dùng PIR kích hoạt báo động khi AWAY) và chuyển quạt sang **quạt mini 12V dùng module MOSFET D4184** (cấp nguồn bằng **adapter 12V 1A** kết hợp **adapter 5V** nối chung `GND` cho 2 ESP32 và servo SG90).

| Linh kiện | Số lượng | Vai trò |
| --- | ---: | --- |
| ESP32 DevKit (ESP-WROOM-32) | 2 | Node A và Node B |
| **DHT11 có sẵn** (kiểm tra bản 3/4 chân) | 1 | Đo nhiệt độ, độ ẩm trên Node A; không cần mua DHT22 |
| BH1750 GY-302 | 1 | Đo độ sáng I2C |
| PIR HC-SR501 | 1 | Phát hiện chuyển động và kích hoạt báo động trong AWAY |
| LED, quạt mini DC 12V, buzzer, SG90 | 1 bộ | Đèn/quạt/cảnh báo/mô hình cửa |
| Module MOSFET D4184 tương thích GPIO 3,3V | 1 | Điều khiển quạt 12V (nối chung `GND` với ESP32 Node A) |
| Breadboard, dây, adapter 12V 1A + adapter 5V | 1 bộ | Adapter 12V 1A nuôi quạt; adapter 5V nuôi 2 ESP32 + SG90 (chung `GND`) |

**Vật tư phụ trợ cần chuẩn bị theo kế hoạch firmware:** hai breadboard (mỗi node một chiếc), 2 cáp USB truyền dữ liệu, dây jumper đủ kiểu đầu, điện trở 220–330Ω và 10kΩ, công tắc Home/Away, tụ lọc nguồn 5V (470–1000µF), diode dập xung 1N4007 (nếu D4184 chưa tích hợp), đồng hồ vạn năng và linh kiện dự phòng. Các khoản bổ sung **chưa có báo giá xác nhận**.

**Dự toán gốc BT02: khoảng 555.000–850.000 VNĐ** cho danh mục BT02 (gồm SHT31/DHT22), không tính laptop/router/điện thoại. Vì **DHT11 đã có sẵn** và một số vật tư phụ cần bổ sung nên tổng mua thực tế có thể khác; chưa có báo giá mới. Không sử dụng điện lưới 220V trên breadboard.

**Tương ứng Wokwi:** Wokwi hiện có **DHT22 nhưng không liệt kê DHT11 trong danh mục chuẩn**. Khi mô phỏng dùng **DHT22 thay thế DHT11 ở tầng đọc cảm biến**, **LDR thay BH1750**, **LED/PWM thay quạt**. Firmware thật phải cấu hình driver **DHT11**, firmware mô phỏng phải cấu hình driver **DHT22** hoặc nguồn dữ liệu mock; **mô phỏng DHT22 không thay cho kiểm thử DHT11 thật**. PIR, LED, buzzer, servo có linh kiện mô phỏng.

**Lưu ý DHT11:** Sensor này có dải nhiệt độ tham khảo 0–50°C (sai số khoảng ±2°C), độ ẩm khoảng 20–80% RH (sai số khoảng ±5% RH); phù hợp demo nhà thông minh nhưng không phải thiết bị đo chính xác cao. Nên đọc cách nhau **ít nhất 2 giây** và publish MQTT độc lập theo chu kỳ đã chốt (ví dụ 5 giây). Cần kiểm tra thứ tự chân của module đang có; DATA kéo lên mức **3,3V**, không đưa 5V vào GPIO ESP32.

BOM chi tiết, bảng GPIO, quy tắc cấp nguồn, phân biệt driver DHT11 thật/DHT22 mô phỏng và hướng dẫn kiểm tra trước khi nối mạch: [docs/PLAN_PHAN_CUNG_FIRMWARE.md](docs/PLAN_PHAN_CUNG_FIRMWARE.md).

## 7. Kế hoạch kiểm thử và nghiệm thu

Các trường hợp kiểm thử được đề xuất trong báo cáo BT02:

- **Cảm biến:** Tác động lên từng cảm biến và đối chiếu dữ liệu trên Serial log, MQTT broker và ứng dụng Android.
- **Điều khiển:** Thử **20 lần gửi lệnh** từ ứng dụng, ghi nhận việc thực thi và phản hồi trạng thái.
- **Edge rules:** Ngắt backend/Internet, kích hoạt điều kiện cảm biến và kiểm tra ESP32 vẫn thực hiện tác vụ cục bộ.
- **An ninh:** Chuyển sang **Away**, kích hoạt cảm biến chuyển động **PIR** và kiểm tra cảnh báo.
- **Lịch sử:** Gọi API lấy dữ liệu theo khoảng thời gian và so sánh với dữ liệu trong PostgreSQL.
- **Reconnect:** Tắt/bật Access Point hoặc broker, thử **5 lần**, đo thời gian tự khôi phục Wi-Fi/MQTT.
- **Hoạt động dài hạn:** Theo dõi uptime, reconnect, lỗi kết nối/bộ nhớ; thử nghiệm vận hành **24 giờ** theo phần nghiệm thu trong đề cương.
- **Xác thực và trực quan hóa:** Kiểm tra quyền của thiết bị tham gia hệ thống, cách hiển thị dữ liệu và sự tương ứng với dữ liệu gốc.

**Các chỉ tiêu cần nhóm chốt thêm:** Mức độ trễ điều khiển tối đa, chu kỳ gửi telemetry, thời gian phục hồi kết nối, thời gian vận hành liên tục mục tiêu và số ngày lưu trữ tối thiểu. Bản đề cương hiện còn để trống các giá trị này; không tự suy ra thành cam kết. Riêng phép đo trễ dự kiến yêu cầu **ít nhất 95% trong 20 lần thử** đạt ngưỡng sẽ thống nhất.

## 8. Phân công Nhóm 9

| Thành viên | Phụ trách | Sản phẩm dự kiến |
| --- | --- | --- |
| **Phạm Ngọc Hưng** | Firmware ESP32, phần cứng và tích hợp | Sơ đồ đấu nối, BOM, đọc cảm biến, điều khiển actuator, reconnect, edge rules, tích hợp và kiểm thử end-to-end |
| **Khương Anh Tài** | Backend, cơ sở dữ liệu và triển khai | Spring Boot BFF, ThingsBoard CE, Kafka, PostgreSQL/Flyway, Redis, WebSocket STOMP, RPC/OTA API, Docker Compose |
| **Bùi Trung Hoàng** | Ứng dụng Android, kiểm thử và tài liệu | Kotlin/Jetpack Compose/MVVM; Dashboard, Control, History, Alarm; kế hoạch kiểm thử, video demo và báo cáo |

## 9. Tài liệu trong repository

```text
IoT/
├── README.md
├── android/            # Ứng dụng Android Kotlin/Compose (vn.edu.hust.smarthome)
├── backend/            # Spring Boot BFF (bản mới nhất nằm trên nhánh origin/smarthome-backend)
├── firmware/           # PlatformIO: node-environment (Node A), node-security (Node B), shared libs
├── contracts/          # Hợp đồng MQTT legacy + ThingsBoard
└── docs/               # Đặc tả API, CSDL, use case, hướng dẫn PKI/BLE, tracker Android
```

- [**Backend stack, luồng dữ liệu & RPC/SDUI (cho người mới)**](docs/BACKEND_STACK_AND_RPC_SDUI_GUIDE.md): giải thích công nghệ backend, các API đang dùng và cách Android điều khiển thiết bị.
- [**Android implementation tracker**](docs/ANDROID_IMPLEMENTATION_TRACKER.md): tiến độ, bằng chứng kiểm thử của ứng dụng Android.
- [**BT02 – Đề cương thuyết minh chi tiết đề tài**](docs/Bao_cao_BT02_IoT.docx): **nguồn gốc** của yêu cầu, kiến trúc chung, vật tư và phân công Nhóm 9.
- [**Kế hoạch phần cứng & firmware ESP32**](docs/PLAN_PHAN_CUNG_FIRMWARE.md): BOM mở rộng, hai node, pinout, Wokwi/PlatformIO, an toàn điện và quy trình kiểm thử.
- [BT01 – IoT Lumi Smart Home](docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx): tài liệu tham khảo của nhóm.
- [PhamNgocHung.pdf](docs/PhamNgocHung.pdf): tài liệu bổ sung có sẵn.

## 10. Hướng triển khai và kiểm chứng

Các chặng đã đi qua: **(1)** nạp ESP32 và Serial Monitor; **(2)** DHT11 thật và BH1750 cho Node A; **(3)** kết nối ThingsBoard qua MQTT/WSS; **(4)** điều khiển LED/quạt và edge rules; **(5)** Node B với PIR/buzzer/servo; **(6)** tích hợp backend–Android (REST, WebSocket, RPC); **(7)** kiểm thử hệ thống và thu thập bằng chứng (đang tiếp tục).

Không đồng nhất **đã viết code**, **mô phỏng chạy** và **phần cứng thật đã nghiệm thu**. Theo BT02, dự kiến thử 20 lệnh điều khiển, 5 lần gián đoạn mạng, cảnh báo Away và hoạt động edge khi mất backend. Các ngưỡng độ trễ/chu kỳ truyền/reconnect và mục tiêu lưu trữ trong BT02 còn cần nhóm chốt; những con số trong file plan chỉ là đề xuất để thảo luận.

Hướng dẫn phần việc của người lập trình firmware, hợp đồng MQTT cần gửi cho backend và nguyên tắc review code với Antigravity/Gemini: [**Kế hoạch phần cứng & firmware**](docs/PLAN_PHAN_CUNG_FIRMWARE.md).

---

*README tổng quan dựa trên BT02 của Nhóm 9; phần cứng và firmware được cụ thể hóa trong kế hoạch riêng do Phạm Ngọc Hưng phụ trách. Tham khảo tài liệu Wokwi, PlatformIO và Espressif được dẫn trong file plan.*
