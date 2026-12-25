# altvOS Lite (Sony)

Bản rút gọn cho Sony KD-55X8500G (Android 10, armeabi-v7a), fork từ
[glukhsergey/altvOS](https://github.com/glukhsergey/altvOS) @2edf5fa,
giữ nguyên giấy phép GPL-3.0 và attribution upstream.

Giữ: dock, lưới app, sắp xếp/ẩn app, focus remote, Control Center đầy đủ
(Wi-Fi, Bluetooth, DND, âm thanh, hẹn giờ, HDMI), hình nền ảnh local tĩnh
+ làm tối, đồng hồ, giao diện tiếng Việt, chữ lớn hơn.

Cắt: liquid glass/blur realtime (panel mờ phẳng), Wallhaven + xoay nền mạng,
tự update, Accessibility menu nguồn, Top Shelf/Watch Next, onboarding +
ảnh nhúng lớn, avatar danh bạ. Quyền INTERNET / cài APK / danh bạ /
TV listings đã bỏ; quyền phục vụ Control Center được giữ.

Đồng hồ hiển thị ngày dương và âm lịch Việt Nam UTC+7, tính hoàn toàn offline.
Screensaver tối ảnh local sau 10 phút không thao tác (có thể chọn 5/10/15/30
phút hoặc tắt), đổi ảnh mỗi 4 phút và dịch nhẹ đồng hồ/ngày mỗi phút.

Build: GitHub Actions workflow `android.yml`, debug; lấy bản armeabi-v7a cho Sony.
Cài song song launcher hiện tại; không gỡ/disable launcher gốc của Sony.
