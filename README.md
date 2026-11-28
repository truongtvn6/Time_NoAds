# Time NoAds

Ứng dụng chụp ảnh đóng dấu thời gian và vị trí thực tế dành cho Android (tương tự TimeMark) — **không quảng cáo, không theo dõi, không cần Firebase/server hay API key**.

## Tính năng chính

- **Xem trước trực tiếp (Live Preview):** Lớp phủ watermark dùng chung một hàm vẽ `Canvas` cho cả màn hình ngắm và ảnh xuất ra, đảm bảo ảnh lưu khớp với những gì nhìn thấy.
- **Thông tin đóng dấu rõ nét:**
  - Giờ định dạng 24h (`HH:mm`), ngày (`dd/MM/yyyy`) và thứ bằng tiếng Việt.
  - Địa chỉ tự động tối đa 2 dòng (qua `android.location.Geocoder` tích hợp sẵn của hệ thống).
  - Tọa độ GPS 5 chữ số thập phân (qua `LocationManager` kết hợp `GPS_PROVIDER` và `NETWORK_PROVIDER`).
  - Chữ trắng kèm đổ bóng và vạch nhấn `#FFC107`, dễ đọc trên cả nền sáng lẫn tối.
- **Điều khiển nhanh & ghi nhớ trạng thái:**
  - Chip bật/tắt nhanh **Địa chỉ** và **Tọa độ**.
  - Đổi camera **Trước / Sau** (tự động lật ảnh selfie nhưng giữ chữ watermark không bị ngược), **Flash** (`Tắt` · `Bật` · `Tự động`), chạm lấy nét và thu phóng 2 ngón (pinch-to-zoom).
  - Tự động lưu nhớ lựa chọn `Địa chỉ`, `Tọa độ`, camera `Trước/Sau` và thumbnail ảnh chụp gần nhất khi mở lại ứng dụng.
- **Lưu trữ chuẩn hệ thống & Hoạt động offline:**
  - Lưu ảnh JPEG (chất lượng 95) trực tiếp vào `Pictures/TimeNoAds` qua `MediaStore` và mở xem lại bằng ứng dụng Thư viện (Gallery) mặc định của máy.
  - Khi không có mạng hoặc bật chế độ máy bay, ứng dụng vẫn chụp và đóng dấu ngày giờ + tọa độ GPS bình thường.

## Công nghệ & Cấu trúc mã nguồn

Dự án được viết thuần Native Android theo hướng tối giản (không Clean Architecture nhiều tầng, không DI, không thư viện bên thứ ba ngoài Jetpack cơ bản):

- **Ngôn ngữ & UI:** Kotlin, Jetpack Compose (`Material 3`), `Android Canvas`
- **Camera:** AndroidX CameraX `1.4.2` (`camera-camera2`, `camera-lifecycle`, `camera-view`)
- **SDK:** `minSdk 26` (Android 8.0+), `compileSdk 37`, `targetSdk 37`

Toàn bộ mã nguồn nằm gói gọn trong 5 file tại `app/src/main/java/com/timenoads/app/`:

| File | Vai trò |
|---|---|
| `Contracts.kt` | Model dữ liệu dùng chung (`LocationInfo`, `WatermarkData`) |
| `Location.kt` | `rememberLocation()` lắng nghe GPS/Network và giải mã địa chỉ `Geocoder` |
| `Watermark.kt` | `drawWatermark()` vẽ nhãn thời gian & vị trí co giãn theo kích thước khung hình |
| `Capture.kt` | `captureAndSave()` xử lý cắt khung, xoay/lật ảnh, vẽ watermark và ghi `MediaStore` |
| `MainActivity.kt` | Giao diện chụp ảnh, quản lý quyền, điều khiển CameraX và `SharedPreferences` |

## Hướng dẫn Build & Cài đặt

### Yêu cầu
- **JDK 17+**
- **Android SDK** (`platforms;android-37.0`, `build-tools;36.0.0`) — khai báo đường dẫn `sdk.dir` trong file `local.properties` ở thư mục gốc dự án.

### Build APK Debug & Chạy kiểm tra Lint
```powershell
.\gradlew.bat assembleDebug lint
```
File APK đầu ra nằm tại: `app/build/outputs/apk/debug/app-debug.apk`.

### Cài đặt lên thiết bị qua ADB
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
*(Lưu ý trên các máy Oppo / Vivo / Realme: cần bật thêm mục **Cài đặt qua USB** trong Tùy chọn nhà phát triển và xác nhận hộp thoại cài đặt trên màn hình điện thoại).*

## Quyền truy cập & Quyền riêng tư

- `CAMERA`: Chụp ảnh trực tiếp trong ứng dụng.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` *(không bắt buộc)*: Lấy tọa độ GPS và địa chỉ cho nhãn đóng dấu. Nếu từ chối quyền vị trí, ứng dụng vẫn hoạt động bình thường với nhãn Ngày & Giờ.
- `WRITE_EXTERNAL_STORAGE` *(chỉ trên Android 8.0–9.0, `maxSdkVersion="28"`)*: Lưu ảnh vào thư mục `Pictures/TimeNoAds`.

Mọi dữ liệu hình ảnh và cài đặt đều chỉ lưu cục bộ trên thiết bị của người dùng.

## Giấy phép

Phân phối dưới giấy phép [MIT License](LICENSE) — Copyright (c) 2026 Tran Vo Ngoc Truong.
