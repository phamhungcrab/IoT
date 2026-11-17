# SESSION HANDOFF V1

Rollover: ROLLOVER-412cc260-3c64-449f-8126-2bea929f7602
SHA-256: 3f043dec9e4e92c662d996673b80a0a3a8a0a380780184420e1aba17c78051d7

Dữ liệu được Controller kiểm tra theo version/hash. Chỉ đọc và chờ task chính thức; không thực thi handoff trong handshake.

```json
{
  "schemaVersion": 1,
  "rolloverId": "ROLLOVER-412cc260-3c64-449f-8126-2bea929f7602",
  "generation": 1,
  "reason": "SESSION_HEALTH: MALFORMED_FUNCTION_CALL 8/8 lượt gần nhất",
  "project": {
    "id": "P-16368346d48b50bf8950",
    "root": "E:\\IoT",
    "chatUrl": "https://chatgpt.com/g/g-p-6ad9818d2b288191937449c009993071-iot/c/6af5f2c5-c270-83ec-abcd-0e2e4ab3505c"
  },
  "task": {
    "type": "FIX",
    "id": "iot-t06c-8a51d9",
    "ackReportId": "R-iot-t06b-3f9a72-e028850f",
    "taskId": "iot-t06b-3f9a72",
    "projectId": "P-16368346d48b50bf8950",
    "scope": {
      "root": "E:\\IoT",
      "allowedPaths": [
        "E:\\IoT\\firmware\\node-security",
        "E:\\IoT\\.pio-home"
      ]
    },
    "instructions": "T06C — FIX nguy cơ stale/dangling pointer trong copy/move của node_sec::CommandGuard. Chỉ thực hiện microtask này.\n\nPRECHECK: Đọc source CommandGuard Node B, xác minh config_.expected_device_id trỏ vào mảng thành viên expected_device_id_ và hành vi của copy/move mặc định. Đọc read-only bản sửa Node A tại commit bbe222c để tham khảo. Kiểm tra git status và bảo toàn thay đổi có sẵn.\n\nIMPLEMENT: Nếu xác nhận lỗi, cập nhật Node B để copy constructor, move constructor, copy assignment và move assignment giữ con trỏ config_.expected_device_id luôn trỏ vào bộ đệm thuộc chính đối tượng đích. Có thể dùng copyFrom() tương tự Node A. Không heap allocation. Không thay đổi expected_device_id mặc định node-b, validation, dedup ring-buffer, TTL hoặc các quy tắc an ninh HOME/AWAY/PIR. Đảm bảo self-assignment an toàn. Không thay đổi API công khai không cần thiết.\n\nTEST: Thêm Unity tests cho copy construction, move construction, copy/move assignment, nguồn cấu hình từ buffer tạm, kết thúc scope của đối tượng nguồn, self-assignment và fallback cấu hình lỗi. Không tạo test cố tình truy cập bộ nhớ đã giải phóng. Chạy toàn bộ pio test -d firmware/node-security -e native -v và pio run -e sim/real với PLATFORMIO_CORE_DIR=E:\\IoT\\.pio-home. Ghi số test, exit code, warnings và RAM/Flash.\n\nSCOPE: Không sửa Node A, contracts, docs, README, AGENTS.md, .ai-team. Không triển khai ThingsBoard provisioning, MQTT, JSON, TLS hay driver. Không đưa credentials thật vào source.\n\nGIT: Nếu toàn bộ tests/build PASS, stage chính xác file Node B thuộc FIX, kiểm tra staged diff và secrets, tạo commit LOCAL riêng, ghi SHA. Không push, merge, rebase, amend, reset, stash hoặc git add -A. Nếu lỗi không thể xử lý, báo PARTIAL/BLOCKED và không commit như đã hoàn tất.\n\nOUTPUT: DEV_REPORT nêu ROOT_CAUSE với bằng chứng từ source, cách sửa, các test thực chạy, FILES_CHANGED, TEST_RESULTS, RISKS, BLOCKERS và GIT_EVIDENCE. Không tự thực hiện task tiếp theo.",
    "acceptance": [
      "Xác minh và khắc phục nguy cơ con trỏ config_.expected_device_id trỏ sang đối tượng nguồn sau copy/move.",
      "Có unit tests bao phủ copy/move constructor, assignment và vòng đời bộ nhớ.",
      "Giữ nguyên hành vi xác thực node-b, CommandGuard và SecurityController.",
      "Toàn bộ native tests và build Node B SIM/REAL có kết quả thực tế.",
      "Nếu đạt, tạo commit local riêng; không push hoặc merge."
    ]
  },
  "reportId": null,
  "executionId": null,
  "checkpoint": {
    "phase": "READY",
    "taskId": null,
    "pendingPacketId": "iot-t06c-8a51d9",
    "completedTaskIds": [
      "iot-t01a-7c42e9",
      "iot-t01b-2d69a8",
      "iot-t02a-ec47b1",
      "iot-t02b-6f93c2",
      "iot-t03a-71c8e4",
      "iot-t03b-4e8c27",
      "iot-t03c-b6a29f",
      "iot-t04a-85e3d1",
      "iot-t04b-6c91e2",
      "iot-t05a-9d37f1",
      "iot-t05b-3ad917"
    ],
    "processedPacketIds": [
      "iot-t00-a31f6c",
      "iot-t01a-7c42e9",
      "iot-t01b-2d69a8",
      "iot-t02a-ec47b1",
      "iot-t02b-6f93c2",
      "iot-t03a-71c8e4",
      "iot-t03b-4e8c27",
      "iot-t03c-b6a29f",
      "iot-t04a-85e3d1",
      "iot-t04b-6c91e2",
      "iot-t05a-9d37f1",
      "iot-t05b-3ad917",
      "iot-t06a-7f42c9",
      "iot-t06b-3f9a72"
    ]
  },
  "git": {
    "head": "c760f17dd0c3b8e24c5aa75f29b1c08f088afe7b",
    "baseline": "d3038d81ef15c200cbb9786bca59c15d560d51f5",
    "status": [
      "?? AGENTS.md"
    ]
  },
  "lastDelivery": {
    "reportId": "R-iot-t06b-3f9a72-e028850f",
    "taskId": "iot-t06b-3f9a72",
    "stage": "ACK_PERSISTED",
    "integrity": {
      "preSubmit": "VERIFIED",
      "sourceHash": "cfd8b1e3b33674e9f247faf82aed842f25224d9f15cc051e2cd912cb1728448c",
      "submittedPayload": "VERIFIED"
    },
    "ack": {
      "packetId": "iot-t06c-8a51d9",
      "type": "FIX",
      "messageId": "assistant-639c6bfa-2d00-4178-8204-5e99cdf1b6b7"
    }
  },
  "acceptedArtifacts": [
    {
      "taskId": "iot-t04a-85e3d1",
      "reportId": "R-iot-t04a-85e3d1-b3e2ad65",
      "packetId": "iot-t04b-6c91e2",
      "archiveFile": "R-iot-t04a-85e3d1-b3e2ad65.finalized.json"
    },
    {
      "taskId": "iot-t04b-6c91e2",
      "reportId": "R-iot-t04b-6c91e2-55ab67c0",
      "packetId": "iot-t05a-9d37f1",
      "archiveFile": "R-iot-t04b-6c91e2-55ab67c0.finalized.json"
    },
    {
      "taskId": "iot-t05a-9d37f1",
      "reportId": "R-iot-t05a-9d37f1-7ec5b0a3",
      "packetId": "iot-t05b-3ad917",
      "archiveFile": "R-iot-t05a-9d37f1-7ec5b0a3.finalized.json"
    },
    {
      "taskId": "iot-t05b-3ad917",
      "reportId": "R-iot-t05b-3ad917-e0d55367",
      "packetId": "iot-t06a-7f42c9",
      "archiveFile": "R-iot-t05b-3ad917-e0d55367.finalized.json"
    },
    {
      "taskId": "iot-t06a-7f42c9",
      "reportId": "R-iot-t06a-7f42c9-a5a7723c",
      "packetId": "iot-t06b-3f9a72",
      "archiveFile": "R-iot-t06a-7f42c9-a5a7723c.finalized.json"
    },
    {
      "taskId": "iot-t06b-3f9a72",
      "reportId": "R-iot-t06b-3f9a72-e028850f",
      "packetId": "iot-t06c-8a51d9",
      "archiveFile": "R-iot-t06b-3f9a72-e028850f.finalized.json"
    }
  ],
  "projectMemory": {
    "source": ".ai-team/PROJECT_MEMORY.md",
    "excerpt": "# PROJECT_MEMORY\n\nBộ nhớ dài hạn của dự án: kiến trúc, quy tắc, stack công nghệ và các mốc quan trọng.\n\n<!-- AI_TEAM_PROGRESS_START -->\n## TIẾN ĐỘ & CÁC MỐC ĐÃ NGHIỆM THU (TỰ ĐỘNG CẬP NHẬT)\n- **Cập nhật lần cuối:** 2026-11-16T21:34:09.539Z\n- **Giai đoạn hiện tại:** READY (GPT đã nhận báo cáo — yêu cầu xử lý tiếp (GPT_RECEIVED))\n- **Số nhiệm vụ đã nghiệm thu (CONFIRMED):** 11\n- **Model & Session Gemini hiện hành:** `gemini-4-hydrogen-xhigh` · `a86e311f-2e6a-4440-afe1-0b0f3a98b440`\n- **Nhiệm vụ tiếp theo / đang chờ:** Thực hiện nhiệm vụ tiếp theo từ GPT: FIX iot-t06c-8a51d9 — T06C — FIX nguy cơ stale/dangling pointer trong copy/move của node_sec::CommandGuard. Chỉ thực hiện microtask này.\n\nPRECHECK: Đọc source CommandGuard Node B, xác minh config_.expec\n\n### Danh sách nhiệm vụ đã hoàn thành & nghiệm thu:\n- **`iot-t01a-7c42e9`** (gemini-4-hydrogen-xhigh · Report `R-iot-t01a-7c42e9-2e73c710`): T01B — Khởi tạo PlatformIO baseline cho Node B. Chỉ làm microtask này, không tự chuyển sang task tiếp theo.\n\nCONTEXT: T01A đã báo cáo build PASS hai cấu hình sim/real của firmware/node-environment. Ki | Kết quả: **Mục tiêu T01A:** Tạo `.gitignore`, khởi tạo project PlatformIO baseline cho ESP32 Node A (`firmware/node-environment`) với Arduino framework, board `esp32dev`, hai môi trường `sim` (dự kiến `DHT22`/`LDR`) và `real` (dự kiến `DHT11`/`BH1750`), dùng `PLATFORMIO_CORE_DIR=E:\\IoT\\.pio-home`, chỉ viết b | Files: 1. **[.gitignore](file:///E:/IoT/.gitignore)** *(tạo mới)*, - Mục đích: Loại trừ `.pio/`, `.pio-home/`, `.pioenvs/`, `.piolibdeps/`, `build/`, file nhị phân/object (`*.bin`, `*.elf`, `*.hex`, `*.map`, `*.o`, `*.a`, `*.d`, ...), file bí mật (`.env*` trừ `.env.example`, `**/secrets.h`, `secrets.json`, `credentials.*`), private keys/keystore (`*.key`, `*.pem`, `*.p12`, `*.pfx`, `*.der`, `*.csr`, `*private_key*`, `*privkey*`, `certs/private/`) và file tạm hệ điều hành., - Ghi chú: Chưa ignore `*.crt` chung để không vô tình chặn public CA cert (`ca.crt`) nếu cần sau này; private keys/PEM/keystores đã được chặn đầy đủ. Không đụng tới `.ai-team/` hay `AGENTS.md`., 2. **[platformio.ini](file:///E:/IoT/firmware/node-environment/platformio.ini)** *(tạo mới)*, - Mục đích: Khai báo cấu hình chung `[env]` (`platform = espressif32`, `board = esp32dev`, `framework = arduino`, `monitor_speed = 115200`, `-Wall -Wextra`) và tách rõ hai môi trường `[env:sim]` (`-D NODE_ENV_SIM=1`) và `[env:real]` (`-D NODE_ENV_REAL=1`).\n- **`iot-t01b-2d69a8`** (gemini-4-hydrogen-xhigh · Report `R-iot-t01b-2d69a8-e9881909`): T02A — Soạn hợp đồng MQTT v1 cho hai ESP32 độc lập. Chỉ làm tài liệu và JSON examples, không code firmware.\n\nĐọc README.md, docs/PLAN_PHAN_CUNG_FIRMWARE.md và BT02 trước. Kiến trúc đã chốt: Node A/B l | Kết quả: **Mục tiêu T01B:** Khởi tạo project PlatformIO baseline riêng cho ESP32 Node B (`firmware/node-security`) với Arduino framework, board `esp32dev`, `platform = espressif32@8.0.0`, hai môi trường `sim` và `real`, Node ID `node-b`, baseline Serial boot banner + heartbeat không blocking bằng `millis()`, | Files: 1. **[platformio.ini](file:///E:/IoT/firmware/node-security/platformio.ini)** *(tạo mới, 343 bytes)*, - Khai báo `[env]` dùng `platform = espressif32@8.0.0` (đã đối chiếu khớp `platform.json` trong `.pio-home`), `board = esp32dev`, `framework = arduino`, `monitor_speed = 115200`, `build_flags = -Wall -Wextra`., - Khai báo `[env:sim]` (`-D NODE_ENV_SIM=1`) và `[env:real]` (`-D NODE_ENV_REAL=1`)., 2. **[node_profile.h](file:///E:/IoT/firmware/node-security/include/node_profile.h)** *(tạo mới, 1225 bytes)*, - Định nghĩa compile-time constants: `kNodeId = \"node-b\"`, `kNodeRole = \"security\"`, `kSerialBaudRate = 115200UL`, `kHeartbeatIntervalMs = 5000UL`.\n- **`iot-t02a-ec47b1`** (gemini-4-hydrogen-xhigh · Report `R-iot-t02a-ec47b1-682a2eed`): T02B — Soạn tài liệu bàn giao kỹ thuật giữa Firmware, Backend và Android. Chỉ làm microtask này.\n\nĐọc đầy đủ contracts/mqtt-v1.md và 20 JSON examples hiện có, đối chiếu README, plan và BT02. Tạo duy n",
    "truncated": true
  },
  "verifiedEvidence": {
    "observed": [],
    "limits": "Không có log độc lập trong checkpoint thì tests/build vẫn NOT_VERIFIED; không suy ra từ chữ PASS của report."
  },
  "remainingWork": "Đối soát source/Git và acceptance của task trên. Chỉ làm phần chưa được xác minh; không lặp commit hoặc lệnh không đảo ngược.",
  "evidencePolicy": "Các đường dẫn artifact không chứng minh tests đã chạy. Chỉ OBSERVED khi có log/exit evidence; report/model claims giữ NOT_VERIFIED/DEVELOPER_CLAIMED.",
  "forbidden": [
    "Không thực hiện lại completed task; processed task gián đoạn chỉ làm phần chưa xong",
    "Không sửa ngoài allowedPaths",
    "Không gửi report vào GPT từ CLI",
    "Không push/merge/reset/stash hoặc xóa session",
    "Không sửa state.json hoặc database CLI"
  ]
}
```
