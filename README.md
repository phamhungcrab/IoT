# Hệ thống nhà thông minh IoT với ESP32 và Android Kotlin

> **Đề tài của Nhóm 9:** Giám sát môi trường, điều khiển thiết bị và tự động hóa cục bộ bằng ESP32, MQTT và ứng dụng Android.
>
> **Trạng thái:** Đang trong giai đoạn phân tích, thiết kế và phát triển. Các chức năng, công nghệ và chỉ tiêu bên dưới là **kế hoạch dự kiến**, chưa phải thông báo rằng hệ thống đã được triển khai hoàn chỉnh.

## 1. Giới thiệu

Dự án hướng tới xây dựng một hệ thống nhà thông minh cho phép người dùng theo dõi các thông số môi trường, quan sát trạng thái thiết bị và điều khiển các cơ cấu chấp hành bằng điện thoại Android.

Hệ thống sử dụng các nút **ESP32** để thu thập dữ liệu cảm biến và trao đổi bản tin **MQTT** với một hệ thống trung gian gồm **Mosquitto MQTT Broker**, **Node.js/Express** và **PostgreSQL**. Ứng dụng **Android viết bằng Kotlin** cung cấp giao diện giám sát và điều khiển.

Điểm nhấn của đề tài là **tự động hóa cục bộ (edge rules)**: ESP32 có thể xử lý một số quy tắc ngay trên thiết bị để tiếp tục phản ứng với điều kiện cảm biến khi kết nối đến backend hoặc Internet bị gián đoạn.

Tài liệu định hướng chính: [Báo cáo BT02 – Đề cương thuyết minh chi tiết đề tài](docs/Bao_cao_BT02_IoT.docx).

## 2. Mục tiêu và đối tượng sử dụng

- **Thành viên gia đình:** Xem nhiệt độ, độ ẩm, độ sáng, trạng thái cửa và điều khiển đèn/quạt trên điện thoại.
- **Chủ nhà / quản trị viên:** Chuyển chế độ **Home/Away**, cấu hình ngưỡng tự động, xem lịch sử dữ liệu và nhận cảnh báo an ninh.
- **Mục tiêu kỹ thuật:** Kết nối cảm biến – ESP32 – MQTT – backend – ứng dụng; hỗ trợ phản hồi trạng thái, lưu lịch sử và tự kết nối lại sau gián đoạn mạng.

## 3. Chức năng dự kiến

| Nhóm chức năng | Mô tả |
| --- | --- |
| Thu thập dữ liệu | Đọc **nhiệt độ, độ ẩm, độ sáng, chuyển động và trạng thái đóng/mở cửa** từ các cảm biến. |
| Giám sát | Hiển thị dữ liệu gần thời gian thực và trạng thái **online/offline** của các nút ESP32 trên Android. |
| Điều khiển từ xa | Bật/tắt hoặc điều khiển **LED, quạt mini, servo, buzzer** qua ứng dụng và nhận phản hồi trạng thái. |
| Tự động hóa cục bộ | Thực thi **edge rules** trên ESP32, không phụ thuộc hoàn toàn vào backend. |
| Chế độ an ninh | Hỗ trợ **Home/Away**; phát cảnh báo khi cửa mở trong chế độ **Away**. |
| Lịch sử và thống kê | Lưu dữ liệu cảm biến, trạng thái thiết bị; truy vấn theo khoảng thời gian qua API. |
| Phục hồi kết nối | Tự kết nối lại **Wi-Fi/MQTT** sau khi Access Point hoặc broker hoạt động trở lại. |
| Xác thực và hiển thị | Dự kiến xác thực thiết bị, kiểm soát truy cập và trực quan hóa dữ liệu trên ứng dụng. |

## 4. Kiến trúc hệ thống dự kiến

Thiết kế gồm bốn lớp: **thiết bị/edge**, **kết nối**, **nền tảng/middleware** và **ứng dụng**.

```mermaid
flowchart LR
    subgraph EDGE["1. Thiết bị / Edge"]
        SENSOR["Cảm biến: SHT31/DHT22, BH1750, PIR, Reed switch"]
        ESP["ESP32 Node A / Node B<br/>Đọc cảm biến · Edge rules · Reconnect"]
        ACT["LED · Quạt · Buzzer · Servo"]
        SENSOR --> ESP
        ESP --> ACT
    end

    subgraph NETWORK["2. Kết nối"]
        WIFI["Wi-Fi 2,4 GHz / Router LAN<br/>MQTT qua TCP · JSON"]
    end

    subgraph PLATFORM["3. Nền tảng / Middleware"]
        MQTT["Mosquitto MQTT Broker"]
        API["Node.js / Express<br/>REST API · WebSocket"]
        DB[("PostgreSQL")]
        MQTT <--> API
        API <--> DB
    end

    subgraph MOBILE["4. Ứng dụng"]
        APP["Android Kotlin<br/>Jetpack Compose · MVVM"]
    end

    ESP <--> WIFI
    WIFI <-->|"MQTT / JSON"| MQTT
    API <-->|"HTTPS / REST · WebSocket"| APP
```

