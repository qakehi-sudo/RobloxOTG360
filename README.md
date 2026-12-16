# Roblox OTG 360° Mouse (Android - Kotlin)

Ứng dụng hỗ trợ **đè chuột phải để xoay camera 360° liên tục** trên Roblox Android khi dùng chuột OTG, khắc phục lỗi con trỏ chuột bị kẹt ở mép màn hình.

## Cơ chế hoạt động
1. Khi bạn đè **chuột phải (`BUTTON_SECONDARY`)**, lớp phủ gọi `requestPointerCapture()` (Android 8.0+) để khóa con trỏ và đọc trực tiếp độ lệch tương đối (`dx, dy`).
2. Ứng dụng chuyển đổi `dx, dy` thành thao tác vuốt cảm ứng ảo ở nửa phải màn hình (vùng xoay camera của Roblox).
3. Khi điểm chạm ảo tiến sát mép màn hình, app tự động nhả và đặt lại tâm chạm ảo trong tích tắc mà không làm ngắt việc đè chuột phải của bạn — giúp xoay 360° vô hạn.
4. Hỗ trợ 2 chế độ bơm cảm ứng:
   - **Shizuku (Khuyên dùng):** Không cần Root, độ trễ ~0ms qua `IInputManager.injectInputEvent`.
   - **AccessibilityService (Dự phòng):** Dùng `dispatchGesture` khi máy chưa bật Shizuku.

## Cách build thành file APK
1. Giải nén thư mục `RobloxOTG360App`.
2. Mở **Android Studio** -> chọn **Open** -> chọn thư mục `RobloxOTG360App`.
3. Chờ Gradle đồng bộ (Sync) xong.
4. Chọn **Build > Build Bundle(s) / APK(s) > Build APK(s)** để xuất file `.apk` cài lên điện thoại.

## Cách sử dụng khi chơi Roblox
1. Cấp quyền **Hiển thị trên ứng dụng khác (Overlay)**.
2. Mở app **Shizuku** (bật qua Gỡ lỗi không dây / Wireless Debugging) và cấp quyền cho `Roblox OTG 360°`.
3. Chỉnh **Độ nhạy xoay** phù hợp -> bấm **BẬT NÚT NỔI OTG 360°**.
4. Vào Roblox, bấm vào nút nổi `OTG 360: TẮT` để chuyển thành `BẬT`, sau đó **đè chuột phải và rê chuột** để xoay 360°.

## Cách build tự động thành file APK bằng GitHub (Không cần máy tính / AndroidIDE)
1. Giải nén `RobloxOTG360App.zip` (chú ý giữ nguyên thư mục ẩn `.github/workflows/build-apk.yml`).
2. Tạo một Repository mới trên [GitHub](https://github.com/new) (chọn Public hoặc Private).
3. Tải toàn bộ các file & thư mục bên trong `RobloxOTG360App` lên Repository đó (hoặc push bằng Git).
4. Vào tab **Actions** trên GitHub -> chọn workflow **Build Android APK** (nếu chưa tự chạy thì bấm **Run workflow**).
5. Đợi khoảng 2–3 phút cho đến khi hiện dấu tích xanh, kéo xuống mục **Artifacts** và bấm tải **RobloxOTG360-APK** để lấy file `app-debug.apk` cài vào điện thoại.
