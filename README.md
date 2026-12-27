# Liquid · 0.9.0-test

Ứng dụng Android dùng Kotlin, Jetpack Compose và Media3. Tìm kiếm, hàng đợi, thanh phát nhỏ và màn hình phát đều nằm trong Liquid. Bản này đã bỏ WebView.

## Nghe thử

Tải artifact **Luma-Android** tại [Android APK](https://github.com/stress-test/music_liquid/actions/workflows/android.yml), giải nén và cài app-debug.apk trên Android 8 trở lên. Gói thử nghiệm `vn.liquid.music.prismpreview` cài song song với Liquid 0.8 và có thư viện riêng. Khóa ký debug có thể thay đổi giữa các lần build.

1. Chọn **Nhạc Việt mới** trên Trang chủ hoặc **Tìm kiếm → Việt mới**. Liquid gộp bốn truy vấn Audius và kết quả Vpop từ HearThis, lọc bài công khai được phép phát, loại kết quả trùng và sắp theo ngày phát hành. Danh sách dựa trên tiêu đề và thẻ do người đăng cung cấp, có thể có bản phối hoặc thiếu bài mới. Nhập từ khóa để tìm theo ngày hoặc chuyển sang **Audius** để tìm rộng hơn.
2. Chạm vào một bài để phát. Nút hàng đợi ở góc trên bên phải mở danh sách. Kéo xuống để thu nhỏ, chạm thanh phát để quay lại. Nếu máy chủ từ chối phát, chọn **Thử lại** để yêu cầu địa chỉ mới hoặc **Tìm bản thu khác** để tìm lại theo tên bài, bỏ qua bản đã lỗi.
3. **BXH VN** dùng dữ liệu Top 100 Apple Music tại Việt Nam, sắp xếp theo ngày phát hành và giữ số hạng gốc. Chọn **Tìm bản phát** để tự chọn bản thu. Nếu thư viện có đúng một tệp trùng cả tên bài và nghệ sĩ, nút **Phát từ máy** mở tệp đó. Không phát âm thanh từ Apple Music.
4. Chọn **Tìm kiếm → Tất cả** rồi nhập tên bài hoặc nghệ sĩ. Liquid tìm đồng thời trên Audius, HearThis và Open.audio. Các bản khác nhau được ghi nguồn riêng. Nếu một dịch vụ gặp lỗi, các nguồn còn lại vẫn trả kết quả.
5. Chạm tên nguồn để mở bảng lựa chọn. **Radio VN** phát đài trực tiếp, không hỗ trợ tua hay chọn bài riêng lẻ. Dùng **Archive** để thử các bản thu gắn CC0 hoặc **Trên máy** để nghe tệp đã chọn qua nút **+**.

| Nguồn | Điều kiện |
| --- | --- |
| [HearThis](https://hearthis.at/api/) | Tra cứu bản thu công khai, loại bản giới hạn người hâm mộ và luồng trực tiếp. Địa chỉ phát tạm chỉ giữ trong bộ nhớ. |
| [Open.audio](https://open.audio/api/v2/tracks/) | Dùng API Funkwhale để tìm bài thuộc nhóm nhạc, có tệp và được phép phát. |
| [Radio Browser](https://api.radio-browser.info/) | Danh mục đài Việt Nam. Lọc đài còn hoạt động và sử dụng HTTPS trên các máy chủ đã chọn. Có hỗ trợ HLS. |
| [Audius](https://docs.audius.co/api/) | Chỉ hiện kết quả công khai khi API báo có quyền phát. Có thể bị giới hạn theo mạng, lượt gọi và quyền của bản thu. |
| [SoundCloud](https://developers.soundcloud.com/docs/api/guide.html) | Tích hợp thử nghiệm qua API chính thức, chỉ dành cho ứng dụng có quyền. Nhập access token OAuth còn hiệu lực vào trường trong app. Không nhập mật khẩu, Client Secret hay refresh token. Không gửi mã qua chat hoặc commit vào kho. |
| Internet Archive | Danh mục Chopin ban đầu dùng [metadata Musopen](https://archive.org/metadata/musopen-chopin). APK chỉ chứa danh mục, cần mạng để nghe. |
| Trên máy | Android cấp quyền cho các tệp được chọn qua trình chọn tài liệu. |

SoundCloud chỉ giữ mã truy cập trong bộ nhớ tiến trình. Chọn **Xóa mã** để xóa phiên cục bộ và dừng hàng đợi của nguồn này. Hết hạn cần cấp mã mới. Bản thử chưa có máy chủ OAuth để đăng nhập và tự làm mới. Không đưa bí mật ứng dụng vào APK. Trình phát chỉ nhận bài công khai có quyền phát đầy đủ và dùng AAC HLS. Liên kết ghi nguồn là tùy chọn.

## Điều khiển YouTube Music và Spotify

Đây là hai bộ điều khiển phiên Android. Âm thanh do ứng dụng chính thức phát. Liquid không nhúng web, không tự mở ứng dụng khác và không lấy luồng âm thanh của hai dịch vụ này.

1. Chọn **YT Music** hoặc **Spotify** trong bảng nguồn. Cần cài ứng dụng chính thức, đăng nhập và có quyền phát phù hợp. Liquid thử kết nối dịch vụ duyệt nhạc mà ứng dụng công bố.
2. Nếu không kết nối được, **Mở quyền trong Cài đặt** dẫn đến trang cấp quyền của Android. Quyền truy cập thông báo cho phép xem phiên phát và có phạm vi rộng. Liquid không xử lý nội dung thông báo và chỉ điều khiển phiên của gói đã chọn, `com.google.android.apps.youtube.music` hoặc `com.spotify.music`. Có thể thu hồi quyền trong Cài đặt.
3. Một số máy yêu cầu khởi tạo phiên trước bằng cách phát một bài trong ứng dụng gốc. Chế độ nền và các lệnh có thể dùng phụ thuộc tài khoản, phiên và dịch vụ. Không cần quyền này để nghe trực tiếp từ các nguồn của Liquid.
4. Nhập tên, chọn hàng đợi hoặc dán liên kết bài của đúng dịch vụ. Liquid chỉ gửi lệnh mà phiên công bố. Nếu phiên yêu cầu chuẩn bị trước, Liquid chỉ tiếp tục phát khi nhận được thông tin đúng bản thu. Nếu không xác nhận sau 10 giây, Liquid sẽ báo tình trạng. Chọn **Tìm bản phát trong Liquid** để chuyển từ khóa sang các nguồn khác và tự chọn bản thu nếu có.
5. Gợi ý Top 100 VN đến từ Apple Music, không phải kết quả thư viện của hai dịch vụ trên. Không tự chuyển nguồn âm thanh. Khi rời bảng điều khiển, Liquid ngừng theo dõi phiên.

## Mã nguồn và kiểm tra

Dùng JDK 17, Android SDK 35 và Gradle 8.9. Chạy `gradle testDebugUnitTest assembleDebug assembleDebugAndroidTest`. Tệp cài đặt nằm ở `app/build/outputs/apk/debug/app-debug.apk`.

- **Home.kt và Online.kt** quản lý chọn nguồn, trạng thái tải, danh sách kết quả và mini player.
- **MoreSources.kt, Providers.kt và NativeArt.kt** lọc quyền phát, tải ảnh và phân giải nguồn được phép. Các đề xuất Audius và Archive được lưu tạm trong bộ nhớ tối đa 90 giây.
- **Engine.kt và Player.kt** đồng bộ hàng đợi, tua, phát nền và chuyển bài với Media3.
- **Discovery.kt**, **VietnamShelf.kt** và **VnCharts.kt** xử lý ngày phát hành theo giờ Việt Nam, tìm kiếm và tra cứu bảng xếp hạng.
- **MainActivity.kt** và **LiveGlass.kt** lấy màu ảnh bìa và tạo phản chiếu theo điểm chạm. Android 13 trở lên dùng AGSL để khúc xạ nội dung cuộn bên dưới thanh điều hướng, thẻ ảnh bìa và trình phát nhỏ. Android 12 dùng lớp mờ, máy cũ hơn dùng nền bán trong suốt.

Thiết kế Android được viết riêng sau khi đối chiếu [Aeri / ytm-rs](https://github.com/grapedjuice/ytm-rs), nhất là cách trình bày kết quả trong `src/ui/pages.rs`, cách thay hàng đợi trong `src/ui/queue.rs` và cách giữ trạng thái phát trong `src/ui/playback.rs`. Không đóng gói mã chạy desktop của Aeri.

- **YtRemote.kt**, **RemoteLogic.kt** và **RemotePanel.kt** xử lý quyền, điều khiển phiên, xác nhận yêu cầu và hiển thị kết quả. `TransportTest.kt` chạy với một MediaSession cục bộ không phát nhạc trong gói kiểm thử riêng, không kiểm chứng phiên tài khoản thật của YouTube Music hay Spotify.

Có thể chạy [kiểm tra trên máy ảo Android 14](https://github.com/stress-test/music_liquid/actions/workflows/native-check.yml) với ID lần build APK. Bài kiểm thử AudioPipelineTest tạo tín hiệu 440 Hz tại chỗ, cấp dữ liệu qua bộ phân giải của Liquid, đo mẫu PCM ở đầu ra ExoPlayer và kiểm tra đồng hồ phát. Máy ảo còn kiểm tra việc nhập tệp WAV, danh mục trực tuyến và hàng đợi, không phát bài nhạc từ mạng. Cần kiểm tra riêng quyền phát của dịch vụ và hiệu năng trên thiết bị thật.
