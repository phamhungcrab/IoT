`pio test -d firmware/node-environment -e native -v` đã PASS toàn bộ (`23/23 test cases`: `8/8` `test_automation`, `9/9` `test_command_guard`, `6/6` `test_utc_time`, `exit code 0`). Hiện đang build môi trường `sim` của Node A (`task-254`) và chờ hoàn tất.
Môi trường `sim` của Node A đã build thành công (`exit code 0`, `RAM: 7.4%`, `Flash: 20.4%`, liên kết `lib/utc_time`, `lib/command_guard` và `lib/automation`). Hiện đang build môi trường `real` (`task-258`) và chờ hoàn tất trước khi kiểm tra staged diff và commit local.
AI_TEAM_REPORT_ID: R-iot-t05a-9d37f1-7ec5b0a3
TASK_ID: iot-t05a-9d37f1
STATUS: SUCCESS

## GIT_EVIDENCE
- **Branch hiện tại:** `main` (`main...origin/main [ahead 7]`).
- **Commit LOCAL đã tạo:** `623e005` — `feat(node-a): add pure C++ ISO-8601 UTC parser and native Unity tests` (exit code `0`).
- **Danh sách file đã stage và commit (4 file thuộc `firmware/node-environment/`):**
  - `firmware/node-environment/lib/utc_time/src/utc_time.h`
  - `firmware/node-environment/lib/utc_time/src/utc_time.cpp`
  - `firmware/node-environment/test/test_utc_time/test_main.cpp`
  - `firmware/node-environment/src/main.cpp`
