`pio test -d firmware/node-security -e native -v` đã PASS toàn bộ (`8/8 test cases`, `0` Failures, `2.64s`). Hiện đang build môi trường `sim` của Node B (`task-154`) và chờ kết quả.
Môi trường `sim` của Node B đã build thành công (`exit code 0`, `RAM: 6.8%`, `Flash: 20.4%`, liên kết `lib/security`). Hiện đang build môi trường `real` (`task-158`) và chờ hoàn tất trước khi kiểm tra staged diff và commit local.

Tác vụ build môi trường `real` của Node B (`task-158`) vẫn đang chạy; đã chuẩn bị kiểm tra tĩnh pure C++ và đang chờ `task-158` hoàn tất để kiểm chứng artifact `real` trước khi quyết định commit local.
AI_TEAM_REPORT_ID: R-iot-t03b-4e8c27-f0f7bf3d
TASK_ID: iot-t03b-4e8c27
STATUS: SUCCESS

## GIT_EVIDENCE
- **Branch hiện tại:** `main` (`main...origin/main [ahead 1]`).
- **Commit LOCAL đã tạo:** `4ba3919` — `feat(node-b): add pure C++ security logic and native Unity tests` (exit code `0`).
- **Danh sách file đã stage và commit (6 file thuộc `firmware/node-security/`):**
  - `firmware/node-security/include/node_profile.h`
  - `firmware/node-security/lib/security/src/node_security.h`
  - `firmware/node-security/lib/security/src/node_security.cpp`
  - `firmware/node-security/platformio.ini`
  - `firmware/node-security/src/main.cpp`
  - `firmware/node-security/test/test_security/test_main.cpp`
