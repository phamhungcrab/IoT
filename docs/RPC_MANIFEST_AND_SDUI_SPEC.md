# Đặc tả `rpc-manifest.json` & Giao thức Server-Driven UI (SDUI tối giản)

> **JSON Schema chính thức:** [rpc-manifest.schema.json](schemas/rpc-manifest.schema.json)  
> **File mẫu đối chiếu:** [env-node-v1.rpc-manifest.json](schemas/examples/env-node-v1.rpc-manifest.json) · [sec-node-v1.rpc-manifest.json](schemas/examples/sec-node-v1.rpc-manifest.json)  
> **API Upload lên ThingsBoard CE:** [API_SPEC_DEVICE_OTA_UPLOAD.md](API_SPEC_DEVICE_OTA_UPLOAD.md)

---

## 1. Tại sao lưu `rpc-manifest.json` trên `OTA_PACKAGE` của ThingsBoard CE?

Hệ thống SmartHome IoT gồm các thiết bị ESP32 có bộ đệm `MQTT_MAX_PACKET_SIZE = 768` bytes, nên thiết bị **không thể** tự gửi toàn bộ mô tả RPC + giao diện qua MQTT.

Thay vào đó, hệ thống tận dụng trực tiếp **kho OTA sẵn có của ThingsBoard CE**:
1. **Không tạo bảng DB dư thừa trên Backend:** Mỗi bản phát hành firmware `.bin` được upload qua `POST /smarthome/api/v1/devices/ota` kèm `rpc-manifest.json`.
2. **Gắn chặt Schema với đúng phiên bản Firmware:** Backend lưu `rpc_schema` và `manifest_hash` vào `SERVER_SCOPE` attributes của chính thực thể `OTA_PACKAGE/{otaPackageId}` trên ThingsBoard CE — điều mà giao diện Web mặc định của ThingsBoard không hỗ trợ.
3. **ThingsBoard CE tự lo cơ chế OTA:** Quá trình gán firmware, chia chunk tải xuống và cập nhật thiết bị hoàn toàn dùng cơ chế **ThingsBoard Native OTA**.
4. **Đọc Schema động theo phiên bản:** Khi cần hiển thị giao diện hoặc kiểm tra lệnh RPC cho một thiết bị bất kỳ, Backend ở giai đoạn sau chỉ cần tra gói `OTA_PACKAGE` tương ứng với phiên bản firmware của thiết bị và đọc `SERVER_SCOPE.rpc_schema`.

---

## 2. Cấu trúc 5 Khối của `rpc-manifest.json` (`schema_version: "1.0"`)

Toàn bộ khóa JSON dùng chuẩn **`snake_case`**.

| Khối | Bắt buộc | Vai trò chính |
| :--- | :---: | :--- |
| **`identity`** | Có | Định danh dòng thiết bị (`model_code`, `device_type`), tên gói (`firmware_title`) và phiên bản SemVer (`firmware_version`) để Backend tạo `OTA_PACKAGE` trên ThingsBoard mà không cần nhập lặp lại. |
| **`ota_policy`** | Có | Xác định cơ chế `THINGSBOARD_NATIVE`, thuật toán băm `SHA256` và tên các key báo cáo tiến trình OTA chuẩn của ThingsBoard (`current_fw_title`, `current_fw_version`, `fw_state`, `fw_error`). |
| **`data_sources`** | Có | Từ điển kiểu dữ liệu cho `telemetry`, `attributes.client` và `attributes.shared`. Hỗ trợ `nullable: true` (tránh App ép cảm biến lỗi `null` thành `0°C`/`0 lux`) và `fallback_key` (ví dụ `light_raw` cho cảm biến ánh sáng mô phỏng LDR). |
| **`rpc_methods`** | Có | Danh sách toàn bộ hàm RPC firmware hỗ trợ: phân biệt `visibility` (`public` vs `internal`), `min_role` (`MEMBER` vs `ADMIN`), `params_schema`, ràng buộc chéo `cross_field_rules` (như độ trễ hysteresis `light_on_lux < light_off_lux`), `response_schema` và `side_effects`. |
| **`sdui`** | Có | Định nghĩa bố cục giao diện tối giản, **độc lập nền tảng** (Android / iOS / Web đều tự map sang UI sẵn có của mình). |

---

## 3. Đặc tả SDUI Tối giản (6 Component Cơ bản)

SDUI **không** ràng buộc chi tiết đồ họa (không định nghĩa màu sắc, grid, padding hay tên widget Material 3). File manifest chỉ cần khai báo **bản chất của điều khiển** qua **6 loại component phổ quát**:

