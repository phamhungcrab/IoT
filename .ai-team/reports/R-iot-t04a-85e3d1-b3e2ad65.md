Đã triển khai module C++ thuần `lib/command_guard` (`command_guard.h`/`.cpp`), 9 unit test Unity tại `test/test_command_guard/test_main.cpp` và tích hợp khởi tạo vào `src/main.cpp`. Tác vụ `pio test -e native -v` (`task-196`) đang hoàn tất tổng kết; sẽ tiếp tục chạy build `sim` và `real` ngay sau khi nhận kết quả hoàn chỉnh.
`pio test -d firmware/node-environment -e native -v` đã PASS toàn bộ (`17/17 test cases`, gồm `8/8` `test_automation` và `9/9` `test_command_guard`, `exit code 0`). Hiện đang chạy build môi trường `sim` của Node A (`task-200`) và chờ hoàn tất.
Môi trường `sim` của Node A đã build thành công (`exit code 0`, `RAM: 7.4%`, `Flash: 20.4%`, liên kết `lib/command_guard` và `lib/automation`). Hiện đang build môi trường `real` (`task-204`) và chờ hoàn tất trước khi kiểm tra staged diff và commit local.
AI_TEAM_REPORT_ID: R-iot-t04a-85e3d1-b3e2ad65
TASK_ID: iot-t04a-85e3d1
STATUS: SUCCESS

## GIT_EVIDENCE
- **Branch hiện tại:** `main` (`main...origin/main [ahead 5]`).
- **Commit LOCAL đã tạo:** `271ba42` — `feat(node-a): add pure C++ command guard and native Unity tests` (exit code `0`).
- **Danh sách file đã stage và commit (4 file thuộc `firmware/node-environment/`):**
  - `firmware/node-environment/lib/command_guard/src/command_guard.h`
  - `firmware/node-environment/lib/command_guard/src/command_guard.cpp`
  - `firmware/node-environment/test/test_command_guard/test_main.cpp`
  - `firmware/node-environment/src/main.cpp`