- **Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git` (`origin/main` vẫn ở `bfdc875` — **CHƯA push, CHƯA merge**).
- **Trạng thái còn lại trong working tree (`git status --short --branch`):** Bảo toàn nguyên vẹn toàn bộ file untracked từ các task trước (`.gitignore`, `firmware/node-environment/`, `contracts/`, `docs/HANDOFF_BACKEND_ANDROID.md`, `AGENTS.md`, `.ai-team/`); `git diff` = `0` bytes; kết quả quét bí mật trên staged diff sạch (`0` matches).

## SUMMARY
- **Mục tiêu T03B:** Xây dựng module business logic an ninh bằng C++ thuần (độc lập `Arduino.h`) cho Node B (`firmware/node-security`), hỗ trợ `HOME`/`AWAY`, `OPEN`/`CLOSED`, `PIR` motion, `alarm`, `servo` có giới hạn góc cấu hình được, debounce không blocking chịu tràn `millis()`, tách chính sách ưu tiên công tắc/PIR đang `PROPOSED` khỏi logic lõi, kiểm thử Unity trên `[env:native]`, build lại `sim`/`real`, và tạo commit local riêng cho Node B khi tất cả đạt.
- **Kết quả thực tế & Đối chiếu Acceptance:**
  1. Đã tạo [node_security.h](file:///E:/IoT/firmware/node-security/lib/security/src/node_security.h) và [node_security.cpp](file:///E:/IoT/firmware/node-security/lib/security/src/node_security.cpp) hoàn toàn không phụ thuộc `Arduino.h`:
     - Khởi động an toàn: `mode = HOME`, `door_open = false`, `motion_detected = false`, `alarm_on = false`, `servo_angle = 0`, `servo_move_requested = false`.
     - Trong `AWAY`, cửa mở hợp lệ (sau debounce `50 ms`) kích hoạt `alarm_on = true` cục bộ kể cả khi không có MQTT; đóng cửa lại không tự tắt còi (alarm latch); chuyển sang `HOME` tự động tắt `alarm_on = false`.
     - `PIR` mặc định (`pir_triggers_alarm_in_away = false`) chỉ phát hiện cạnh lên (`motion_rising_edge = true` một lần cho `LOW -> HIGH`, không spam khi giữ `HIGH`) và **không tự kích alarm**.
     - `DebouncedInput` dùng phép trừ không dấu `uint32_t` (`now_ms - last_transition_ms_ >= debounce_ms_`) chịu tràn `millis()` ở mốc 32-bit.
     - Lệnh `servo` kiểm tra biên cấu hình được (`ServoSafetyConfig`, mặc định `[0, 90]`, chặn ngoài biên bằng `SERVO_ANGLE_OUT_OF_SAFE_RANGE`).
     - Chính sách xung đột công tắc vật lý `HOME/AWAY` được tách qua `SwitchArbitrationMode` và giữ mặc định `DISABLED_PENDING_APPROVAL` do `PROP-06` chưa phê duyệt.
  2. Chạy `pio test -d firmware/node-security -e native -v`: **8/8 Unity test cases PASS** (exit code `0`, `2.64s`).
  3. Build `pio run -d firmware/node-security -e sim` (exit code `0`, `55.31s`) và `real` (exit code `0`, `61.26s`) dùng `PLATFORMIO_CORE_DIR=E:\IoT\.pio-home` và `espressif32@8.0.0`, liên kết thành công `lib/security`.
  4. Tạo commit local `4ba3919` cho riêng 6 file của `firmware/node-security/`, không sửa file ngoài scope, không push/merge.

## ROOT_CAUSE
Không áp dụng (T03B là task triển khai logic an ninh mới và unit test cho Node B, không phải task sửa bug).

## FILES_CHANGED
1. **[node_security.h](file:///E:/IoT/firmware/node-security/lib/security/src/node_security.h)** *(tạo mới, 5446 bytes)*
   - Khai báo `SecurityMode`, `TriggerSource`, `SecurityEventType`, `CommandTarget`, `CommandAction`, `CommandStatus`, `CommandRejectReason`, `SwitchArbitrationMode`, `ServoSafetyConfig`, `SecurityPolicyConfig`, `SecurityState`, `StepOutcome`, `CommandResult`, `NodeBCommand`, lớp `DebouncedInput` và `SecurityController`. Không include `Arduino.h`.
2. **[node_security.cpp](file:///E:/IoT/firmware/node-security/lib/security/src/node_security.cpp)** *(tạo mới, 10699 bytes)*
   - Cài đặt `DebouncedInput::update` an toàn rollover 32-bit; `SecurityController` với cấu hình fallback an toàn, latch alarm khi cửa mở trong `AWAY`, tự tắt alarm khi chuyển `HOME`, xử lý cạnh lên `PIR` không tự bật còi mặc định, kiểm tra giới hạn `servo` cấu hình được, và tách hook `SwitchArbitrationMode` (`DISABLED_PENDING_APPROVAL` mặc định).
3. **[test_main.cpp](file:///E:/IoT/firmware/node-security/test/test_security/test_main.cpp)** *(tạo mới, 12979 bytes)*
   - 8 Unity test cases kiểm tra: trạng thái boot an toàn, config servo lỗi fallback về mặc định, debounce lọc nhiễu & tràn `millis()` (`0xFFFFFFE0 -> 0x0000002A`), cửa mở trong `AWAY` kích & giữ còi cho đến khi về `HOME` (cộng trường hợp chuyển `AWAY` khi cửa đang mở), `PIR` chỉ phát cạnh lên & không kích còi mặc định, giới hạn góc servo mặc định & tùy biến, lệnh hợp lệ/`SILENCE`/lỗi, và tách chính sách công tắc vật lý `PROP-06`.
4. **[platformio.ini](file:///E:/IoT/firmware/node-security/platformio.ini)** *(sửa)*
   - Tách `[esp32_base]` ghim `platform = espressif32@8.0.0` cho `[env:sim]` và `[env:real]`, bổ sung `[env:native]` (`platform = native`, `test_framework = unity`, `test_build_src = no`, `-std=c++17`).
5. **[main.cpp](file:///E:/IoT/firmware/node-security/src/main.cpp)** *(sửa)*
   - Khởi tạo `node_sec::SecurityController g_security;` ở trạng thái an toàn (`HOME`, `alarm_on=false`, `servo_angle=0`, `servo_move_requested=false`), in ra Serial trong `logBootBanner()` và `[heartbeat]` không blocking. Không thêm driver phần cứng, MQTT/TLS hay `TODO`.
6. **[node_profile.h](file:///E:/IoT/firmware/node-security/include/node_profile.h)** *(không sửa nội dung logic, được commit cùng bộ Node B trong `4ba3919`)*.

## COMMANDS_RUN
1. Precheck danh sách file Node B, `git status --short --branch`, `git diff`, `git config user.name/email`, và thư mục `E:\IoT\.pio-home\platforms`: **exit code 0**.
2. Chạy unit test native Unity:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" test -d "E:\IoT\firmware\node-security" -e native -v`
   - Kết quả: **exit code 0** (`8 test cases: 8 succeeded in 00:00:02.636`).