| `type` | Ý nghĩa | Thuộc tính bắt buộc | Thuộc tính tùy chọn | Gợi ý ánh xạ phía Client |
| :--- | :--- | :--- | :--- | :--- |
| **`display`** | Hiển thị giá trị chỉ đọc (cảm biến, trạng thái). | `id`, `type`, `label`, `binding` | `icon`, `unit`, `null_text`, `fallback_binding`, `description` | Text / Card hiển thị số đo. Nếu giá trị `null`, thử `fallback_binding`; nếu vẫn `null`, hiển thị `null_text`. |
| **`switch`** | Công tắc bật/tắt `true`/`false`. | `id`, `type`, `label`, `binding`, `rpc_method`, `param_key` | `description`, `icon` | Toggle / Switch. Gửi `{ [param_key]: newBool }` qua `rpc_method`. |
| **`select`** | Chọn 1 giá trị trong danh sách cố định. | `id`, `type`, `label`, `binding`, `rpc_method`, `param_key`, `options` | `description`, `icon` | Radio / Segmented button / Dropdown (`options: [{value, label}]`). |
| **`slider`** | Thanh trượt chọn số trong khoảng `[min, max]`. | `id`, `type`, `label`, `binding`, `rpc_method`, `param_key`, `min`, `max`, `step` | `unit`, `presets`, `description`, `icon` | Slider kèm nút chọn nhanh `presets` (vd `[0, 45, 90]`). |
| **`button`** | Nút nhấn thực thi hành động ngay. | `id`, `type`, `label`, `rpc_method` | `static_params`, `confirm_message`, `description`, `icon` | Button. Nếu có `confirm_message`, hỏi xác nhận trước khi gọi RPC. |
| **`form`** | Biểu mẫu nhập nhiều trường rồi gửi 1 lần. | `id`, `type`, `label`, `rpc_method`, `fields` | `submit_label`, `description` | Form gồm các ô nhập (`number`, `integer`, `text`, `boolean`, `select`) gửi chung thành 1 JSON object qua `rpc_method`. |

### Nguyên tắc ràng buộc chéo được Backend kiểm tra ngay lúc Upload

Khi gọi `POST /smarthome/api/v1/devices/ota`, Backend **tự động từ chối (`400 Bad Request`)** nếu `rpc-manifest.json` mắc bất kỳ lỗi tham chiếu nào:
- `identity.model_code` không tồn tại trong `smarthome.pki.allowed-models` hoặc `device_type` lệch với cấu hình model.
- `binding` / `fallback_binding` trong `sdui` không có thật trong `data_sources` (`telemetry.<key>`, `attributes.client.<key>`, `attributes.shared.<key>`).
- `switch`, `select`, `slider`, `button`, `form` trỏ tới `rpc_method` không tồn tại hoặc đang đánh dấu `visibility: "internal"`.
- `param_key` của `switch`/`select`/`slider` hoặc `fields[].param_key` của `form` không tồn tại trong `params_schema.properties` của hàm RPC tương ứng (hoặc sai kiểu dữ liệu, vd `switch` trỏ tới trường không phải `boolean`).
- `slider` có `min >= max`, `step <= 0`, hoặc `presets` nằm ngoài `[min, max]`.
- `cross_field_rules` tham chiếu tới field không tồn tại trong `params_schema.properties`.

---

## 4. Quy tắc Tính `manifest_hash` (SHA-256)

Để đảm bảo 2 file `rpc-manifest.json` có cùng nội dung (dù khác thứ tự key hoặc khoảng trắng) luôn sinh cùng một mã băm:
1. Bỏ qua khóa meta `$schema` (nếu có) khi canonicalize.
2. Sắp xếp đệ quy toàn bộ key của mọi JSON object theo thứ tự từ điển tăng dần (`UTF-8` lexicographical).
3. Serialize thành chuỗi JSON nén (không khoảng trắng thừa).
4. Tính `SHA-256` trên bytes UTF-8 và xuất chuỗi **64 ký tự hex viết thường**.

Giá trị này được Backend tự động lưu tại `SERVER_SCOPE.manifest_hash` của `OTA_PACKAGE` để phục vụ kiểm tra toàn vẹn hoặc làm `ETag` cache cho App sau này.

---

## 5. Lưu ý cho Đội Firmware & Đội App

- **Đội Firmware:**
  - Duy trì file `rpc-manifest.json` đi kèm mỗi bản phát hành firmware (giữ đúng `firmware_title` và `firmware_version` theo chuẩn SemVer).
  - Trong `client attributes` MQTT của thiết bị, chỉ cần gửi tối thiểu `firmware_version` (hoặc `current_fw_title`/`current_fw_version` theo ThingsBoard Native OTA) — **không** gửi toàn bộ manifest qua MQTT.
- **Đội App:**
  - Đọc `sdui.sections` và lọc theo `min_role` (`MEMBER` / `ADMIN`).
  - Khi người dùng thao tác `switch`/`select`/`slider`/`button`/`form`, **không** tự cập nhật trạng thái lạc quan vĩnh viễn mà chờ xác nhận thật từ thiết bị (reported state).
  - Khi trường cảm biến `binding` trả về `null` hoặc bị thiếu, thử đọc `fallback_binding`; nếu vẫn không có giá trị thì hiển thị `null_text` — tuyệt đối không ép `null` thành `0`.
