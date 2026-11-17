AI_TEAM_REPORT_ID: R-iot-t02a-ec47b1-682a2eed
TASK_ID: iot-t02a-ec47b1
STATUS: SUCCESS

## GIT_EVIDENCE
- **Thao tác Git:** Chỉ đọc (`git status --short --branch`, `git diff`); **không stage, không commit, không push, không merge**.
- **Branch hiện tại:** `main` (tracking `origin/main` tại commit `bfdc875` — `docs: cap nhat README theo ke hoach hai ESP32 va BOM firmware`).
- **Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git`.
- **Thay đổi file tracked (`git diff`):** `0` bytes (`README.md`, `docs/*` giữ nguyên hoàn toàn).
- **Trạng thái file untracked (`git status --short --branch`):**
  - Tạo mới trong phạm vi T02A: `contracts/` (`contracts/mqtt-v1.md` và 20 file trong `contracts/examples/`).
  - Bảo toàn nguyên vẹn từ trước: `.gitignore`, `firmware/`, `AGENTS.md`, `.ai-team/`.

## SUMMARY
- **Mục tiêu T02A:** Soạn hợp đồng giao tiếp MQTT v1 cho hai ESP32 độc lập (`node-a`, `node-b`) tại `contracts/mqtt-v1.md` và bộ mẫu payload tại `contracts/examples/*.json`, xác thực JSON bằng Python, đối chiếu chỉ tiêu BT02, làm rõ SSOT/mTLS/ACL/anti-rogue-node/3-tầng xác nhận/offline backfill, và gắn nhãn `[PROPOSED]` cho các điểm cần Backend & Android phê duyệt.
- **Kết quả thực tế & Đối chiếu Acceptance:**
  1. Đã kiểm tra hiện trạng `README.md`, `docs/PLAN_PHAN_CUNG_FIRMWARE.md`, `docs/Bao_cao_BT02_IoT.docx` và `git status` trước khi tạo file.
  2. Đã tạo [mqtt-v1.md](file:///E:/IoT/contracts/mqtt-v1.md) bao phủ đầy đủ `node-a` và `node-b`, topic `telemetry`, `event`, `command`, `command-ack`, `state`, `status` (LWT), `meta`, chuẩn envelope (`schema_version`, `device_id`, `boot_id`, `seq`, `command_id`, `mode`, `timestamp`, `time_synced`, `uptime_ms`), X.509 mTLS (`REAL`) vs `SIM`, phân quyền ACL, cổng chống node lạ tự gia nhập topology, 3 tầng xác nhận (`PUBACK` ≠ thực thi thiết bị ≠ lưu DB), quy tắc chống thực thi lệnh cũ khi `time_synced=false`, reconnect/backfill và bảng đối chiếu chỉ tiêu BT02 (bao gồm trách nhiệm lưu trữ 7 ngày thuộc Backend/PostgreSQL).
  3. Đã tạo 20 mẫu JSON trong `contracts/examples/` và chạy kiểm tra tự động bằng Python (`json.load` + kiểm tra ràng buộc invariant + đối khớp 100% liên kết với `mqtt-v1.md`): **20/20 PASS** (exit code `0`).
  4. Không tự quyết định REST API hay SQL schema của Backend; 8 điểm cần thống nhất liên nhóm đều gắn nhãn `[PROPOSED]` (`PROP-01`..`PROP-08`). Không sửa bất kỳ file nào ngoài `E:\IoT\contracts`.

## ROOT_CAUSE
Không áp dụng (T02A là task soạn đặc tả hợp đồng giao tiếp và JSON examples, không phải task sửa bug).

## FILES_CHANGED
1. **[mqtt-v1.md](file:///E:/IoT/contracts/mqtt-v1.md)** *(tạo mới)*
   - Tài liệu đặc tả hợp đồng MQTT v1 cho `node-a` và `node-b`, gồm 11 mục: kiến trúc & SSOT; bảo mật X.509 mTLS, ACL & pre-provisioning chống node lạ; danh mục 12 topic (`telemetry`, `event`, `command`, `command-ack`, `state`, `status`, `meta`); quy chuẩn envelope & `time_synced=false` (`timestamp: null`); chi tiết payload từng node (`DHT11`/`DHT22`, `BH1750`/`LDR_SIM`, `sensor_faults` không gửi `0` giả); 6 bước validation/idempotency/expiry; chuỗi 3 tầng xác nhận (`MQTT PUBACK` vs `command-ack`/`state` vs Backend PostgreSQL); reconnect exponential backoff & RAM ring-buffer backfill; đối chiếu BT02; bảng tổng hợp `PROP-01`..`PROP-08`; và mục lục 20 file JSON.
2. **20 file JSON trong `E:\IoT\contracts\examples\`** *(tạo mới)*:
   - **Node A (`11` file):**
     - [node-a-telemetry-real.json](file:///E:/IoT/contracts/examples/node-a-telemetry-real.json) (`DHT11` + `BH1750`, `time_synced: true`)
     - [node-a-telemetry-sim-unsynced.json](file:///E:/IoT/contracts/examples/node-a-telemetry-sim-unsynced.json) (`DHT22` + `LDR_SIM`, `light_lux: null`, `time_synced: false`, `timestamp: null`, `buffered: true`)
     - [node-a-telemetry-sensor-fault.json](file:///E:/IoT/contracts/examples/node-a-telemetry-sensor-fault.json) (`valid: false`, `temperature_c: null`, `humidity_pct: null`, `sensor_faults`)
     - [node-a-command-lamp.json](file:///E:/IoT/contracts/examples/node-a-command-lamp.json) (`target: "lamp"`, `mode: "MANUAL"`, `expires_at`, `ttl_ms`)
     - [node-a-command-thresholds.json](file:///E:/IoT/contracts/examples/node-a-command-thresholds.json) (`[PROPOSED]` cập nhật ngưỡng `AUTO`)
     - [node-a-command-ack-applied.json](file:///E:/IoT/contracts/examples/node-a-command-ack-applied.json) (`status: "applied"`)
     - [node-a-command-ack-expired.json](file:///E:/IoT/contracts/examples/node-a-command-ack-expired.json) (`status: "expired"`, `reason: "clock_unsynced_cannot_verify_expiry"`)
     - [node-a-state.json](file:///E:/IoT/contracts/examples/node-a-state.json) (`reported state`, retained)
     - [node-a-status-online.json](file:///E:/IoT/contracts/examples/node-a-status-online.json) (`online: true`)
     - [node-a-status-offline-lwt.json](file:///E:/IoT/contracts/examples/node-a-status-offline-lwt.json) (`online: false`, LWT)
     - [node-a-meta.json](file:///E:/IoT/contracts/examples/node-a-meta.json) (metadata/capabilities `node-a`)
   - **Node B (`9` file):**
     - [node-b-event-door-away-alarm.json](file:///E:/IoT/contracts/examples/node-b-event-door-away-alarm.json) (`event_type: "alarm_triggered"`, `security_mode: "AWAY"`)
     - [node-b-event-motion.json](file:///E:/IoT/contracts/examples/node-b-event-motion.json) (`event_type: "motion_detected"`)
     - [node-b-command-security-mode.json](file:///E:/IoT/contracts/examples/node-b-command-security-mode.json) (`target: "security_mode"`, `value: "AWAY"`)
     - [node-b-command-servo.json](file:///E:/IoT/contracts/examples/node-b-command-servo.json) (`target: "servo"`, `value: 90`)
     - [node-b-command-ack-rejected.json](file:///E:/IoT/contracts/examples/node-b-command-ack-rejected.json) (`status: "rejected"`, `reason: "servo_angle_out_of_safe_range"`)
     - [node-b-state.json](file:///E:/IoT/contracts/examples/node-b-state.json) (`reported state`, retained)
     - [node-b-status-online.json](file:///E:/IoT/contracts/examples/node-b-status-online.json) (`online: true`)
     - [node-b-status-offline-lwt.json](file:///E:/IoT/contracts/examples/node-b-status-offline-lwt.json) (`online: false`, LWT)
     - [node-b-meta.json](file:///E:/IoT/contracts/examples/node-b-meta.json) (metadata/capabilities `node-b`)

## COMMANDS_RUN
1. Precheck `Test-Path E:\IoT\contracts`, `git -C "E:\IoT" status --short --branch`, `git -C "E:\IoT" diff`, và metadata `README.md`, `docs/PLAN_PHAN_CUNG_FIRMWARE.md`, `docs/Bao_cao_BT02_IoT.docx`: **exit code 0**.
2. Chạy script Python kiểm tra toàn bộ 20 file trong `E:\IoT\contracts\examples\*.json` (cú pháp JSON, `schema_version == 1`, `device_id`, quy tắc `time_synced`/`timestamp`, quy tắc `LDR_SIM` và `sensor_faults`, trường bắt buộc `command`/`command-ack`/`event`/`state`/`status`/`meta`, và đối chiếu 2 chiều liên kết với `contracts/mqtt-v1.md`) + `git status --short --branch` + `git diff`: **exit code 0**.

## TEST_RESULTS
- **OBSERVED — Kiểm tra cú pháp & invariant hợp đồng cho 20 JSON examples (`python -c ...`):** **20/20 PASS** (exit code `0`, 0 lỗi, 0 file lệch liên kết với `contracts/mqtt-v1.md`).
- **OBSERVED — Kiểm tra phạm vi Git (`git diff`):** **PASS** (0 bytes thay đổi ngoài `E:\IoT\contracts`).
- **NOT_VERIFIED — Tương thích thực tế với Mosquitto ACL / TLS mTLS / Backend Node.js / Android:** Chưa triển khai code firmware MQTT, chưa dựng Mosquitto mTLS broker và chưa có phê duyệt từ thành viên Backend (Khương Anh Tài) và Android (Bùi Trung Hoàng).
- **NOT_VERIFIED — Hiệu năng/footprint `ArduinoJson` + `WiFiClientSecure` trên ESP32:** Chưa viết hoặc build code mạng trên `firmware/`.

## EVIDENCE
- Output kiểm tra Python xác nhận đủ 20 file (`OK: ...`, `ALL 20 JSON EXAMPLES PASSED SCHEMA & INVARIANT CHECKS`) và đối khớp chính xác danh sách link trong Mục 11 của [mqtt-v1.md](file:///E:/IoT/contracts/mqtt-v1.md).
- Các yêu cầu trọng yếu đã được hiện thực đầy đủ trong [mqtt-v1.md](file:///E:/IoT/contracts/mqtt-v1.md):
  - X.509 mTLS riêng từng node (`CN=node-a`, `CN=node-b`), cấm `setInsecure()`, ACL chặt theo topic/device, và pre-provisioning Registry gate (chứng chỉ hợp lệ không tự cấp quyền đăng ký topology).
  - Bảng tách 3 tầng xác nhận + Mermaid sequence diagram phân biệt `MQTT PUBACK` với `command-ack`/`reported state` và Backend PostgreSQL persistence.
  - Quy tắc `time_synced=false` → `timestamp=null` và không mặc nhiên coi lệnh cũ là hợp lệ khi thiếu đồng hồ đồng bộ.
  - Bảng đối chiếu BT02 phân rõ phần lưu trữ `≥ 7 ngày` là `100%` trách nhiệm của Backend + PostgreSQL.

## RISKS
- **Rủi ro lệch hiểu biết giữa các mảng nếu `[PROPOSED]` chưa được chốt sớm:** Các mục `PROP-01`..`PROP-08` (như topic `command-ack`/`meta`, xử lý `expires_at` khi `time_synced=false`, ngưỡng `LDR_SIM` khi test Wokwi, và xung đột `HOME/AWAY`) nếu Backend/Android triển khai khác sẽ gây mismatch khi ghép hệ thống.
- **Rủi ro đồng hồ RTC & TLS trên ESP32 không có pin RTC:** X.509 mTLS kiểm tra thời hạn chứng chỉ (`notBefore`/`notAfter`) cần đồng hồ hợp lệ; nếu mạng LAN cô lập không ra Internet và không có local NTP server, bước TLS verify time trên `WiFiClientSecure` cần phương án xử lý rõ (ví dụ local NTP server trong LAN test).
- **Rủi ro sai lệch tài liệu gốc chưa sửa (`README.md` / `PLAN`):** Hợp đồng v1 đã hỗ trợ `DHT11`/`DHT22` qua `temp_hum_source`, nhưng `README.md` và `PLAN_PHAN_CUNG_FIRMWARE.md` vẫn giữ nguyên nội dung cũ theo đúng giới hạn scope không sửa tài liệu gốc.

## BLOCKERS
Không có blocker nào cản trở T02A (đã hoàn tất). Các điểm phụ thuộc cho bước tích hợp tiếp theo là việc chốt các mục `[PROPOSED]` với hai thành viên còn lại và thiết lập broker thử nghiệm (mock/local NTP/test certs).

## PROPOSALS
- **P-01: Giao task T02B soạn tài liệu bàn giao nhóm cho Backend (Khương Anh Tài) và Android (Bùi Trung Hoàng)**
  - **Vấn đề & Bằng chứng:** [mqtt-v1.md](file:///E:/IoT/contracts/mqtt-v1.md) đặc tả đầy đủ tầng MQTT từ góc độ thiết bị với 8 điểm `[PROPOSED]` (`PROP-01`..`PROP-08`), nhưng chưa có tài liệu bàn giao ngắn gọn theo từng vai trò (Backend checklist vs Android checklist, mapping BT02, danh sách quyết định cần hai thành viên ký chốt).
  - **Phương án đề nghị:** Mở task **T02B** (scope `E:\IoT\contracts` hoặc `E:\IoT\docs` tùy GPT chọn) để tạo tài liệu bàn giao riêng (ví dụ `contracts/HANDOFF_BACKEND_ANDROID.md`), tóm tắt rõ: (a) ACL Mosquitto & mTLS CN mapping + bảng chống node lạ cho Backend; (b) các mẫu topic/payload & quy ước hiển thị trạng thái thật/cảnh báo/null-lux cho Android; (c) phiếu chốt 8 mục `[PROPOSED]` và phần lưu trữ 7 ngày / REST-WebSocket do Backend tự chủ.
  - **Lợi ích dự kiến:** Giúp Backend và Android bắt đầu code song song ngay mà không phải đọc toàn bộ chi tiết nhúng của firmware.
  - **Trade-off / Rủi ro:** Không đáng kể; giúp giảm xung đột tích hợp ở giai đoạn ghép hệ thống.
  - **Phạm vi file:** `contracts/HANDOFF_BACKEND_ANDROID.md` (hoặc file bàn giao trong `contracts/`).
  - **Kiểm thử cần có:** Kiểm tra liên kết tài liệu chéo tới `contracts/mqtt-v1.md` và `contracts/examples/*.json`.
  - **Ưu tiên:** `P0` — **Trạng thái:** chưa được phê duyệt.

## QUESTIONS_FOR_GPT
Không có (các câu hỏi mở với Backend & Android đã được liệt kê thành `PROP-01`..`PROP-08` trong `contracts/mqtt-v1.md` để đưa vào tài liệu bàn giao T02B).

## NEXT
1. Thực hiện **T02B**: viết tài liệu bàn giao nhóm cho Backend (Khương Anh Tài) và Android (Bùi Trung Hoàng) dựa trên `contracts/mqtt-v1.md`, nêu rõ các mục `[PROPOSED]` cần chốt và ranh giới không tự quyết định REST API/SQL của Backend.
2. Sau T02A/T02B (hoặc song song theo quyết định của GPT), quyết định việc commit/push các phần đã ổn định (`.gitignore`, baseline Node A/B, `contracts/`) hoặc chuyển sang triển khai logic lõi + unit test `[env:native]` cho hai node.