- **Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git` (`origin/main` giữ nguyên tại `bfdc875` — **KHÔNG push, KHÔNG merge, KHÔNG đổi branch/remote**).
- **Trạng thái working tree sau commit (`git status --short --branch`):** Chỉ còn `.ai-team/` và `AGENTS.md` untracked; commit Node B (`47d5fe0`), commit `CommandGuard` Node A (`271ba42`) và toàn bộ commit trước bảo toàn nguyên vẹn; quét bí mật trên staged diff sạch (`0` matches).

## SUMMARY
- **Mục tiêu T05A:** Tạo module parser ISO-8601 UTC thuần C++ (`"YYYY-MM-DDTHH:MM:SSZ"` → `int64_t` epoch ms) cho Node A (`firmware/node-environment`), độc lập `Arduino.h`, không dùng `mktime()`, không dùng mạng/MQTT, kiểm tra chặt lịch/năm nhuận/UTC/overflow, không sinh timestamp mặc định khi lỗi, viết Unity native tests, chạy lại toàn bộ tests và build `sim`/`real`, đồng thời ghi nhận rủi ro dangling pointer ở `CommandGuard` Node A vào `RISKS` mà không sửa ngoài mục tiêu parser.
- **Kết quả thực tế & Đối chiếu Acceptance:**
  1. Đã tạo [utc_time.h](file:///E:/IoT/firmware/node-environment/lib/utc_time/src/utc_time.h) và [utc_time.cpp](file:///E:/IoT/firmware/node-environment/lib/utc_time/src/utc_time.cpp) trong `namespace node_env` chỉ dùng `<cstddef>`, `<cstdint>`, `<climits>`.
  2. Thuật toán chuyển đổi dùng công thức proleptic Gregorian thuần số nguyên (`daysFromCivil`, không phụ thuộc `mktime`/`tzset`/timezone hệ điều hành):
     - Hỗ trợ chính xác `"YYYY-MM-DDTHH:MM:SSZ"` dài đúng 20 ký tự, kiểm tra năm `[1..9999]`, tháng `[1..12]`, ngày theo từng tháng & quy tắc năm nhuận `%4/%100/%400`, giờ `[0..23]`, phút `[0..59]`, giây `[0..59]`.
     - Từ chối rõ ràng offset múi giờ (`+07:00`, `-05:00`, `+00:00` → `UNSUPPORTED_TIMEZONE_OFFSET`), chữ `'z'` thường (`INVALID_UTC_DESIGNATOR`), thiếu `'Z'` / giây thập phân / khoảng trắng / sai dấu ngăn (`INVALID_LENGTH` / `INVALID_FORMAT`), `nullptr` (`NULL_INPUT`), và tràn số `int64_t` (`OVERFLOW`). Khi lỗi, `tryParseIso8601UtcMs` giữ nguyên biến đích, tuyệt đối không tạo timestamp giả.
  3. Đã viết 6 Unity test cases tại [test_main.cpp](file:///E:/IoT/firmware/node-environment/test/test_utc_time/test_main.cpp) và chạy `pio test -d firmware/node-environment -e native -v`: **23/23 PASS** (`8/8` `test_automation`, `9/9` `test_command_guard`, `6/6` `test_utc_time`, exit code `0`, `8.06s`).
  4. Tích hợp `UtcParser::expectedFormat()` vào boot log trong [main.cpp](file:///E:/IoT/firmware/node-environment/src/main.cpp) (không giả lập timestamp runtime) và build thành công cả `sim` (exit code `0`, `59.47s`) và `real` (exit code `0`, `77.51s`), tạo commit local `623e005`.

## ROOT_CAUSE
Không áp dụng (T05A là task triển khai module parser UTC mới và unit test cho Node A, không phải task sửa bug).

## FILES_CHANGED
1. **[utc_time.h](file:///E:/IoT/firmware/node-environment/lib/utc_time/src/utc_time.h)** *(tạo mới, 59 dòng)*
   - Khai báo `UtcParseError`, `UtcParseResult` và lớp `UtcParser` (`parseIso8601UtcMs`, `tryParseIso8601UtcMs`, `civilUtcToEpochMs`, `isLeapYear`, `daysInMonth`, `expectedFormat`, `errorToString`).
2. **[utc_time.cpp](file:///E:/IoT/firmware/node-environment/lib/utc_time/src/utc_time.cpp)** *(tạo mới, 233 dòng)*
   - Cài đặt kiểm tra độ dài có chặn trên, định dạng nghiêm ngặt `"YYYY-MM-DDTHH:MM:SSZ"`, quy tắc năm nhuận/tháng/ngày/giờ/phút/giây, thuật toán `daysFromCivil` thuần `int64_t` và chặn tràn số `LLONG_MAX`/`LLONG_MIN` trước phép nhân/cộng.
3. **[test_main.cpp](file:///E:/IoT/firmware/node-environment/test/test_utc_time/test_main.cpp)** *(tạo mới, 243 dòng)*
   - 6 Unity test cases kiểm tra: các mốc epoch UTC chuẩn (`1970-01-01T00:00:00Z`, `1969-12-31T23:59:59Z`, `2026-11-16T01:40:10Z` & `01:40:40Z` từ JSON mẫu, mốc `2038`, `2106`, `0001`, `9999`), năm nhuận (`2000`, `2024` hợp lệ; `1900`, `2100`, `2026` không hợp lệ cho 29/02; sai ngày cuối tháng và năm `0000`), giá trị biên giờ/phút/giây (`24`, `60`) & giữ nguyên biến sentinel khi lỗi, từ chối timezone offset (`+07:00`, `-05:00`, `+00:00`, `'z'`) và format lỗi, chặn `OVERFLOW` với `300000000`/`-300000000`/`LLONG_MAX`, và phối hợp đọc UTC đưa vào `CommandGuard` Node A.
4. **[main.cpp](file:///E:/IoT/firmware/node-environment/src/main.cpp)** *(sửa, +4/-1 dòng)*
   - Include `utc_time.h` và in `utc_format=YYYY-MM-DDTHH:MM:SSZ` trong `logBootBanner()` để kiểm chứng biên dịch và liên kết `libutc_time.a` trên cả `sim` và `real` mà không sửa `command_guard` hay tạo timestamp giả.

## COMMANDS_RUN
1. Precheck danh sách file `firmware/node-environment`, đọc `contracts/mqtt-v1.md` & command JSON examples, `git status`, `git log -n 6`, `git diff`: **exit code 0**.
2. Đối chiếu các mốc epoch UTC bằng Python `datetime.timezone.utc`: **exit code 0**.
3. Chạy toàn bộ Unity native tests Node A:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" test -d "E:\IoT\firmware\node-environment" -e native -v`
   - Kết quả: **exit code 0** (`23 test cases: 23 succeeded in 00:00:08.064`).
