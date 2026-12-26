# Liquid · Android

Ứng dụng nghe nhạc Android bằng Kotlin, Jetpack Compose và Media3. Phiên bản thử nghiệm 0.1.0 phát các tệp âm thanh do bạn chọn trên thiết bị.

## Cài bản thử nghiệm

Mở [Android APK](https://github.com/stress-test/music_liquid/actions/workflows/android.yml), chọn lần build thành công mới nhất rồi tải **Luma-Android** trong phần Artifacts. Giải nén và mở app-debug.apk trên Android 8 trở lên. Bản debug của các lần chạy độc lập có thể dùng chữ ký khác nhau.

Chạm **Thêm nhạc**, chọn một hoặc nhiều tệp, rồi mở thanh phát nhỏ để xem ảnh bìa và điều khiển. Tìm kiếm lọc theo tên bài hát hoặc nghệ sĩ trong thư viện cục bộ.

## Hiệu ứng kính

Trên Android 13 trở lên, shader AGSL lấy mẫu nền màu theo vị trí từng nút, bẻ cong nền gần viền và tách nhẹ các kênh màu. Màu nền chuyển theo bìa nhạc. Các máy cũ dùng lớp chuyển sắc bán trong suốt. Hiệu ứng chỉ áp dụng cho nền của Liquid.

## Phát triển

Dùng JDK 17, Android SDK 35 và Gradle 8.9. Chạy `gradle assembleDebug` từ thư mục gốc. APK xuất hiện trong `app/build/outputs/apk/debug/`.

| Phạm vi | Tệp chính | Kiểm tra trên thiết bị |
| --- | --- | --- |
| Điều phối và kết xuất | MainActivity.kt | Viền kính ở chế độ dọc và ngang, chuyển màn hình, nút quay lại |
| AI 1 · Thư viện | Home.kt | Thư viện trống, nhập nhiều bài, tên dài, tìm kiếm |
| AI 2 · Trình phát | Player.kt | Tua, chuyển bìa, bài không có ảnh, thu nhỏ |
| AI 3 · Âm thanh | Engine.kt | Phát khi khóa màn hình, rút tai nghe, trộn, lặp, mở lại ứng dụng |

[Aeri / ytm-rs](https://github.com/grapedjuice/ytm-rs) là dự án desktop tham khảo cho cách tổ chức hàng đợi và trình phát. Bản Android này viết mới, chưa tích hợp YouTube Music, lời bài hát đồng bộ hoặc cửa sổ nổi ngoài ứng dụng.
