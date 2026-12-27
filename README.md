# Liquid · 0.8.0-test

Ứng dụng Android dùng Kotlin, Jetpack Compose và Media3. Tìm kiếm, hàng đợi, thanh phát nhỏ và màn hình phát đều nằm trong Liquid. Bản này đã bỏ WebView.

## Nghe thử

Tải artifact **Luma-Android** tại [Android APK](https://github.com/stress-test/music_liquid/actions/workflows/android.yml), giải nén và cài app-debug.apk trên Android 8 trở lên. Gói thử nghiệm `vn.liquid.music.sessionpreview` cài song song với Liquid 0.7 và có thư viện riêng. Khóa ký debug có thể thay đổi giữa các lần build.

1. Chọn **Nhạc Việt mới** trên Trang chủ hoặc **Tìm kiếm → Việt mới**. Liquid gộp bốn truy vấn Audius, lọc bài công khai được phép phát, loại kết quả trùng và sắp theo ngày phát hành. Danh sách dựa trên tiêu đề và thẻ do người đăng cung cấp, có thể có bản phối hoặc thiếu bài mới. Nhập từ khóa để tìm theo ngày hoặc chuyển sang **Audius** để tìm rộng hơn.
2. Chạm vào một bài để phát. Nút hàng đợi ở góc trên bên phải mở danh sách. Kéo xuống để thu nhỏ, chạm thanh phát để quay lại.
3. **BXH VN** dùng dữ liệu Top 100 Apple Music tại Việt Nam, sắp xếp theo ngày phát hành và giữ số hạng gốc. Chọn **Tìm trên Audius** để tự chọn bản thu. Nếu thư viện có đúng một tệp trùng cả tên bài và nghệ sĩ, nút **Phát từ máy** mở tệp đó. Không phát âm thanh từ Apple Music.
4. Vuốt hàng chọn nguồn để xem thêm. Dùng **Archive** để thử các bản thu gắn CC0 hoặc **Trên máy** để nghe tệp đã chọn qua nút **+**.

| Nguồn | Điều kiện |
| --- | --- |
| [Audius](https://docs.audius.co/api/) | Chỉ hiện kết quả công khai khi API báo có quyền phát. Có thể bị giới hạn theo mạng, lượt gọi và quyền của bản thu. |
| [SoundCloud](https://developers.soundcloud.com/docs/api/guide.html) | Tích hợp thử nghiệm qua API chính thức, chỉ dành cho ứng dụng có quyền. Nhập access token OAuth còn hiệu lực vào trường trong app. Không nhập mật khẩu, Client Secret hay refresh token. Không gửi mã qua chat hoặc commit vào kho. |
| Internet Archive | Danh mục Chopin ban đầu dùng [metadata Musopen](https://archive.org/metadata/musopen-chopin). APK chỉ chứa danh mục, cần mạng để nghe. |
| Trên máy | Android cấp quyền cho các tệp được chọn qua trình chọn tài liệu. |

SoundCloud chỉ giữ mã truy cập trong bộ nhớ tiến trình. Chọn **Xóa mã** để xóa phiên cục bộ và dừng hàng đợi của nguồn này. Hết hạn cần cấp mã mới. Bản thử chưa có máy chủ OAuth để đăng nhập và tự làm mới. Không đưa bí mật ứng dụng vào APK. Trình phát chỉ nhận bài công khai có quyền phát đầy đủ và dùng AAC HLS. Liên kết ghi nguồn là tùy chọn.

## Điều khiển YouTube Music trên Android

Bản 0.8 thêm nút **YT Music** ở Trang chủ và trong Tìm kiếm. Liquid không khởi chạy YouTube Music, mở trình duyệt, nhúng trang web hay lấy luồng âm thanh của dịch vụ. YouTube Music chính thức phải được cài, đăng nhập và có quyền phát phù hợp trên máy. Spotify chưa có trong bản này.

1. Chọn **YT Music**. Liquid thử kết nối tới dịch vụ duyệt nhạc công khai của ứng dụng. Nếu được phép, kết quả tìm kiếm xuất hiện trong mục **Kết quả từ YouTube Music**.
2. Nếu không kết nối được, tùy chọn **Mở quyền trong Cài đặt** dẫn đến trang cấp quyền của Android. Android yêu cầu quyền truy cập thông báo để liệt kê phiên phát. Đây là quyền rộng. Liquid không xử lý nội dung thông báo, không lưu thông tin phiên và chỉ kết nối với gói `com.google.android.apps.youtube.music`. Bạn có thể thu hồi quyền trong Cài đặt Android.
3. Nếu thiết bị chưa có phiên, cần khởi tạo phiên bằng cách phát một bài trong YouTube Music trước khi điều khiển từ Liquid. Việc phát khi ứng dụng ở nền tùy theo dịch vụ, nội dung và tài khoản. Liquid không thể tự cấp quyền này.
4. Nhập tên bài hoặc nghệ sĩ và nhấn **Tìm và phát trên YouTube Music**, chọn từ hàng đợi hoặc dán liên kết bài hát. Gợi ý từ Top 100 Việt Nam của Apple Music được ghi nguồn riêng, xếp theo ngày phát hành. Chạm một gợi ý sẽ gửi yêu cầu cho YouTube Music. Không có chuyển nguồn âm thanh tự động.
5. Thanh điều khiển hiện thông tin thật do phiên trả về. Chạm tên bài để mở điều khiển lớn và tua nếu được phép. Khi rời màn hình YT Music, Liquid hủy đăng ký theo dõi phiên. Âm thanh vẫn do ứng dụng chính thức quản lý.

Một số phiên chặn tìm kiếm hoặc bỏ qua lệnh dù báo hỗ trợ. Sau 10 giây chưa nhận xác nhận phù hợp, Liquid báo chưa xác nhận hoặc đang phát bài khác. Các nút chuyển bài, điều khiển hàng đợi và phát theo liên kết phụ thuộc khả năng do phiên cung cấp. Chỉ có tên trong danh sách gợi ý không đảm bảo phát được.

## Mã nguồn và kiểm tra

Dùng JDK 17, Android SDK 35 và Gradle 8.9. Chạy `gradle testDebugUnitTest assembleDebug assembleDebugAndroidTest`. Tệp cài đặt nằm ở `app/build/outputs/apk/debug/app-debug.apk`.

- **Home.kt và Online.kt** quản lý chọn nguồn, trạng thái tải, danh sách kết quả và mini player.
- **Providers.kt và NativeArt.kt** lọc quyền phát, tải ảnh và phân giải nguồn được phép. Các đề xuất Audius và Archive được lưu tạm trong bộ nhớ tối đa 90 giây.
- **Engine.kt và Player.kt** đồng bộ hàng đợi, tua, phát nền và chuyển bài với Media3.
- **Discovery.kt**, **VietnamShelf.kt** và **VnCharts.kt** xử lý ngày phát hành theo giờ Việt Nam, tìm kiếm và tra cứu bảng xếp hạng.
- **MainActivity.kt** và **LiveGlass.kt** lấy màu ảnh bìa và tạo phản chiếu theo điểm chạm. Android 13 trở lên dùng AGSL để khúc xạ nội dung cuộn bên dưới thanh điều hướng và trình phát nhỏ. Android 12 dùng lớp mờ, máy cũ hơn dùng nền bán trong suốt.

Thiết kế Android được viết riêng sau khi đối chiếu [Aeri / ytm-rs](https://github.com/grapedjuice/ytm-rs), nhất là cách trình bày kết quả trong `src/ui/pages.rs`, cách thay hàng đợi trong `src/ui/queue.rs` và cách giữ trạng thái phát trong `src/ui/playback.rs`. Không đóng gói mã chạy desktop của Aeri.

- **YtRemote.kt**, **RemoteLogic.kt** và **RemotePanel.kt** xử lý quyền, điều khiển phiên, xác nhận yêu cầu và hiển thị kết quả. `TransportTest.kt` chạy với một MediaSession cục bộ không phát nhạc trong gói kiểm thử riêng, không kiểm chứng hành vi của YouTube Music thật.

Có thể chạy [kiểm tra trên máy ảo Android 14](https://github.com/stress-test/music_liquid/actions/workflows/native-check.yml) với ID lần build APK. Dùng tệp WAV im lặng để thử luồng điều khiển. Cần kiểm tra riêng quyền phát của dịch vụ và hiệu năng trên thiết bị thật.