3. Build Node B `sim`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-security" -e sim`
   - Kết quả: **exit code 0** (`sim SUCCESS 00:00:55.307`).
4. Build Node B `real`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-security" -e real`
   - Kết quả: **exit code 0** (`real SUCCESS 00:01:01.264`).
5. Kiểm tra pure C++ (không chứa `Arduino.h`), kiểm tra kích thước artifact `sim`/`real`, stage đúng 6 file của `firmware/node-security`, quét bí mật trên staged diff, tạo commit local `git -C "E:\IoT" commit -m "feat(node-b): add pure C++ security logic and native Unity tests"`, và xác minh hậu commit (`git log`, `git show --stat`, `git status`, `git diff`): **exit code 0**.

## TEST_RESULTS
- **OBSERVED — Unit Test (`pio test -d firmware/node-security -e native -v`, PlatformIO `native@1.2.1` + `Unity@2.6.1`):** **8/8 PASS** (`0` Failures, `0` Ignored, exit code `0`, `2.64s`):
  1. `test_initial_safe_state`: PASS
  2. `test_invalid_servo_config_falls_back_to_safe_defaults`: PASS
  3. `test_door_debounce_glitches_and_millis_rollover`: PASS
  4. `test_home_away_door_alarm_latching_and_home_clears_alarm`: PASS
  5. `test_pir_emits_rising_edge_only_and_never_triggers_alarm_by_default`: PASS
  6. `test_servo_bounds_and_configurable_limits`: PASS
  7. `test_command_validation_and_alarm_silence`: PASS
  8. `test_decoupled_switch_arbitration_policy`: PASS
- **OBSERVED — Build Firmware `sim` (`pio run -e sim`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- security`, `RAM: 6.8% (22180 / 327680 B)`, `Flash: 20.4% (266764 / 1310720 B)`, `firmware.bin` = `270.928` B).
- **OBSERVED — Build Firmware `real` (`pio run -e real`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- security`, `RAM: 6.8% (22180 / 327680 B)`, `Flash: 20.4% (266780 / 1310720 B)`, `firmware.bin` = `270.944` B).
- **NOT_VERIFIED — Wokwi simulation & phần cứng thật (`PIR HC-SR501`, `reed switch`, `buzzer`, `SG90`):** Chưa viết driver GPIO/PWM và chưa chạy thử trên mô phỏng hay ESP32 thật.
- **NOT_VERIFIED — Tầng MQTT / JSON / X.509 mTLS:** Chưa triển khai trong T03B.

## EVIDENCE
- Kết quả Unity: `8 Tests 0 Failures 0 Ignored OK` trong `native` env; bao gồm kiểm tra tràn `uint32_t` ở `0xFFFFFFF8 -> 0x0000002A` (`50 ms`).
- Cả hai môi trường `sim` và `real` trên `espressif32@8.0.0` đều biên dịch `lib/security/src/node_security.cpp` thành `libsecurity.a` và link sạch vào `firmware.elf` / `firmware.bin`.
- Git commit local `4ba3919` trên `main` chỉ gồm đúng 6 file của `firmware/node-security/` (`6 files changed, 949 insertions(+)`); `firmware/node-environment`, `.gitignore`, `contracts/`, `docs/`, `AGENTS.md`, `.ai-team/` đều nguyên vẹn ở trạng thái trước T03B.