**Luồng xử lý chính:**

1. **Giám sát:** ESP32 đọc cảm biến → gửi telemetry qua MQTT → backend tiếp nhận và lưu vào PostgreSQL → Android hiển thị dữ liệu qua REST API/WebSocket.
2. **Điều khiển:** Người dùng thao tác trên Android → backend chuyển lệnh qua MQTT → ESP32 thực thi trên cơ cấu chấp hành và gửi trạng thái phản hồi.
3. **Tự động hóa cục bộ:** Khi đáp ứng điều kiện đã cấu hình, ESP32 xử lý ngay tại thiết bị; các phản ứng cục bộ không cần chờ backend. Khả năng gửi thông báo từ xa vẫn phụ thuộc vào kết nối mạng.

**Phạm vi MVP:** Dùng Wi-Fi 2,4 GHz và router/AP trong nhà, **chưa cần gateway riêng**. Zigbee/Thread và gateway là phương án mở rộng được nêu trong sơ đồ thiết kế.

## 5. Công nghệ dự kiến

| Thành phần | Công nghệ / công cụ |
| --- | --- |
| Vi điều khiển | **ESP32 DevKit** (dự kiến 2 nút) |
| Kết nối thiết bị | **Wi-Fi**, **MQTT/TCP**, payload **JSON** |
| MQTT broker | **Eclipse Mosquitto** |
| Backend | **Node.js**, **Express**, REST API, **WebSocket** |
| Cơ sở dữ liệu | **PostgreSQL** |
| Ứng dụng Android | **Kotlin**, **Jetpack Compose**, **MVVM**, Repository, Retrofit/OkHttp, WebSocket |
| Triển khai | Dự kiến sử dụng **Docker Compose** cho các dịch vụ backend |
| Bảo mật theo thiết kế | Phân quyền/JWT cho API, xác thực MQTT; cân nhắc **TLS/MQTTS** khi truy cập qua Internet, lưu bí mật ngoài mã nguồn |

Các thành phần trên được xác định trong đề cương, **không có nghĩa là toàn bộ đã được cài đặt hoặc tích hợp**.

## 6. Phần cứng và chi phí dự kiến

| Linh kiện | Số lượng | Chi phí ước tính |
| --- | ---: | ---: |
| ESP32 DevKit | 2 | 180.000–240.000 VNĐ |
| SHT31 hoặc DHT22 (nhiệt độ, độ ẩm) | 1 | 50.000–90.000 VNĐ |
| BH1750 (ánh sáng) | 1 | 25.000–40.000 VNĐ |
| PIR HC-SR501 (chuyển động) | 1 | 20.000–35.000 VNĐ |
| Reed switch (trạng thái cửa) | 1 | 10.000–25.000 VNĐ |
| Relay hoặc MOSFET module | 1 | 30.000–50.000 VNĐ |
| LED, quạt 5V, buzzer, servo SG90 | 1 bộ | 100.000–160.000 VNĐ |
| Breadboard, dây cắm, nguồn USB 5V | 1 bộ | 80.000–120.000 VNĐ |
| Linh kiện dự phòng | 10–15% | 60.000–90.000 VNĐ |

**Tổng chi phí theo đề cương: khoảng 555.000–850.000 VNĐ**, chưa tính laptop, router và điện thoại có sẵn. Đây là ước tính, không phải chi phí đã mua thực tế.

## 7. Kế hoạch kiểm thử và nghiệm thu

Các trường hợp kiểm thử được đề xuất trong báo cáo BT02:

- **Cảm biến:** Tác động lên từng cảm biến và đối chiếu dữ liệu trên Serial log, MQTT broker và ứng dụng Android.
- **Điều khiển:** Thử **20 lần gửi lệnh** từ ứng dụng, ghi nhận việc thực thi và phản hồi trạng thái.
- **Edge rules:** Ngắt backend/Internet, kích hoạt điều kiện cảm biến và kiểm tra ESP32 vẫn thực hiện tác vụ cục bộ.
- **An ninh:** Chuyển sang **Away**, mô phỏng mở cửa bằng reed switch và kiểm tra cảnh báo.
- **Lịch sử:** Gọi API lấy dữ liệu theo khoảng thời gian và so sánh với dữ liệu trong PostgreSQL.
- **Reconnect:** Tắt/bật Access Point hoặc broker, thử **5 lần**, đo thời gian tự khôi phục Wi-Fi/MQTT.
- **Hoạt động dài hạn:** Theo dõi uptime, reconnect, lỗi kết nối/bộ nhớ; thử nghiệm vận hành **24 giờ** theo phần nghiệm thu trong đề cương.
- **Xác thực và trực quan hóa:** Kiểm tra quyền của thiết bị tham gia hệ thống, cách hiển thị dữ liệu và sự tương ứng với dữ liệu gốc.

**Các chỉ tiêu cần nhóm chốt thêm:** Mức độ trễ điều khiển tối đa, chu kỳ gửi telemetry, thời gian phục hồi kết nối, thời gian vận hành liên tục mục tiêu và số ngày lưu trữ tối thiểu. Bản đề cương hiện còn để trống các giá trị này; không tự suy ra thành cam kết. Riêng phép đo trễ dự kiến yêu cầu **ít nhất 95% trong 20 lần thử** đạt ngưỡng sẽ thống nhất.

## 8. Phân công Nhóm 9

| Thành viên | Phụ trách | Sản phẩm dự kiến |
| --- | --- | --- |
| **Phạm Ngọc Hưng** | Firmware ESP32, phần cứng và tích hợp | Sơ đồ đấu nối, BOM, đọc cảm biến, điều khiển actuator, reconnect, edge rules, tích hợp và kiểm thử end-to-end |
| **Khương Anh Tài** | Backend, cơ sở dữ liệu và triển khai | Mosquitto, Node.js/Express, REST API/WebSocket, thiết kế PostgreSQL, `docker-compose.yml` |
| **Bùi Trung Hoàng** | Ứng dụng Android, kiểm thử và tài liệu | Kotlin/Jetpack Compose/MVVM; Dashboard, Control, History, Alarm; kế hoạch kiểm thử, video demo và báo cáo |

## 9. Tài liệu trong repository

```text
IoT/
├── README.md
└── docs/
    ├── Bao_cao_BT01_IoT_Lumi_Smart_Home.docx
    ├── Bao_cao_BT02_IoT.docx
    └── PhamNgocHung.pdf
```

- [**BT02 – Đề cương thuyết minh chi tiết đề tài**](docs/Bao_cao_BT02_IoT.docx): **nguồn chính** cho mục tiêu, kiến trúc, chức năng, vật tư và phân công trong README này.
- [BT01 – IoT Lumi Smart Home](docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx): tài liệu có sẵn của nhóm.
- [Tài liệu Phạm Ngọc Hưng](docs/PhamNgocHung.pdf): tài liệu bổ sung có sẵn.

**Hiện tại repository chứa README và thư mục tài liệu.** Mã nguồn firmware, backend và ứng dụng sẽ được bổ sung khi từng phần được triển khai; README không mô tả các thư mục code chưa tồn tại như thể đã có.

## 10. Lộ trình triển khai

- [ ] **Thiết kế:** Thống nhất yêu cầu, chốt ngưỡng nghiệm thu, sơ đồ đấu nối và định dạng dữ liệu MQTT.
- [ ] **Thiết bị:** Lắp ráp 2 nút ESP32, tích hợp cảm biến/actuator, xử lý cục bộ và reconnect.
- [ ] **Nền tảng:** Cài Mosquitto, xây dựng API/WebSocket, PostgreSQL và môi trường triển khai.
- [ ] **Android:** Phát triển Dashboard, Control, History, Alarm và cấu hình Home/Away/ngưỡng.
- [ ] **Tích hợp:** Kiểm tra luồng telemetry, lệnh điều khiển, trạng thái phản hồi và quyền truy cập.
- [ ] **Nghiệm thu:** Chạy các kịch bản thử nghiệm, thu thập bằng chứng, hoàn thiện báo cáo và video demo.

Danh sách này là **kế hoạch công việc**, chưa phải bằng chứng hoàn thành. Nhóm sẽ đánh dấu từng mục khi có mã nguồn hoặc kết quả kiểm thử tương ứng.

---

*README được biên soạn bằng tiếng Việt dựa chủ yếu trên tài liệu **Bao_cao_BT02_IoT.docx** và sơ đồ kiến trúc dự kiến của Nhóm 9.*