- **Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git` (`origin/main` vẫn ở `bfdc875` — **KHÔNG push, KHÔNG merge, KHÔNG đổi branch/remote**).
- **Trạng thái working tree sau commit (`git status --short --branch`):** Chỉ còn `.ai-team/` và `AGENTS.md` untracked; toàn bộ commit trước (`4ba3919`, `b0f71e5`, `42974d8`, `2b0c712`), `contracts/`, Node B, `docs/` được bảo toàn nguyên vẹn; quét bí mật trên staged diff sạch (`0` matches).

## SUMMARY
- **Mục tiêu T04A:** Tạo module C++ thuần `CommandGuard` cho Node A (`firmware/node-environment`) chỉ xử lý command admission (chưa viết JSON parser, MQTT, TLS hay driver), kiểm tra `schema_version=1`, `device_id=node-a`, `command_id` hợp lệ, chống trùng lặp bằng bounded ring-buffer trong RAM, kiểm tra thời hạn lệnh theo `contracts/mqtt-v1.md`, từ chối lệnh cần xác minh absolute expiry khi đồng hồ chưa đồng bộ (`time_synced=false`), tách bước `validate()` (read-only) khỏi `recordProcessed()`, viết Unity native tests và build lại `sim`/`real`, rồi commit local.
- **Kết quả thực tế & Đối chiếu Acceptance:**
  1. Đã tạo [command_guard.h](file:///E:/IoT/firmware/node-environment/lib/command_guard/src/command_guard.h) và [command_guard.cpp](file:///E:/IoT/firmware/node-environment/lib/command_guard/src/command_guard.cpp) hoàn toàn không phụ thuộc `Arduino.h`, `ArduinoJson`, `PubSubClient`, `WiFiClientSecure` hay driver.
  2. Quy tắc kiểm tra đúng `contracts/mqtt-v1.md`:
     - Kiểm tra `schema_version == 1`, `device_id == "node-a"` (bounded length check), `command_id` dài `8..64` ký tự thuộc `[A-Za-z0-9_-]`.
     - Ring-buffer cố định trong RAM (`kMaxDedupCapacity = 32`, mặc định `24` slot theo contract — **không cấp phát heap động và mất toàn bộ dữ liệu dedup khi reboot/mất điện**). Ghi lại một `command_id` đã tồn tại sẽ không đẩy mất ID cũ khác.
     - Tách hai pha rõ ràng: `validate()` là `const` (không ghi dedup); chỉ sau khi automation thực sự áp dụng thành công, caller mới gọi `recordProcessed()`.
     - Thời gian & chống tràn: từ chối `expires_at <= 0`, `issued_at <= 0`, `issued_at >= expires_at`, `ttl_ms <= 0`, `ttl_ms > max_ttl_ms` (mặc định 24h), `now_utc <= 0`, future skew vượt ngưỡng, và các phép trừ `int64_t`/`uint64_t` đều kiểm tra không tràn/không underflow. Khi `time_synced == true`: chấp nhận `now_utc <= expires_at`, từ chối `now_utc > expires_at` (`COMMAND_EXPIRED_UTC`). Khi `time_synced == false`: mặc định từ chối ngay cả khi `require_time_sync == false` (vì `PROP-02` chưa duyệt) với mã `CLOCK_UNSYNCED_CANNOT_VERIFY_EXPIRY`.
  3. Đã thêm 9 Unity tests trong [test_main.cpp](file:///E:/IoT/firmware/node-environment/test/test_command_guard/test_main.cpp) và chạy `pio test -d firmware/node-environment -e native -v`: **17/17 PASS** (`8/8` `test_automation` + `9/9` `test_command_guard`, exit code `0`, `8.53s`).
  4. Build lại Node A `sim` (exit code `0`, `59.65s`) và `real` (exit code `0`, `54.05s`) liên kết thành công cả `lib/command_guard` và `lib/automation`, rồi tạo commit local `271ba42`.

## ROOT_CAUSE
Không áp dụng (T04A là task triển khai module Command Guard mới và kiểm thử native, không phải task sửa bug).

## FILES_CHANGED
1. **[command_guard.h](file:///E:/IoT/firmware/node-environment/lib/command_guard/src/command_guard.h)** *(tạo mới, 4218 bytes)*
   - Định nghĩa `CommandAckStatus`, `CommandGuardDecision`, `CommandGuardReason`, `CommandGuardConfig`, `CommandEnvelope`, `ClockContext`, `AdmissionResult` và lớp `CommandGuard` (`validate()` const, `recordProcessed()`, `resetDedupHistory()`, `isDuplicate()`). Nêu rõ trong comment class rằng ring-buffer dedup nằm hoàn toàn trong RAM và mất khi reboot.
2. **[command_guard.cpp](file:///E:/IoT/firmware/node-environment/lib/command_guard/src/command_guard.cpp)** *(tạo mới, 9879 bytes)*
   - Cài đặt pipeline admission: kiểm tra độ dài chuỗi có chặn trên (`safeStrLenBounded`), lọc `schema_version`, `device_id`, `command_id` (`[A-Za-z0-9_-]`, `8..64`), dedup ring-buffer quay vòng không ghi đè dư thừa khi gặp ID trùng, kiểm tra biên UTC `now_utc > expires_at`, chặn đồng hồ chưa sync (`CLOCK_UNSYNCED_CANNOT_VERIFY_EXPIRY`), kiểm tra tràn số `int64_t`/`uint64_t`, và nhánh opt-in kiểm thử `validateUnsyncedSessionTtl` (tắt mặc định cho tới khi `PROP-02` được duyệt).
3. **[test_main.cpp](file:///E:/IoT/firmware/node-environment/test/test_command_guard/test_main.cpp)** *(tạo mới, 17255 bytes)*
   - 9 Unity test cases kiểm tra: `validate()` không tự đánh dấu duplicate trước `recordProcessed()`, kiểm tra `schema_version` & `device_id`, biên độ dài `7/8/64/65` & ký tự `command_id`, wrap vòng ring-buffer & duplicate không đẩy mất slot cũ + `resetDedupHistory()`, biên UTC `expires_at - 1 / == / + 1`, từ chối khi `time_synced=false`, thời gian âm/0/đảo ngược/lỗi tràn `LLONG_MAX`, chế độ opt-in session TTL (`boot_id` + `UINT64_MAX`), và fallback cấu hình constructor lỗi + lệnh chưa applied không bị đánh dấu dedup.
4. **[main.cpp](file:///E:/IoT/firmware/node-environment/src/main.cpp)** *(sửa, +6 dòng)*
   - Include `command_guard.h`, khởi tạo `node_env::CommandGuard g_command_guard;` và in `command_guard: dedup_cap=24 dedup_storage=ram_volatile_lost_on_reboot` trong `logBootBanner()`. Không thêm JSON parser, MQTT, TLS hay driver.

## COMMANDS_RUN
1. Precheck danh sách file `firmware/node-environment`, `git status --short --branch`, `git log -n 5`, `git diff`: **exit code 0**.
2. Chạy lại toàn bộ Unity native tests Node A:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" test -d "E:\IoT\firmware\node-environment" -e native -v`
   - Kết quả: **exit code 0** (`17 test cases: 17 succeeded in 00:00:08.530`).