## RISKS
- **Chính sách `PROP-06` vẫn ở trạng thái chờ duyệt:** Mặc định `switch_arbitration = DISABLED_PENDING_APPROVAL` và `pir_triggers_alarm_in_away = false`. Khi ghép phần cứng thật nếu thành viên chưa chốt `PROP-06`, công tắc vật lý `GPIO 33` chưa được phép điều khiển chuyển mode và PIR chưa tự kích còi.
- **Chuẩn hóa phần mềm tắt còi khi cửa vẫn đang mở ở `AWAY`:** Hiện tại lệnh `ALARM SILENCE` tắt `alarm_on` về `false` và chỉ tái kích hoạt nếu cửa trải qua chu kỳ đóng-rồi-mở lại (tránh người dùng vừa tắt còi trên App khi cửa còn mở thì còi hú lại ngay lập tức); cần lưu ý hành vi này khi viết driver/integration test.
- **Lịch sử commit lệch thứ tự tạm thời:** Hiện `4ba3919` đã commit `firmware/node-security/` trong khi `.gitignore`, `firmware/node-environment/`, `contracts/`, `docs/HANDOFF_BACKEND_ANDROID.md` vẫn đang untracked ở working tree (vì giữ đúng scope chưa commit các task trước). Cần gom commit gọn các phần còn lại trước khi push lên GitHub.

## BLOCKERS
Không có blocker nào chặn T03B (đã hoàn tất 100% và có commit local `4ba3919`).

## PROPOSALS
- **P-01: Tổ chức commit local theo cụm cho các file đã hoàn thành của T01A, T02A, T02B, T03A trước khi code tầng codec/driver**
  - **Vấn đề & Bằng chứng:** Hiện `4ba3919` đã đưa `firmware/node-security/` vào lịch sử Git local, trong khi `.gitignore`, `firmware/node-environment/` (T01A+T03A), `contracts/` (T02A), và `docs/HANDOFF_BACKEND_ANDROID.md` (T02B) vẫn đang ở trạng thái untracked.
  - **Phương án đề nghị:** Mở một microtask hoặc cho phép commit có kiểm soát các cụm file đã nghiệm thu (`.gitignore`, `contracts/`, `docs/HANDOFF_BACKEND_ANDROID.md`, `firmware/node-environment/`) trước khi bước sang tầng `JSON codec / command validation` và driver cảm biến/actuator.
  - **Lợi ích dự kiến:** Bảo vệ tiến độ đã kiểm thử bằng Git history sạch, tránh nguy cơ lẫn thay đổi khi làm driver/MQTT.
  - **Trade-off / Rủi ro:** Không đáng kể nếu stage danh sách file cụ thể (không commit `.ai-team/` hay `AGENTS.md`).
  - **Phạm vi file:** `.gitignore`, `contracts/**`, `docs/HANDOFF_BACKEND_ANDROID.md`, `firmware/node-environment/**`.
  - **Kiểm thử cần có:** `git status`, `git diff --cached`, `pio test -e native` cho Node A.
  - **Ưu tiên:** `P1` — **Trạng thái:** chưa được phê duyệt.

## QUESTIONS_FOR_GPT
Không có.

## NEXT
1. Thực hiện **T04A / Codec & Command Validation C++ thuần** dùng chung hoặc cho từng node (`ArduinoJson` / parser thuần + `command_id` dedup ring-buffer + kiểm tra `expires_at` / `time_synced=false` đúng `contracts/mqtt-v1.md`) và unit test `[env:native]` — hoặc chốt commit các file untracked của T01A/T02A/T02B/T03A trước theo đề xuất P-01.
2. Sau tầng codec/validation, triển khai HAL driver cảm biến/actuator tách `SIM` (`DHT22`/`LDR_SIM` + Wokwi `diagram.json`) và `REAL` (`DHT11`/`BH1750` + GPIO thật).