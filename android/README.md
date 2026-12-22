# SmartHome Android Client (`vn.edu.hust.smarthome`)

Ứng dụng Android (Kotlin + Jetpack Compose + Material 3) kết nối tới SmartHome Backend (`https://api.taika.id.vn`).

## Cấu hình Firebase Cloud Messaging (FCM — Thông báo đẩy khi đóng ứng dụng)

1. Nhận file `google-services.json` thật của dự án từ nhóm (qua kênh nội bộ, **không commit lên Git** — đã được chặn trong `.gitignore` và `android/.gitignore`).
2. Đặt file vào đúng đường dẫn:
   ```text
   android/app/google-services.json
   ```
   Tham khảo cấu trúc mẫu tại [`app/google-services.json.example`](app/google-services.json.example) (`package_name` bắt buộc là `vn.edu.hust.smarthome`).
3. **Fallback khi chưa có file key:** `app/build.gradle.kts` chỉ áp dụng plugin `com.google.gms.google-services` khi `app/google-services.json` tồn tại. Nếu không có file này, project vẫn build APK và chạy pass toàn bộ unit test bình thường (chỉ tắt nhận push nền FCM).

## Lệnh build & kiểm thử nhanh

```powershell
cd android
.\gradlew.bat testDebugUnitTest --no-daemon   # Chạy toàn bộ unit test (54 test)
.\gradlew.bat assembleDebug --no-daemon       # Build app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat installDebug --no-daemon        # Cài thẳng lên máy Android thật qua USB
```