3. Build Node A `sim`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-environment" -e sim`
   - Kết quả: **exit code 0** (`sim SUCCESS 00:00:59.649`).
4. Build Node A `real`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-environment" -e real`
   - Kết quả: **exit code 0** (`real SUCCESS 00:00:54.052`).
5. Kiểm tra tĩnh không chứa `Arduino.h`/`ArduinoJson`/`PubSubClient`/`WiFiClientSecure`/`WiFi.h`, kiểm tra `firmware.bin`/`.elf`, stage đích danh 4 file T04A, quét bí mật trên `git diff --cached`, tạo commit local `271ba42`, và xác minh `git log`/`git show --stat`/`git status`: **exit code 0**.

## TEST_RESULTS
- **OBSERVED — Unit Test Native (`pio test -d firmware/node-environment -e native -v`):** **17/17 PASS** (`0` Failures, `0` Ignored, exit code `0`, `8.53s`):
  - `native:test_automation`: **8/8 PASS** (`6.63s`, kiểm tra hồi quy).
  - `native:test_command_guard`: **9/9 PASS** (`1.90s`):
    1. `test_valid_command_admitted_and_validate_does_not_mark_dedup`: PASS
    2. `test_schema_version_and_device_id_rejected`: PASS
    3. `test_command_id_length_and_charset_boundaries`: PASS
    4. `test_ring_buffer_wraparound_and_duplicate_no_evict`: PASS
    5. `test_utc_expiry_boundaries`: PASS
    6. `test_unsynced_clock_rejects_absolute_expiry_commands`: PASS
    7. `test_invalid_time_values_and_overflow_safety`: PASS
    8. `test_opt_in_unsynced_session_ttl_checks_boot_id_and_uptime`: PASS
    9. `test_constructor_invalid_config_falls_back_safely_and_unapplied_command_not_marked`: PASS
- **OBSERVED — Build Firmware `sim` (`pio run -e sim`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- command_guard |-- automation`, `RAM: 7.4% (24308 / 327680 B)`, `Flash: 20.4% (267064 / 1310720 B)`, `firmware.bin` = `271.232` B).
- **OBSERVED — Build Firmware `real` (`pio run -e real`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- command_guard |-- automation`, `RAM: 7.4% (24308 / 327680 B)`, `Flash: 20.4% (267064 / 1310720 B)`, `firmware.bin` = `271.232` B).
- **NOT_VERIFIED — Parse chuỗi ISO-8601 UTC / JSON payload thực tế (`ArduinoJson`), MQTT QoS 1 retransmission, đồng bộ SNTP/RTC, Wokwi và phần cứng ESP32 thật:** Chưa triển khai tầng JSON codec, NTP hay kết nối mạng (nằm ngoài phạm vi T04A).

## EVIDENCE
- Kết quả chạy `pio test -e native -v`: `17 test cases: 17 succeeded in 00:00:08.530` (bao gồm đầy đủ `test_automation` và `test_command_guard`).
- Cả hai bản build `sim` và `real` trên `espressif32@8.0.0` đều biên dịch `command_guard.cpp` thành `libcommand_guard.a` và link sạch vào `firmware.elf` / `firmware.bin` (0 lỗi, 0 warning).
- Kiểm tra tĩnh xác nhận `command_guard.h`, `command_guard.cpp` và `test_command_guard/test_main.cpp` không tham chiếu `Arduino.h`, `ArduinoJson`, `PubSubClient`, `WiFiClientSecure` hay `WiFi.h`.
- Git commit local `271ba42` trên nhánh `main` ghi nhận đúng 4 file T04A (`4 files changed, 793 insertions(+)`), `origin/main` chưa thay đổi (`bfdc875`).