4. Build Node A `sim`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-environment" -e sim`
   - Kết quả: **exit code 0** (`sim SUCCESS 00:00:59.470`).
5. Build Node A `real`:
   - Lệnh: `$env:PLATFORMIO_CORE_DIR = "E:\IoT\.pio-home"; & "C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe" run -d "E:\IoT\firmware\node-environment" -e real`
   - Kết quả: **exit code 0** (`real SUCCESS 00:01:17.508`).
6. Kiểm tra artifact `firmware.bin`/`.elf`, stage đích danh 4 file T05A, quét bí mật & phạm vi staged diff, commit local `623e005`, kiểm tra `#include` không chứa `Arduino.h`/`ctime`/`time.h`/`mktime` và xác nhận `47d5fe0` giữ nguyên: **exit code 0**.

## TEST_RESULTS
- **OBSERVED — Unit Test Native (`pio test -d firmware/node-environment -e native -v`):** **23/23 PASS** (`0` Failures, `0` Ignored, exit code `0`, `8.06s`):
  - `native:test_automation`: **8/8 PASS** (`2.95s`).
  - `native:test_command_guard`: **9/9 PASS** (`2.64s`).
  - `native:test_utc_time`: **6/6 PASS** (`2.47s`):
    1. `test_known_utc_epochs_and_contract_command_timestamps`: PASS
    2. `test_leap_year_and_calendar_month_day_validation`: PASS
    3. `test_time_field_boundaries_and_try_parse_preserves_output_on_error`: PASS
    4. `test_timezone_offsets_and_format_errors_rejected`: PASS
    5. `test_int64_overflow_guards_in_civil_conversion`: PASS
    6. `test_utc_parser_integrates_with_command_guard_without_mutating_guard`: PASS
