AI_TEAM_REPORT_ID: R-iot-t00-a31f6c-0edabe42
TASK_ID: iot-t00-a31f6c
STATUS: SUCCESS

## GIT_EVIDENCE
- **Trạng thái thao tác Git:** Chỉ đọc (`read-only`), không stage, không commit, không push, không thay đổi branch hoặc working tree.
- **Branch hiện tại:** `main` (tracking `origin/main` tại commit `bfdc875ebf486df4ee857c65a7acf3bfc2788304` — `docs: cap nhat README theo ke hoach hai ESP32 va BOM firmware`).
- **Branch khác đã ghi nhận:** local `docs/2-project-readme` (`46dc82c`); remote `origin/docs/2-project-readme` (`46dc82c`), `origin/hoang` (`1cd0a8c`), `origin/main` (`bfdc875`).
- **Remote (`origin`):** `https://github.com/phamhungcrab/IoT.git` (fetch & push).
- **Thay đổi chưa commit (`git status --short --branch`):** Không có tracked file nào bị sửa hay staged; có 2 mục untracked cục bộ là `.ai-team/` và `AGENTS.md`.
- **Commit SHA / Push:** Không áp dụng (task T00 chỉ khảo sát read-only).

## SUMMARY
- **Mục tiêu T00:** Khảo sát read-only repository `E:\IoT`, kiểm tra Git, đọc tài liệu hiện có (`README.md`, plan, BT02), kiểm tra hệ điều hành/Git/Python/PlatformIO CLI/Wokwi, và đối chiếu mâu thuẫn thiết kế trước khi triển khai T01.
- **Kết quả thực tế & Đối chiếu Acceptance:**
  1. **Xác minh root `E:\IoT` (Đạt):** `E:\IoT` **KHÔNG phải project trống** như nhãn `NEW` của Controller; đây là repository tài liệu đã có sẵn lịch sử Git, [README.md](file:///E:/IoT/README.md) và thư mục `docs/`, nhưng **chưa có** thư mục `firmware/`, `contracts/` và chưa có `.gitignore`.
  2. **Git state (Đạt):** Đọc được branch `main`, remote `origin` (`phamhungcrab/IoT.git`), `git status` chỉ có `.ai-team/` và `AGENTS.md` untracked; dữ liệu repo nguyên vẹn.
  3. **Khả năng truy cập tài liệu (Đạt):** Đọc đầy đủ [README.md](file:///E:/IoT/README.md), [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md), trích xuất toàn văn + XML của [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx), kiểm tra được [Bao_cao_BT01_IoT_Lumi_Smart_Home.docx](file:///E:/IoT/docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx) và metadata [PhamNgocHung.pdf](file:///E:/IoT/docs/PhamNgocHung.pdf); phát hiện **2 mâu thuẫn lớn** (DHT11 thật vs DHT22 trong plan/BOM; chỉ tiêu định lượng BT02 thực chất **không hề bị để trống**) cùng nhiều điểm cần chốt ở hợp đồng MQTT và xung đột Home/Away.
  4. **PlatformIO CLI (Đạt):** `pio`/`platformio` **chưa nằm trong `PATH`**, nhưng **đã có sẵn** bản tích hợp của PlatformIO IDE tại `C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe` (`PlatformIO Core, version 6.2.0`), gọi được trực tiếp trong shell Antigravity qua đường dẫn đầy đủ. Tuy nhiên chưa có cache `espressif32` platform/toolchain/thư viện trong `~/.platformio`.
  5. **Công cụ Wokwi (Đạt):** Chưa cài `wokwi-cli`, chưa đặt `WOKWI_CLI_TOKEN`, và **chưa cài extension `wokwi.wokwi-vscode`** ở cả Antigravity, VS Code lẫn Cursor.
  6. **Không tạo/sửa file (Đạt):** Không có bất kỳ file nào được tạo, sửa hay xóa trong `E:\IoT` hoặc môi trường hệ thống.

## ROOT_CAUSE
Không áp dụng (đây là task khảo sát read-only, không phải task sửa bug).

*Lưu ý khảo sát nguyên nhân sai lệch tài liệu:* Việc [README.md](file:///E:/IoT/README.md#L127) và [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L291) ghi rằng Bảng Yêu cầu phi chức năng trong BT02 "để trống" là do các giá trị `≤2`, `≤30`, `≥24` trong [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx) nằm trong thẻ công thức toán OMML (`{http://schemas.openxmlformats.org/officeDocument/2006/math}t`) thay vì thẻ văn bản Word chuẩn (`w:t`), dẫn đến trình đọc chỉ quét `w:t` bỏ sót các con số này.

## FILES_CHANGED
Không có file nào bị thay đổi, tạo mới hoặc xóa trong toàn bộ task T00 (`git status --short --branch` đầu và cuối phiên giữ nguyên).

## COMMANDS_RUN
1. Liệt kê cây thư mục `E:\IoT` và kiểm tra Git read-only (`Get-ChildItem`, `git -C "E:\IoT" status/branch/remote/log`): **exit code 0**.
2. Kiểm tra OS, PowerShell, các executable trên `PATH`, phiên bản `git`/`python`/`py`, kiểm tra `~/.platformio/penv/Scripts` và thư mục extension VS Code/Antigravity: **exit code 0**.
3. Kiểm tra `pio.exe --version`, cache `~/.platformio/platforms` & `packages`, chạy `antigravity --list-extensions --show-versions`, `code --list-extensions --show-versions`, tìm dấu vết Wokwi, kiểm tra cấu trúc ZIP của 2 file `.docx`: **exit code 0** (ghi chú: `antigravity --list-extensions` in 1 cảnh báo `extensionManagementService depends on antigravityAnalytics which is NOT registered` lên stderr nhưng vẫn trả danh sách extension đầy đủ).
4. Trích xuất toàn văn và các bảng từ `docs/Bao_cao_BT02_IoT.docx` bằng Python `zipfile` + `xml.etree.ElementTree`: **exit code 0**.
5. Kiểm tra `platformio.exe --version`, `docker`/`mosquitto`/`esptool`/`wokwi`, `cursor --list-extensions`, `npm list -g`, `git show-ref`, kiểm tra cấu trúc `BT01` và `PhamNgocHung.pdf`: **exit code 0**.
6. Kiểm tra XML tags trong Bảng 2 `BT02`, các trình biên dịch C/C++ (`gcc`/`g++`), `node`/`npm`/`docker`/`pytest` version, `~/.platformio/appstate.json`: **exit code 1** (nguyên nhân duy nhất: PowerShell 5.1 không hỗ trợ tham số `-maxdepth` trong lệnh `Get-ChildItem` ở dòng cuối; các phần trước của script đều in đủ output).
7. Chạy lại lệnh kiểm tra `g++ --version`, danh sách file top-level của `platformio.platformio-ide-3.3.4-win32-x64`, `pip list` trong penv PlatformIO, `docker info` (read-only), và xác nhận lại `git status`: **exit code 0** (riêng `docker info` trả lỗi pipe vì Docker Desktop daemon không chạy, được `try/catch` bắt lại).

## TEST_RESULTS
- **Unit / Integration / Firmware Build / Wokwi / Hardware E2E:** `NOT_VERIFIED` — T00 là khảo sát read-only, bị cấm build, khởi tạo PlatformIO, cài extension/package hoặc chạy mô phỏng.
- **Xác minh đọc/parse tài liệu & tool version (OBSERVED):**
  - Đọc trực tiếp `README.md` (166 dòng), `docs/PLAN_PHAN_CUNG_FIRMWARE.md` (327 dòng), `.ai-team/DECISIONS.md`, `.ai-team/PROJECT_STATE.md`.
  - Parse thành công `docs/Bao_cao_BT02_IoT.docx` (15 zip entries, 4 bảng, 1 ảnh `word/media/image1.png`) và xác nhận `docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx` (21 zip entries, 181 đoạn văn bản không rỗng) + `docs/PhamNgocHung.pdf` (`%PDF-1.7`, ~10 trang `/Type /Page`).
  - Xác nhận chạy phiên bản thành công: `PlatformIO Core, version 6.2.0` (qua `pio.exe` và `platformio.exe` trong penv), `git version 2.51.1.windows.1`, `Python 3.14.3` + `pytest 9.1.1`, `g++.exe (tdm64-1) 10.3.0`, `node v24.14.0`, `npm 11.13.0`, `Docker version 29.6.2`.

## EVIDENCE

### 1. Cấu trúc hiện tại tại `E:\IoT`
- Có: [README.md](file:///E:/IoT/README.md) (14.100 B), `docs/` ([Bao_cao_BT01_IoT_Lumi_Smart_Home.docx](file:///E:/IoT/docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx) 2.038.662 B, [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx) 256.410 B, [PhamNgocHung.pdf](file:///E:/IoT/docs/PhamNgocHung.pdf) 660.970 B, [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md) 25.590 B), `.git/`, `.ai-team/`, `AGENTS.md` (19.146 B).
- Chưa có: `firmware/`, `contracts/`, `.gitignore` (cũng không có quy tắc bỏ qua `.pio/` trong `.git/info/exclude`).
- Nhánh `origin/hoang` chỉ có `docs/Bao_cao_BT01_IoT_Lumi_Smart_Home.docx`; nhánh `docs/2-project-readme` chỉ có bản cũ `Bao_cao_BT01_IoT_Lumi_Smart_Home.docx` và `README.md`.

### 2. Môi trường phát triển đã kiểm chứng vs chưa kiểm chứng
- **Hệ điều hành & Terminal:** Windows 10 (`10.0.19045.0`), PowerShell `5.1.19041.6456`.
- **PlatformIO CLI:**
  - `pio` / `platformio` không có trong `PATH`.
  - Có sẵn tại `C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe` (và `platformio.exe`), phiên bản `PlatformIO Core, version 6.2.0` (Python `3.11.7`, `pyserial 3.5`, `pyelftools 0.33`).
  - **Cách dùng trong Antigravity:** Gọi trực tiếp `"C:\Users\HUNG PHAM\.platformio\penv\Scripts\pio.exe"` hoặc thêm `C:\Users\HUNG PHAM\.platformio\penv\Scripts` vào `$env:PATH` của phiên lệnh chạy build/test ở các task sau.
  - **Hạn chế:** `~/.platformio/platforms` chưa tồn tại và `~/.platformio/packages` mới chỉ có `contrib-piohome` → chưa có `espressif32`, toolchain biên dịch ESP32, Arduino framework hay thư viện cảm biến/MQTT.
- **IDE & Wokwi:**
  - VS Code có `platformio.platformio-ide@3.3.4`, `ms-vscode.cpptools@1.35.6`, `ms-vscode.cmake-tools@1.25.10`.
  - Antigravity có 42 extension (không có `platformio-ide` và không có Wokwi).
  - **Wokwi:** Chưa cài `wokwi.wokwi-vscode` (ở cả VS Code, Antigravity, Cursor), chưa có `wokwi-cli`, chưa có `WOKWI_CLI_TOKEN`. Phương án chạy Wokwi offline/headless/IoT Gateway tại local **chưa kiểm chứng được**.
- **Công cụ hỗ trợ test độc lập trên host (không cần mạch thật):**
  - `g++.exe (tdm64-1) 10.3.0` (`E:\TDM-GCC-64\bin\g++.exe`) sẵn trên `PATH` → khả thi để chạy `pio test -e native` (chưa thử build ở T00).
  - `node v24.14.0` + `npm 11.13.0` và `Python 3.14.3` + `pytest 9.1.1` sẵn trên `PATH` → khả thi cho harness test & mock MQTT broker trên `127.0.0.1` (lưu ý `docker` 29.6.2 hiện chưa bật daemon và `mosquitto` chưa cài local).

### 3. Đối chiếu `README.md`, `PLAN_PHAN_CUNG_FIRMWARE.md` và `Bao_cao_BT02_IoT.docx` (REVIEW)
1. **Mâu thuẫn DHT11 thật vs DHT22 (Quan trọng):**
   - Bối cảnh task T00 nêu: *"Node A sử dụng DHT11 thật; DHT22 chỉ thay thế trong Wokwi."*
   - Ngược lại, [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx) (Mục 6 BOM) ghi *"SHT31 (hoặc DHT22)"*; [README.md](file:///E:/IoT/README.md#L69) và [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L37) (cùng Mục 4 và Bảng 4.1) đều chốt dùng **DHT22 cho cả mạch thật lẫn Wokwi**.
   - Cần tách driver/build flag (`REAL` dùng `DHT11`, `SIM` dùng `DHT22`), chú ý chu kỳ đọc tối thiểu (≥2s an toàn cho cả hai), dải đo hẹp và sai số lớn hơn của DHT11 (`0–50°C ±2°C`, `20–80/90% RH ±5%` so với ngưỡng hysteresis quạt `28°C–30°C`), và xác minh module DHT11 thật có sẵn điện trở pull-up hay không.
2. **Mâu thuẫn nhận định "BT02 để trống chỉ tiêu định lượng":**
   - [README.md](file:///E:/IoT/README.md#L127) và [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L291) cho rằng Bảng Yêu cầu phi chức năng trong BT02 còn để trống số liệu.
   - Thực tế trích xuất toàn bộ XML từ [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx) cho thấy BT02 **đã chốt đầy đủ**: độ trễ điều khiển LAN `≤2 giây` (≥95% trong 20 lần), telemetry môi trường `5 giây/lần`, sự kiện cửa/chuyển động `≤1 giây`, phục hồi Wi-Fi/MQTT `≤30 giây` (5 lần thử), vận hành liên tục `≥24 giờ`, lưu trữ tối thiểu `7 ngày`. Các số "đề xuất" trong bảng Mục 9 của Plan thực chất khớp hoàn toàn với BT02.
   - Đồng thời lưu ý Bảng 1 của BT02 còn dòng cuối chưa biên tập sạch (`"Tự test đi ai rảnh"` ở mục Trực quan hóa) và mục `"Xác thực thiết bị"` mô tả chưa rõ cách kiểm thử.
3. **BH1750 (REAL) vs LDR (Wokwi SIM):**
   - [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L47) tách đúng I2C (`GPIO 21/22`) và ADC1 (`GPIO 34`), phân biệt `light_lux` vs `light_raw` + `light_source`. Tuy nhiên rule bật/tắt đèn ở Mục 3.1 viết theo lux (`<100 lux` / `>150 lux`) mà chưa quy định cách đánh giá ngưỡng khi chạy `LDR_SIM` ở Wokwi (nếu `light_lux = null` thì automation trên Node A ở chế độ `SIM` cần ngưỡng raw/ước lượng riêng hoặc quy đổi rõ ràng có gắn cờ nguồn `LDR_SIM`). Trên Wokwi, chân `VCC` của module LDR cần nối `3V3` (không nối `5V` vào `AO` -> `GPIO 34`).
4. **Hai node, GPIO & Xung đột logic Node B:**
   - Pinout dự kiến trong Plan (`GPIO 16, 21, 22, 34, 25, 26` cho Node A; `GPIO 27, 32, 18, 19, 26, 33` cho Node B) tránh đúng GPIO6–11, strapping pins và ADC2 khi bật Wi-Fi; dùng đúng `GPIO 32/33` (có `INPUT_PULLUP`) cho reed switch và công tắc Home/Away.
   - **Điểm chưa chốt ở Node B:** (a) Quy tắc xung đột giữa công tắc vật lý Home/Away (GPIO 33) và lệnh MQTT `HOME/AWAY` từ app chưa được định nghĩa (nên dùng edge-transition / last-writer-wins); (b) Chưa chốt PIR (`GPIO 27`) trong chế độ `AWAY` có trực tiếp kích hoạt còi/LED cảnh báo cùng mức với mở cửa hay chỉ phát event `motion_detected`.
5. **Hợp đồng MQTT sơ bộ ([PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L208)):**
   - Đã có cấu trúc tốt (`smarthome/v1/{device_id}/...`, `command` không retained, `command_id` + dedup, tách desired command vs reported state, LWT).
   - **Còn thiếu / chưa thống nhất:**
     - Chưa có payload schema chuẩn cho `fan` (Node A), chế độ `AUTO`/`MANUAL`, toàn bộ `event`/`command`/`state` của Node B (`door_open`, `motion_detected`, `alarm_on`, `servo_angle`, `security_mode`), payload `status` (JSON hay plain string `online`/`offline`), và topic/payload cấu hình ngưỡng tự động (BT02 Mục 2 yêu cầu người dùng cấu hình ngưỡng).
     - `expires_at` trong ví dụ đang dùng chuỗi ISO-8601 UTC (`"2026-11-14T12:00:30Z"`), sẽ không đối chiếu được nếu node chạy offline/chưa sync NTP (`time_synced=false`); cần bổ sung hoặc dùng `ttl_ms`/`ttl_sec` tương đối.
6. **An toàn điện:**
   - Plan đã cảnh báo đúng logic `3,3V`, không đấu `220V` trên breadboard, dùng MOSFET/driver + flyback cho quạt, cấp nguồn 5V riêng (≥2A) nối chung `GND` cho SG90/tải. Cần kiểm tra thực tế điện áp chân `OUT` của HC-SR501 và loại module active buzzer (kích mức HIGH hay LOW để đặt trạng thái khởi động an toàn trên GPIO 18).

## RISKS
- **Rủi ro thiếu mạng / tải package khi sang T01:** Vì `~/.platformio/platforms` chưa có `espressif32`, lần build ESP32 đầu tiên sẽ cần kết nối Internet để tải toolchain + framework + thư viện (`PubSubClient`, `ArduinoJson`, `DHT`, `BH1750`, `ESP32Servo`).
- **Rủi ro tắc ở khâu chạy Wokwi tự động:** Không có `wokwi-cli`, không có `WOKWI_CLI_TOKEN` và chưa có extension Wokwi trong VS Code/Antigravity. Ngoài ra, mô phỏng kết nối từ Wokwi tới Mosquitto trên localhost PC phụ thuộc Wokwi Private IoT Gateway (thường cần license/extension cấu hình).
- **Rủi ro lộ file tạm / build artifact vào Git:** Repo hiện chưa có `.gitignore`, rất dễ commit nhầm `.pio/`, `.ai-team/` hoặc file cấu hình Wi-Fi/MQTT chứa mật khẩu khi bắt đầu scaffold.
- **Rủi ro sai lệch tài liệu & phần cứng:** Nếu `README.md`, `PLAN_PHAN_CUNG_FIRMWARE.md` và mã nguồn dùng DHT11/DHT22 không thống nhất, hoặc bỏ sót quy tắc ưu tiên công tắc Home/Away, có thể dẫn đến firmware hành xử sai khi thử nghiệm trên mạch thật.

## BLOCKERS
Không có blocker nào chặn việc hoàn thành T00 (T00 là read-only survey và đã hoàn tất). Tuy nhiên, để triển khai các task tiếp theo (T01+) cần lưu ý các điểm nghẽn môi trường và đặc tả sau:
1. **Chưa có `espressif32` platform & packages trong PlatformIO local:** Cần Internet khi chạy lệnh build ESP32 đầu tiên hoặc bước chuẩn bị môi trường ở T01/T02.
2. **Chưa có công cụ chạy Wokwi:** `wokwi-cli` và `wokwi.wokwi-vscode` chưa cài; `WOKWI_CLI_TOKEN` chưa có → chưa thể chạy mô phỏng Wokwi từ CLI/IDE nếu chưa cài hoặc chưa có tài khoản/token phù hợp (có thể build `.bin`/`.elf` và chạy unit test `native` + mock MQTT trước).
3. **Chưa có broker Mosquitto chạy sẵn trên máy:** `mosquitto` chưa cài và Docker daemon chưa bật → kiểm thử tích hợp MQTT cục bộ ở bước mock cần bật Docker Desktop/Mosquitto hoặc dùng mock broker nhẹ bằng Node.js/Python trên `127.0.0.1`.
4. **Các điểm đặc tả chưa chốt (cần GPT/người dùng xác nhận):** DHT11 thật vs DHT22 ở Wokwi (cập nhật docs hay giữ), schema đầy đủ cho Node A/B + TTL khi chưa có NTP, quy tắc xung đột công tắc vật lý Home/Away và hành vi PIR trong chế độ `AWAY`.

## PROPOSALS

- **P-01: Chốt `contracts/mqtt.md` + chuẩn hóa đối chiếu BT02 và DHT11/DHT22 trước khi code logic kết nối**
  - **Vấn đề & Bằng chứng:** [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md#L208-L265) mới có ví dụ payload cho đèn Node A; thiếu schema cho quạt, Node B (`event`/`command`/`state`), `status`, cấu hình ngưỡng, `ttl_ms` khi `time_synced=false`; [README.md](file:///E:/IoT/README.md#L93) ghi dùng DHT22 thật trong khi yêu cầu T00 ghi DHT11 thật; cả hai file hiểu nhầm bảng chỉ tiêu trong [Bao_cao_BT02_IoT.docx](file:///E:/IoT/docs/Bao_cao_BT02_IoT.docx) là để trống.
  - **Phương án đề nghị:** Tạo `contracts/mqtt.md` + `contracts/examples/` làm hợp đồng chính thức, cập nhật đính chính bảng chỉ tiêu BT02 và bảng cảm biến DHT11 (REAL) / DHT22 (SIM) trong `README.md` và `PLAN_PHAN_CUNG_FIRMWARE.md`.
  - **Lợi ích dự kiến:** Đồng bộ trước giao tiếp giữa Firmware (Hưng), Backend (Tài) và Android (Hoàng), tránh phải sửa lại toàn bộ parser JSON về sau.
  - **Trade-off / Rủi ro:** Tốn một bước duyệt tài liệu/contract ngắn trước khi viết tầng MQTT.
  - **Phạm vi file:** `contracts/mqtt.md`, `contracts/examples/*.json`, `README.md`, `docs/PLAN_PHAN_CUNG_FIRMWARE.md`.
  - **Kiểm thử cần có:** Validate JSON schema của tất cả file ví dụ bằng Python `json` / `pytest`.
  - **Ưu tiên:** `P0` — **Trạng thái:** chưa được phê duyệt.

- **P-02: Thiết kế kiến trúc 2 tầng test (`[env:native]` trên host + `[env:esp32dev_sim]` / `[env:esp32dev_real]`) và Mock MQTT Python/Node trên `127.0.0.1`**
  - **Vấn đề & Bằng chứng:** Máy hiện đã có sẵn `PlatformIO Core 6.2.0` (qua `penv\Scripts\pio.exe`), `g++ 10.3.0`, `Python 3.14.3` (`pytest 9.1.1`) và `Node v24.14.0`, nhưng chưa có `wokwi-cli`, chưa có `espressif32` cached, và chưa có Mosquitto chạy sẵn.
  - **Phương án đề nghị:** Tách business logic (hysteresis, state machine `AUTO/MANUAL`, `HOME/AWAY`, debounce, dedup `command_id`, JSON codec, sensor driver interface `DHT11`/`DHT22` & `BH1750`/`LDR_SIM`) thành thư viện C++ thuần không phụ thuộc `Arduino.h` để test nhanh trên `[env:native]`, kết hợp cấu hình PlatformIO riêng cho `sim` và `real`, kèm test harness mock MQTT trên `127.0.0.1`.
  - **Lợi ích dự kiến:** Kiểm thử độc lập ngay toàn bộ edge rules và giao thức trên máy local không phụ thuộc việc có sẵn board ESP32 thật hay license Wokwi Gateway.
  - **Trade-off / Rủi ro:** Cần viết lớp trừu tượng (`ISensor`, `IActuator`, `IMqttTransport`, clock abstraction `millis()`) ngay từ đầu khi scaffold.
  - **Phạm vi file:** `.gitignore`, `firmware/node-environment/**`, `firmware/node-security/**`, `tests/**`.
  - **Kiểm thử cần có:** `pio test -e native`, `pio run -e sim` & `pio run -e real` (sau khi tải platform), `pytest` / mock MQTT loopback test.
  - **Ưu tiên:** `P0` — **Trạng thái:** chưa được phê duyệt.

- **P-03: Bổ sung `.gitignore` chuẩn cho PlatformIO, secrets và `.ai-team/` ngay đầu T01**
  - **Vấn đề & Bằng chứng:** `E:\IoT` chưa có `.gitignore`; `.ai-team/` và `AGENTS.md` đang hiện untracked, và sắp tới `.pio/` sẽ sinh ra hàng chục MB build cache cùng file cấu hình Wi-Fi/broker cục bộ.
  - **Phương án đề nghị:** Tạo `.gitignore` loại trừ `.pio/`, `include/secrets.h` (chỉ giữ `secrets.example.h`), `.ai-team/`, `AGENTS.md` (hoặc theo chính sách repo nhóm), và file build tạm.
  - **Lợi ích dự kiến:** Ngăn rủi ro commit nhầm thông tin Wi-Fi/MQTT credentials hoặc thư mục `.pio` lên GitHub `phamhungcrab/IoT`.
  - **Trade-off / Rủi ro:** Nếu thành viên khác dùng chung controller `.ai-team/`, việc ignore `.ai-team/` giúp repo sạch sẽ hơn khi nộp bài cho giảng viên.
  - **Phạm vi file:** `.gitignore`.
  - **Kiểm thử cần có:** `git status` xác nhận các thư mục build/bí mật không bị stage.
  - **Ưu tiên:** `P1` — **Trạng thái:** chưa được phê duyệt.

## QUESTIONS_FOR_GPT
1. **Xác nhận cập nhật cảm biến Node A (REAL = DHT11, SIM = DHT22) và đính chính chỉ tiêu BT02 trong docs:** GPT và người dùng có đồng ý cho phép T01 cập nhật [README.md](file:///E:/IoT/README.md) và [PLAN_PHAN_CUNG_FIRMWARE.md](file:///E:/IoT/docs/PLAN_PHAN_CUNG_FIRMWARE.md) theo đúng thực tế phần cứng (`DHT11` thật / `DHT22` Wokwi) và ghi nhận đúng các chỉ tiêu định lượng đã có trong `Bao_cao_BT02_IoT.docx` không? *(Khuyến nghị: Có, để tài liệu và code thống nhất trước khi code firmware).*
2. **Quy tắc hành vi Node B khi mất mạng (công tắc Home/Away & PIR):** Cần chốt (a) công tắc vật lý Home/Away trên `GPIO 33` hoạt động kiểu **nút nhấn đổi trạng thái / phát hiện chuyển mạch (edge)** hay giữ mức ưu tiên cứng ghi đè app; và (b) trong chế độ `AWAY`, **PIR** chỉ gửi event `motion_detected` hay cùng kích hoạt còi/LED như mở cửa? *(Khuyến nghị: công tắc dùng edge transition / last-writer-wins và báo lại `state` lên MQTT khi online; cửa mở kích hoạt báo động ngay, PIR gửi event và tùy cấu hình kích cảnh báo kèm cooldown chống spam).*
3. **Phương án chạy Wokwi & cài platform `espressif32` ở T01:** Cho phép T01 tải `espressif32` + thư viện qua `pio.exe` (tức dùng Internet để populate `~/.platformio`), và phía người dùng dự định chạy mô phỏng Wokwi bằng cách nào trong 3 hướng: (a) cài extension `wokwi.wokwi-vscode` trong VS Code, (b) cài `wokwi-cli` + `WOKWI_CLI_TOKEN`, hay (c) chỉ xuất `wokwi.toml` + `diagram.json` + `firmware.bin` để mở thủ công trên Wokwi Web? *(Khuyến nghị: cho phép PlatformIO tải `espressif32` để biên dịch kiểm chứng, còn Wokwi xuất chuẩn `wokwi.toml` + `diagram.json` tương thích cả VS Code extension lẫn Wokwi CLI/Web).*

## NEXT
Đề xuất phạm vi cho **T01** (sau khi GPT chốt các câu hỏi trên):
1. Tạo `.gitignore` (loại trừ `.pio/`, `secrets.h`, `.ai-team/`, file tạm).
2. Chốt và xuất đặc tả giao thức đầy đủ tại `contracts/mqtt.md` + `contracts/examples/*.json` (bao gồm schema cho cả Node A & Node B, LWT `status`, `ttl_ms`, cấu hình ngưỡng) và đồng bộ lại 2 điểm sai lệch trong `README.md` & `docs/PLAN_PHAN_CUNG_FIRMWARE.md` (DHT11 thật/DHT22 Wokwi và các chỉ tiêu định lượng từ BT02).
3. Scaffold cấu trúc hai project PlatformIO (`firmware/node-environment` và `firmware/node-security`) với 3 môi trường `[env:native]`, `[env:sim]` (`WOKWI` / `DHT22` + `LDR_SIM`), `[env:real]` (`REAL` / `DHT11` + `BH1750`), kèm `wokwi.toml`, `diagram.json`, `secrets.example.h`, và chạy kiểm chứng biên dịch + unit test `native` (cần mở quyền ghi file và cho phép PlatformIO tải platform/packages nếu biên dịch ESP32 ở T01/T02).