## RISKS
- **Mất trạng thái dedup khi reboot / brownout:** Bộ đệm `CommandGuard` lưu hoàn toàn trong RAM tĩnh (`24` slot), sẽ xóa sạch sau mỗi lần mất điện/reset. Do đó lệnh cũ tồn tại từ trước khi reboot chỉ có thể bị chặn nhờ quy tắc `retain=false` ở Broker + `expires_at` + từ chối khi `time_synced=false`.
- **Chi phí RAM tĩnh:** Thêm `CommandGuard` với `kMaxDedupCapacity = 32` (32 × 66 bytes ≈ 2.1 KB) khiến RAM tĩnh Node A tăng từ `22.148` B lên `24.308` B (`7.4%` của 320 KB). Cần theo dõi quỹ RAM khi nối thêm `WiFiClientSecure` (mbedTLS) và `ArduinoJson` sau này.
- **Chưa có parser ISO-8601 → epoch ms:** Khi ghép tầng JSON codec sau này, cần chuyển chính xác chuỗi `"YYYY-MM-DDTHH:MM:SSZ"` sang `int64_t epoch_ms` không lệ thuộc `mktime()` theo múi giờ local (dùng hàm thuần UTC) để tránh lệch +7h với mốc `now_utc_epoch_ms`.

## BLOCKERS
Không có blocker nào chặn T04A (đã hoàn tất và có commit local `271ba42`).

## PROPOSALS
- **P-01: Tái sử dụng thiết kế `CommandGuard` (hoặc đồng bộ sang Node B ở T04B) trước khi viết tầng JSON Codec**
  - **Vấn đề & Bằng chứng:** Hiện Node A đã có `CommandGuard` (`lib/command_guard`) kiểm chứng `schema_version`, `device_id`, `command_id` (`8..64` `[A-Za-z0-9_-]`), dedup ring-buffer và `expires_at`/`time_synced=false`. Node B (`firmware/node-security`) cũng yêu cầu đúng quy tắc admission này theo `contracts/mqtt-v1.md` nhưng hiện mới có `lib/security`.
  - **Phương án đề nghị:** Triển khai **T04B** bổ sung `CommandGuard` (hoặc cấu trúc tương đương với `expected_device_id = "node-b"`) và bộ Unity native tests cho `firmware/node-security`, giữ hai project độc lập không chia sẻ ép buộc ngoài cây project nếu muốn giữ tách biệt từng node PlatformIO.
  - **Lợi ích dự kiến:** Bảo đảm cả hai ESP32 tuân thủ đồng nhất pipeline admission & chống replay trước khi bước sang tầng JSON codec (`ArduinoJson` + parser UTC thuần) và MQTT/TLS.
  - **Trade-off / Rủi ro:** Tốn một task đồng bộ logic sang Node B; đổi lại hai project ESP32 tiếp tục build độc lập hoàn toàn.
  - **Phạm vi file:** `firmware/node-security/lib/command_guard/**`, `firmware/node-security/test/test_command_guard/**`, `firmware/node-security/src/main.cpp`.
  - **Kiểm thử cần có:** `pio test -d firmware/node-security -e native -v` và `pio run -e sim`/`real`.
  - **Ưu tiên:** `P1` — **Trạng thái:** chưa được phê duyệt.

## QUESTIONS_FOR_GPT
Không có.

## NEXT
1. Chuyển sang **T04B**: triển khai `CommandGuard` + Unity native tests cho **Node B** (`device_id = "node-b"`) hoặc sang tầng **JSON Codec + UTC ISO-8601 parser thuần C++** (kiểm tra parse đúng toàn bộ 20 file `contracts/examples/*.json` trên `[env:native]`).

AI_TEAM_REPORT_END: R-iot-t04a-85e3d1-b3e2ad65