- **OBSERVED — Build Firmware `sim` (`pio run -e sim`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- command_guard |-- automation |-- utc_time`, `RAM: 7.4% (24308 / 327680 B)`, `Flash: 20.4% (267120 / 1310720 B)`, `firmware.bin` = `271.296` B, `firmware.elf` = `5.740.928` B).
- **OBSERVED — Build Firmware `real` (`pio run -e real`):** **PASS** (exit code `0`, `0` warning, `Dependency Graph: |-- command_guard |-- automation |-- utc_time`, `RAM: 7.4% (24308 / 327680 B)`, `Flash: 20.4% (267120 / 1310720 B)`, `firmware.bin` = `271.296` B, `firmware.elf` = `5.740.928` B).
- **NOT_VERIFIED — JSON parser (`ArduinoJson`), đồng bộ SNTP trên Wi-Fi, Wokwi simulation và phần cứng ESP32 thật:** Chưa triển khai tầng JSON/mạng và chưa chạy trên phần cứng hay mô phỏng.

## EVIDENCE
- Kết quả chạy Unity trên host: `23 test cases: 23 succeeded in 00:00:08.064`, trong đó toàn bộ vector epoch đã đối chiếu trực tiếp với Python `datetime.timezone.utc`.
- Build `sim` và `real` trên `espressif32@8.0.0` đều biên dịch `libutc_time.a` cùng `libcommand_guard.a` và `libautomation.a`, không có warning/error.
- Kiểm tra tệp `#include` xác nhận `utc_time.h` và `utc_time.cpp` chỉ dùng `<cstddef>`, `<cstdint>`, `<climits>`, không có `Arduino.h`, `ctime`, `time.h` hay lời gọi `mktime()`.
- Commit local `623e005` trên nhánh `main` chứa đúng 4 file của T05A (`4 files changed, 538 insertions(+), 1 deletion(-)`).

## RISKS
- **Rủi ro dangling pointer `expected_device_id` ở `CommandGuard` Node A (kế thừa từ T04B, chưa sửa theo phạm vi T05A):** Trong `firmware/node-environment/lib/command_guard/src/command_guard.cpp` (dòng 51–54), `config_.expected_device_id` hiện lưu con trỏ `const char*` trực tiếp từ `raw_config` thay vì sao chép vào buffer nội bộ như Node B (`47d5fe0`). Với giá trị mặc định literal `"node-a"` hiện tại không gây lỗi, nhưng nếu sau này truyền buffer tạm trên stack vào `CommandGuardConfig` cho Node A sẽ phát sinh rủi ro dangling pointer (đã giữ nguyên không sửa ngoài mục tiêu parser theo đúng chỉ thị T05A).
- **Giới hạn định dạng timestamp theo contract v1:** `UtcParser` từ chối mọi biến thể ngoài `"YYYY-MM-DDTHH:MM:SSZ"` (như mili-giây `.000Z` hoặc offset `+00:00`). Nếu Backend sau này xuất JSON có phần thập phân giây (ví dụ `Date.toISOString()` mặc định trong Node.js có `.000Z`), phía Backend cần chuẩn hóa bỏ phần mili-giây hoặc nhóm phải mở rộng quy ước hợp đồng trước khi nối `ArduinoJson`.
- **Chưa đồng bộ hàm `utc_time` sang Node B:** `lib/utc_time` hiện mới nằm trong `firmware/node-environment`; Node B cũng cần parser UTC tương tự khi phân tích `issued_at`/`expires_at` của `command`.

## BLOCKERS
Không có blocker nào chặn T05A (đã hoàn tất và có commit local `623e005`).

## PROPOSALS
- **P-01: Chuẩn hóa phần thập phân giây từ `Node.js` (`.000Z` vs `Z`) & triển khai parser UTC tương ứng cho Node B (`T05B`)**
  - **Vấn đề & Bằng chứng:** `contracts/mqtt-v1.md` quy định `"YYYY-MM-DDTHH:MM:SSZ"` (không có mili-giây) và `UtcParser` kiểm tra nghiêm ngặt độ dài 20 ký tự; trong khi `new Date().toISOString()` của Node.js mặc định sinh chuỗi 24 ký tự có `.sssZ`. Đồng thời Node B chưa có `utc_time`.
  - **Phương án đề nghị:** Triển khai **T05B** bổ sung `lib/utc_time` + Unity tests cho `firmware/node-security`, và lưu ý Backend đảm bảo xuất chuẩn 20 ký tự `"YYYY-MM-DDTHH:MM:SSZ"` (hoặc trao đổi nhóm nếu cần cho phép `.sssZ` có kiểm soát).
  - **Lợi ích dự kiến:** Đồng bộ khả năng parse `issued_at`/`expires_at` ở cả hai ESP32 và tránh lỗi từ chối hàng loạt lệnh từ Backend Node.js vì thừa `.000Z`.
  - **Trade-off / Rủi ro:** Không ảnh hưởng hợp đồng nếu Backend cắt mili-giây đúng định dạng v1 đã ghi.
  - **Phạm vi file:** `firmware/node-security/lib/utc_time/**`, `firmware/node-security/test/test_utc_time/**`, `firmware/node-security/src/main.cpp`.
  - **Kiểm thử cần có:** `pio test -d firmware/node-security -e native -v` + `pio run -e sim`/`real`.
  - **Ưu tiên:** `P1` — **Trạng thái:** chưa được phê duyệt.

## QUESTIONS_FOR_GPT
Không có.

## NEXT
1. Chuyển sang **T05B**: triển khai `UtcParser` (`"YYYY-MM-DDTHH:MM:SSZ"`) + Unity native tests và build `sim`/`real` cho **Node B** (`firmware/node-security`), đồng thời có thể xử lý fix nhỏ `expected_device_id_` ở Node A nếu GPT mở task chỉnh `command_guard` Node A trước bước ghép JSON Codec.

AI_TEAM_REPORT_END: R-iot-t05a-9d37f1-7ec5b0a3
