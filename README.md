# Mốc Video

App Android xem video Facebook công khai, nhớ mốc thời gian, tải về chất lượng cao.
Viết bằng Java thuần, không dùng thư viện ngoài. Android 8 trở lên.

## Mở bằng Android Studio

1. Giải nén, trong Android Studio chọn **File > Open** rồi chọn thư mục `MocVideo`.
2. Chờ Gradle sync (lần đầu cần mạng để tải Gradle 8.14.3 và Android Gradle Plugin 8.13.0).
   Nếu thiếu SDK 36, bấm vào đường link cài đặt trong thông báo lỗi.
3. Cắm điện thoại đã bật *Gỡ lỗi USB*, bấm **Run**.

Nếu sync báo lỗi phiên bản Java: **Settings > Build, Execution, Deployment > Build Tools > Gradle >
Gradle JDK**, chọn JDK 17 hoặc 21.

## Đưa lên GitHub (làm một lần)

Trong Android Studio: **Git > GitHub > Share Project on GitHub**, nhớ chọn **Private**.

Hoặc tạo một kho trống trên GitHub rồi chạy:

```
git remote add origin https://github.com/TEN_CUA_BAN/MocVideo.git
git push -u origin main
```

## Cập nhật hằng ngày

```
git pull                  # lấy bản mới nhất (Android Studio: Git > Update Project)
git add -A
git commit -m "Mô tả thay đổi"
git push
```

Phát hành bản mới thì tăng `versionCode` và `versionName` trong `app/build.gradle`.

## Cập nhật trong app

App hỏi GitHub Releases bản mới nhất (kho phải **công khai**). Phát hành ngay trong Android Studio:

**Cài một lần**
1. `winget install --id GitHub.cli`, mở lại Android Studio, rồi `gh auth login`.
2. Tạo `keystore.properties` ở thư mục gốc dự án (git đã bỏ qua file này), đường dẫn viết bằng dấu `/`:

```
storeFile=D:/duong/dan/khoa.jks
storePassword=...
keyAlias=...
keyPassword=...
```

**Mỗi bản mới**
1. Commit thay đổi.
2. Gõ ở Terminal: `.\gradlew phatHanh`

Lệnh này tự tăng `versionCode`, `versionName` (2.9 -> 3.0), build APK đã ký, push code và tạo Release kèm APK.
Nếu bạn đã tự sửa số phiên bản chưa phát hành thì nó giữ nguyên số đó. Nó dừng lại nếu khóa ký khác khóa của
bản đang cài, còn thay đổi chưa commit, hoặc chưa có gì mới từ bản trước.

## Khóa ký

`signing.keystore` và `keystore.properties` là khóa đã ký file `MocVideo.apk` bạn nhận trước đó.
Nhờ vậy bản build từ Android Studio **cài đè được**, không mất mốc đã lưu.

Hai file này đã nằm trong `.gitignore` nên **không lên GitHub**. Hãy sao lưu riêng; sang máy khác
thì tự chép vào thư mục gốc của project.

## Cấu trúc

| File (trong `app/src/main/java/app/mocvideo`) | Việc làm |
|---|---|
| `MainActivity.java` | Màn Trang chủ và màn xem, trình phát, xem lại các mốc đã lưu |
| `Ui.java` | Màu sắc kiểu Kính (thẻ và nút trong mờ có viền sáng), nút bấm và nút ✕ xóa chữ cho ô nhập dùng chung |
| `GlassBackground.java` | Nền gradient xanh đêm với ba mảng sáng mờ (xanh, tím, ngọc) của giao diện Kính |
| `AccentPalette.java` | 5 màu nhấn chọn được (tím mặc định, xanh dương, xanh lá, cam đỏ, hồng), kiểm thử được bằng JUnit |
| `UpdatePolicy.java` | So phiên bản, khi nào kiểm tra lại bản mới (cách ít nhất 3 giờ), mỗi phiên bản chỉ báo thông báo một lần (kiểm thử được bằng JUnit) |
| `FbExtractor.java` | Đọc link video từ trang Facebook (**sửa ở đây khi Facebook đổi trang**) |
| `YtExtractor.java` | Thông tin video, gợi ý và tìm kiếm YouTube (không cần khóa API) |
| `ThumbLoader.java` | Tải ảnh bìa nhỏ cho danh sách video: gửi thông tin trình duyệt, thử địa chỉ dự phòng, với Facebook thì đọc og:image ở đầu trang video; giữ trong bộ nhớ |
| `PageImageCache.java` | Nhớ địa chỉ ảnh bìa đã tìm được cho từng trang video (mỗi trang chỉ hỏi một lần, lỗi mạng thì thử lại) |
| `SeriesMemory.java` | Nhớ các tập của series để chuyển tập vẫn thấy các tập sau, gộp và xếp danh sách theo số tập |
| `EpisodeTitle.java` | Đọc số tập, khoảng tập, mùa và "tập cuối" từ tiêu đề (Tập 5, Ep5, E05, P5, Part 5, Phần 5, Chương 5, Hồi 5, #5, (5), [5/30], 《Tập 1 - 30》, Mùa 2 Tập 5, S2E5, Final Episode, (End)…), bỏ qua số không phải số tập (19 GIỜ, Top 10, 2024, 4K, 1080p), lấy tên gốc của phim (kiểm thử được bằng JUnit) |
| `SeriesQueries.java` | Các câu tìm tập kế tiếp theo thứ tự thử: tên phim, vài từ khóa, "tên + tập N+1", tên không dấu; quét sâu thêm "phần N+1", "ep N+1", bỏ qua một tập, kèm mùa (kiểm thử được bằng JUnit) |
| `SeriesMatch.java` | Nhận ra hai video cùng một bộ phim theo từ khóa tên phim, không phụ thuộc số tập nằm ở đâu trong tiêu đề |
| `SkipIntro.java` | Nhớ điểm bắt đầu (hết đoạn mở đầu) của từng bộ phim, tập khác của bộ phim tự nhảy tới đó (kiểm thử được bằng JUnit) |
| `PinchZoom.java` | Nhận ra hai ngón banh ra hay chụm lại (một lần mỗi cử chỉ) để phóng to lấp đầy hoặc thu về vừa khung (kiểm thử được bằng JUnit) |
| `GestureGuide.java` | Nội dung 3 trang hướng dẫn cử chỉ, hình minh họa của từng dòng, chia cột và chuyển trang (kiểm thử được bằng JUnit) |
| `GestureGuideDialog.java` | Hộp hướng dẫn cử chỉ dạng kính cho màn hình ngang (chữ to, mũi tên hai đầu, nền mờ đậm, nhòe mạnh trên Android 12 trở lên nếu máy bật) |
| `LibraryGroups.java` | Gộp các tập cùng bộ phim trong thư viện thành nhóm (khớp chắc theo `SeriesMatch`, kết quả không phụ thuộc thứ tự), xếp tập theo số tập, tìm tập xem gần nhất (kiểm thử được bằng JUnit) |
| `LibraryFilter.java` | Phân loại video trong thư viện: đã xem xong (từ 95% thời lượng) hay chưa (kiểm thử được bằng JUnit) |
| `Downloader.java` | Tải, ghép hình và tiếng, lưu vào `Movies/MocVideo` |
| `Http.java` | Tải trang và tải file theo đoạn |
| `Store.java` | Cơ sở dữ liệu SQLite |
| `WebTab.java` | Tab Web: trình duyệt chặn quảng cáo, màn hình khóa |
| `AdBlocker.java` | Tra danh sách tên miền quảng cáo, CSS ẩn khung quảng cáo |
| `WebHistory.java` | Lịch sử duyệt web của tab Web (tối đa 500 trang, tìm theo tên/địa chỉ) |
| `TapGesture.java` | Nhận ra chạm giữa, bấm đúp hai bên để tua và chạm tiếp để tua thêm (kiểm thử được bằng JUnit) |
| `AutoNextSwitch.java` | Công tắc "Tự phát" kiểu YouTube vẽ bằng code (thanh bo tròn, nút tròn có mũi tên ▶ trượt giữa hai đầu) |
| `SwipeSeek.java` | Tính vị trí tua khi vuốt ngang trên khung video, dòng hiện lúc vuốt (kiểm thử được bằng JUnit) |
| `WatchQueue.java` | Hàng đợi "Xem sau": thêm, bỏ, lấy video phát tiếp, lưu và đọc lại (kiểm thử được bằng JUnit) |
| `MediaKind.java` | Đoán nhạc hay phim/truyện để chọn tốc độ phát |
| `NavGuard.java` | Quyết định chặn hay cho đi khi một trang tự nhảy sang web khác |
| `TabLock.java` | Mật khẩu khóa tab Web (băm PBKDF2, chờ lâu dần khi gõ sai) |
| `BiometricGate.java` | Mở khóa bằng vân tay/khuôn mặt qua hộp thoại của hệ thống |

Chạy test: `./gradlew test` (Windows: `gradlew.bat test`).

Chỉ tải video bạn có quyền lưu.

## Tìm kiếm, chuyển tập và vuốt

- **Tìm YouTube**: ở tab YouTube, ô phía trên nhận cả link lẫn từ khóa. Link thì mở thẳng, chữ thường thì tìm và hiện danh sách kết quả (nút "Xem thêm", "Đóng kết quả" để về thư viện). Kết quả có ảnh bìa và thời lượng, bỏ quảng cáo, Shorts, kênh và danh sách phát. Gõ từ 2 chữ trở lên thì hiện gợi ý từ khóa bên dưới ô nhập (lấy từ `suggestqueries.google.com`), chạm một gợi ý là tìm ngay.
- **Nhớ tập**: khi xem video có số tập (tập/phần/part/ep/p N), app nhớ các tập cùng tên đã thấy. Chuyển từ tập 1 sang tập 2 thì tập 3, 4, 5 vẫn còn trong danh sách; YouTube còn tìm bù theo tên series. Tập có số lớn hơn là "Phần tiếp" (nút Tiếp phát tập gần nhất), tập nhỏ hơn hiện nhãn "Tập trước".
- **Đọc tiêu đề tập (EpisodeTitle)**: nhận nhiều kiểu ghi số tập: "Tập 5", "Tập 05", "Ep5", "EP.05", "Episode 5", "E05", "P5", "Pt.5", "Part 5", "Phần 5", "Chương 5", "Chap 5", "Hồi 5", "#5", "(5)", "[5/30]", "Tập 5/30". Khoảng tập "《Tập 1 - 30》" thì tập kế tiếp là khoảng bắt đầu sau 30 ("Tập 31 - 60"); khoảng chỉ được nhận khi viết liền ("1-30"), hoặc sau số cuối là dấu ngoặc hay dấu câu, để "Tập 5 - 9 Nữ Đế…" không bị hiểu là tập 5 đến 9. Mùa ("Mùa 2 Tập 5", "Season 2 Ep 5", "S2E5", "Phần 2 Tập 5") được tách khỏi số tập; **chỉ so mùa khi cả hai tiêu đề đều ghi mùa**, bên nào không ghi thì chỉ so số tập. "Phần N" đứng một mình vẫn là số tập như trước. Tập cuối: "Tập cuối", "Phần cuối", "Final Episode", "(End)", "Tập 30 END", "30/30"; "cuối tuần", "cuối năm" và "tập cười" không bị nhầm (chữ không dấu "tap cuoi" chỉ tin khi cả tiêu đề không có dấu). Số không đứng sau từ tập/ep/phần hay trong ngoặc (19 GIỜ, 9 Nữ Đế, Top 10, 2024, 4K, 1080p) bị bỏ qua. Xử lý được ngoặc 《》【】, emoji, hashtag, tiêu đề bị cắt "…", hoa thường và dấu. Chỉ những kiểu viết trên được nhận; tiêu đề nào ghi số tập kiểu khác thì gửi mình để thêm.
- **Quét tập kế tiếp và không nhảy tập**: lần quét thường gọi mạng tối đa 4 lần (Facebook còn xem thêm trang video của kênh, tính vào 4 lần đó), thử lần lượt (1) tên phim, (2) 3–4 từ khóa đầu của tên, (3) "tên + tập N+1", (4) tên không dấu, và dừng sớm khi đã thấy đúng tập N+1 cùng ít nhất 3 phần tiếp; Facebook (thêm trang video của kênh) và YouTube đều theo cách này. Nhận cùng bộ phim hai lớp: tên gốc có trong tiêu đề (cách cũ, kể cả tiêu đề bị cắt "…"), hoặc khớp chắc theo từ khóa `SeriesMatch`; khớp yếu vẫn là "Liên quan" và không bao giờ tự phát. Hết tập N mà danh sách có tập N+1 thì phát đúng tập đó. Thiếu tập N+1 mà có tập sau (ví dụ tập 7) thì vẫn phát tập 7 và báo rõ "Thiếu tập 6, đang phát tập 7" (nhiều tập thì "tập 6–8"); dưới tiêu đề danh sách có thêm dòng vàng nhắc việc thiếu. Tập đang xem là tập cuối mà không còn phần tiếp thì báo "Đây là tập cuối", không quét thêm và không tự nhảy sang video không liên quan (nút Tiếp cũng chỉ báo); tập cuối của mùa 1 thì mùa 2 tập 1 vẫn được phát. Nút **⟳ Quét lại** nằm ngay cạnh tiêu đề "Các phần tiếp theo & liên quan" và trong bảng "Danh sách tập" khi xem ngang: quét sâu hơn (tối đa 8 lần gọi mạng, thêm "phần N+1", "ep N+1", tập N+2, kèm mùa, tên đầy đủ), giữ danh sách cũ trong lúc quét và báo kết quả khi xong. Danh sách chỉ nhận video thật: dãy số kèm một cái tên mà không có khoá `video_id` hay khối `"__typename":"Video"` (tên trang, người đăng, người bình luận) bị bỏ, vì đường dẫn video của chúng không phát được.
- **Nhận cùng bộ phim và xếp theo số tập**: tiêu đề các tập của một bộ thường đặt khác nhau (số tập ở đầu, giữa hay cuối, tên phim ở chỗ khác nhau). `SeriesMatch` bỏ hashtag, emoji, dấu, số tập ở bất kỳ vị trí nào (P6, Tập 6, Phần 6…) và các từ chung chung (phim, mới, full, hài hước…), rồi đếm từ khóa tên phim hai tiêu đề có chung: từ 3 từ và từ 70% số từ của tiêu đề ngắn hơn là **khớp chắc**, từ 3 từ nhưng ít hơn 70% là **khớp yếu**. Khớp chắc (hoặc khớp theo tên gốc như trước) cho nhãn Phần tiếp / Tập trước và được nút "Tiếp" tự chọn. Khớp yếu (có số tập, nhưng tiêu đề đặt khác hẳn) vẫn được xếp lẫn vào các tập theo số tập tăng dần cho dễ tìm, giữ nhãn "Liên quan" và **không bao giờ được "Tiếp" tự chọn**, để không nhảy nhầm sang phim khác. Mỗi số tập chỉ giữ một dòng; khớp yếu trùng số với một tập chắc thì xuống nhóm Liên quan phía dưới. Video đang xem không có số tập thì coi như tập đầu, mọi tập có số cùng bộ đều là Phần tiếp.
- **Nút ✕ xóa chữ**: ba ô nhập (ô dán link/tìm kiếm ở Trang chủ, ô địa chỉ tab Web, ô "Tìm trong lịch sử") có nút ✕ ở bên phải khi trong ô có chữ; chạm là xóa hết và bàn phím vẫn mở để gõ tiếp. Ô địa chỉ tab Web chỉ hiện ✕ khi đang chọn ô để gõ, vì lúc không gõ ô chứa địa chỉ trang đang xem. Xóa chữ ở ô Trang chủ thì gợi ý từ khóa thu lại, kết quả tìm đang hiện vẫn giữ cho tới khi bấm "Đóng kết quả".
- **Vùng chết khi vuốt**: 20% phía trên khung phát (ít nhất 48dp) không nhận vuốt chỉnh sáng, âm lượng, toàn màn hình; kéo thanh thông báo xuống thì độ sáng và âm lượng trả về như cũ.

- **Bấm đúp để tua**: bấm đúp 40% bên trái khung phát để lùi 10 giây, 40% bên phải để tới 10 giây; chạm tiếp liền sau đó thì tua thêm 10 giây mỗi lần (hiện "20 giây »"...). Chạm một lần ở giữa vẫn bật/tắt nút điều khiển.
- **Vuốt ngang để tua, giữ để tua nhanh**: vuốt ngang trên khung phát thì hiện giờ sẽ nhảy tới (ví dụ "12:34 (+0:35)"), thả tay mới tua; vuốt hết chiều ngang khung tương đương 2 phút. Giữ ngón yên khoảng nửa giây ở bất kỳ đâu trên khung (trừ vùng chết) thì phát 2x ("Tua nhanh 2x »"), nhả tay là về tốc độ đã chọn. Vuốt dọc chỉnh sáng/âm lượng và bấm đúp để tua vẫn như cũ.
- **Vòng quay khi đang đệm**: mạng chậm phải đợi dữ liệu (đệm khi phát, hoặc YouTube đang mở trang) thì giữa khung video hiện vòng quay, thay cho nút ▶/⏸ ở giữa cho tới khi phát lại được. Chỉ hiện khi đã đợi hơn nửa giây nên đệm thoáng qua không bị nháy.
- **Tự dừng khi rút tai nghe**: rút tai nghe có dây (hoặc mất kết nối tai nghe không dây ở máy có báo) thì video đang phát tự dừng, âm thanh không bật ra loa ngoài. Facebook dùng cơ chế của ExoPlayer, YouTube (WebView) do app nghe tín hiệu hệ thống rồi dừng. Video trong tab Web không áp dụng.
- **Hàng đợi "Xem sau"**: mỗi dòng trong danh sách tập (dọc và bảng ngang) và mỗi kết quả tìm kiếm YouTube có nút + ở cuối dòng; chạm để thêm (đổi thành ✓), chạm lại để bỏ. Tối đa 100 video, nhớ khi tắt app. Mục "Hàng đợi xem sau" nằm trên cùng Trang chủ (chạm dòng để phát ngay, ✕ để bỏ, "Xóa hết hàng đợi"). Hết video mà "Tự phát" đang bật thì phát video đầu hàng đợi trước, hết hàng đợi mới tới phần tiếp như trước; nút "Tiếp" (kể cả nút trên thông báo) cũng lấy hàng đợi trước. Video đã phát tự rời hàng đợi. "Tự phát" tắt thì hết video vẫn dừng, hàng đợi không tự chạy.
- **Tự phát video tiếp theo**: công tắc kiểu YouTube (nút tròn có mũi tên ▶; xanh và nút bên phải là bật, tối và nút bên trái là tắt) ở góc trên bên phải khung phát, hiện cùng các nút điều khiển, nhớ lựa chọn. Bật thì hết video sẽ tự mở phần tiếp theo của phim, không có thì video liên quan đầu tiên, và đang xem toàn màn hình thì xem tiếp toàn màn hình. Hẹn giờ "hết video" vẫn dừng như cũ, không tự phát tiếp.
- **Danh sách tập khi xem ngang**: ở toàn màn hình có nút "Danh sách tập" ở góc dưới bên phải khung phát (hiện cùng các nút điều khiển). Bấm vào thì một bảng trượt ra từ bên phải (khoảng 40% chiều rộng, cuộn dọc), video vẫn phát ở bên trái. Mỗi dòng giống danh sách khi xem dọc: ảnh bìa bên trái (thời lượng ở góc ảnh), bên phải là nhãn Phần tiếp / Tập trước / Liên quan và tiêu đề; chọn dòng nào thì mở video đó và vẫn ở toàn màn hình. Đóng bảng bằng nút ✕, chạm ra ngoài bảng, hoặc nút Back (Back đóng bảng trước, bấm tiếp mới thoát toàn màn hình). Khi bảng mở, vuốt chỉnh sáng/âm lượng trên khung video tạm tắt và các nút điều khiển không tự ẩn. Chế độ xoay vẫn như cũ: toàn màn hình chỉ vào/ra bằng nút, xoay máy không tự vào.
- **Ảnh bìa trong danh sách tập**: dùng chung cho danh sách dọc (dưới khung phát) và bảng ngang. Nguồn ảnh theo thứ tự: ảnh đã lưu trong máy nếu video từng mở (không tốn mạng), địa chỉ ảnh đi kèm danh sách, ảnh dựng từ mã video (YouTube, `i.ytimg.com/vi/<mã>/mqdefault.jpg`, không được thì thử `hqdefault.jpg`), và với Facebook, khi dòng không có địa chỉ ảnh hoặc ảnh không tải được, app đọc thẻ `og:image` ở phần đầu trang video đó. Không có nguồn nào thì hiện ô xám có biểu tượng phát. Ảnh tải nền bằng `ThumbLoader` (gửi kèm User-Agent trình duyệt vì máy chủ ảnh Facebook hay từ chối yêu cầu trần, giải mã thu nhỏ còn khoảng 400 px chiều rộng), chỉ giữ trong bộ nhớ tạm.
  - Đọc trang Facebook để lấy ảnh chạy nền, mỗi lần 2 trang, bỏ qua dòng của danh sách đã bị dựng lại hoặc gỡ khỏi màn hình, chỉ đọc tối đa 160 KB đầu trang và dừng ngay khi thấy `og:image` hoặc hết `</head>` (thường ít hơn nhiều; chưa đo với Facebook thật). Địa chỉ ảnh tìm được nhớ trong bộ nhớ nên mở lại danh sách không tải lại; trang không có ảnh (video riêng tư, đòi đăng nhập) cũng được nhớ để khỏi hỏi lại, còn lỗi mạng thì lần sau thử lại. Ảnh chung của Facebook (logo, trang đăng nhập) bị loại, không dùng làm ảnh bìa.

- **Điểm bắt đầu theo từng bộ phim**: bên cạnh nút "Tải về chất lượng cao" có nút "Điểm bắt đầu" (YouTube cũng có). Tua tới hết đoạn mở đầu rồi bấm: app lưu mốc đó cho cả bộ phim, nút đổi thành "Bắt đầu: 1:23 ✕". Từ đó mở một tập khác của cùng bộ phim từ đầu (vị trí đã xem ≤ 1,5 giây) thì tự nhảy tới mốc và báo "Đã bỏ qua mở đầu (1:23)"; tập đang xem dở vẫn tiếp tục chỗ cũ. Bấm lại nút (đang ✕) thì xóa mốc của bộ phim. Chỉ áp cho tập **khớp chắc** theo `SeriesMatch`, khớp yếu không bao giờ tự nhảy. Mốc dưới 3 giây không được lưu (báo "Hãy tua tới hết đoạn mở đầu rồi bấm lại"), tên video quá ngắn để nhận ra bộ phim cũng không lưu được. Nhớ tối đa 100 bộ phim (bộ cũ nhất bị bỏ khi đầy), lưu trong cài đặt app, **không nằm trong file sao lưu**.
- **Phát lặp**: nút ⟳ nằm giữa nút ▶/⏸ và nút tốc độ trong hàng điều khiển; sáng màu là đang lặp. Chỉ lặp **một** video đang xem: hết video thì phát lại từ đầu, không tự chuyển tập; mở video khác thì tự tắt. Facebook dùng chế độ lặp của ExoPlayer, YouTube đặt `loop` cho thẻ video. Đang lặp thì hẹn giờ "hết video" không có tác dụng (video không bao giờ hết); dùng hẹn giờ theo phút nếu muốn dừng.
- **Chạm tên để đọc đủ**: trong danh sách tập (dọc và bảng ngang), chạm vào phần chữ của một dòng thì tên hiện đủ nhiều dòng, chạm lần nữa thì thu về 2 dòng. Chạm ảnh bìa hoặc phần còn lại của dòng vẫn phát video. Trạng thái mở rộng nhớ cho tới khi danh sách tập đổi (mở video khác). Hàng đợi, thư viện và kết quả tìm kiếm không áp dụng.
- **Lọc và dọn thư viện**: ở mỗi tab (Facebook, YouTube) có hai mục lọc "Chưa xong (n)" và "Đã xong (n)" (không có mục "Tất cả"; mặc định là Chưa xong, nhớ trong lúc app mở). "Đã xong" là xem tới 95% thời lượng trở lên (chưa biết thời lượng thì tính là chưa xong), nên video đã xong chỉ nằm trong mục Đã xong. Các mục này nằm trong mũi tên ▼ cạnh dòng "Video Facebook đã xem (25)" (chạm chữ hoặc mũi tên để mở ▲ hoặc đóng; mặc định đóng cho đỡ rối mắt, đóng thì dòng tiêu đề ghi bộ lọc đang chọn, ví dụ "(25) · Chưa xong ▼"; nhớ trạng thái mở/đóng trong lúc app chạy; áp dụng cho cả tab Facebook và YouTube). Khi có video đã xong, nút "Dọn N video đã xem xong" xóa **tất cả** chúng khỏi danh sách của tab đó cùng ảnh bìa đã lưu và **các mốc** của chúng, sau khi hỏi xác nhận (nêu số video và số mốc); file đã tải về vẫn được giữ. Không có bước hoàn tác.
- **Gộp thư viện theo bộ phim**: chip "Gộp bộ phim: Bật/Tắt" cạnh hai mục lọc (mặc định Bật, nhớ cả khi tắt app). Bật thì các tập **khớp chắc** theo `SeriesMatch` (từ 2 tập trở lên, kể cả khớp qua chuỗi tập trung gian, nên không phụ thuộc thứ tự) gộp thành một thẻ nhóm; video lẻ vẫn là thẻ riêng. Lọc trước rồi gộp sau, nên mục Chưa xong chỉ gộp các tập chưa xong. Thẻ nhóm hiện ảnh bìa, tên và thanh tiến độ của tập xem gần nhất, dòng "▶ 5 tập · đã xong 2 · gần nhất: Tập 4"; chạm thẻ để mở (▼) hoặc đóng (▶) danh sách tập bên dưới, các tập xếp theo số tập tăng dần, tập không có số xuống cuối (mới xem trước). Nút "Tiếp tục" trên thẻ mở thẳng tập xem gần nhất (không hiện ở mục Đã xong). ✕ ở thẻ nhóm xóa các tập của nhóm đang hiện (hỏi xác nhận, nêu số tập và số mốc sẽ mất; file đã tải vẫn giữ). Nhóm nào đang mở được nhớ trong lúc app mở. Hai bộ phim tên quá giống nhau có thể bị gộp nhầm; khi đó tắt chip Gộp để xem từng video.
- **Điều khiển nổi kiểu YouTube khi xem toàn màn hình**: hàng thanh tua và nút (⏸, ⟳ lặp, tốc độ, chất lượng, thu nhỏ) không còn nằm trong dải đen dưới video mà nổi sát đáy khung, đè lên hình, nút không nền (chữ trắng có bóng), có lớp tối mờ dần ở mép dưới và mép trên cho dễ đọc. Khung video chiếm cả màn hình nên chế độ "Vừa" cho hình to hơn trước. Góc trên bên trái hiện tên phim (một dòng, dài thì cắt "…"), ẩn và hiện cùng các nút. Lề hai bên chừa theo tai thỏ (camera) của màn hình. Mở bảng "Danh sách tập" thì hàng điều khiển và tên phim tạm ẩn, nút "Danh sách tập" nằm cao hơn hàng điều khiển. Chế độ dọc không đổi: hàng điều khiển vẫn ở dưới khung video.
- **Phóng to, thu nhỏ bằng hai ngón (thay nút "Tràn/Vừa")**: khi xem toàn màn hình, banh hai ngón ra thì hình phóng to lấp đầy màn hình (cắt phần thừa), chụm lại thì về vừa khung gốc (không cắt), có dòng chữ báo ngắn. Dùng cho cả Facebook và YouTube. Mỗi lần chạm hai ngón chỉ đổi một lần; khi ngón thứ hai chạm xuống, các cử chỉ một ngón đang dở (vuốt chỉnh sáng, âm lượng, tua, giữ 2x, bấm đúp) bị hủy. Mặc định là lấp đầy và không nhớ sau khi tắt app, như nút cũ. Bấm đúp rồi kéo vẫn là tua, không phải thu phóng.
- **Hướng dẫn cử chỉ**: hộp dạng kính cho **màn hình ngang**, chữ to, 3 trang: (1) bản đồ ba vùng trái 30% / giữa 40% / phải 30% cho độ sáng, toàn màn hình, âm lượng, mỗi vùng có mũi tên hai đầu ↕ to; (2) bấm đúp tua, kéo ngang (mũi tên ↔), giữ 2x, chạm giữa; (3) hai ngón banh ra và chụm lại (mũi tên chéo). Các dòng xếp hai cột cho vừa chiều cao màn hình ngang. Tự hiện **một lần** khi lần đầu vào toàn màn hình (xoay ngang), kể cả máy đã xem bản trước ở chế độ dọc (khóa lưu mới `gesture_guide_seen_landscape`); bấm "Bỏ qua", "Đã hiểu" hay Back đều tính là đã xem. Nút "?" nằm ở góc trên khi xem toàn màn hình (cạnh công tắc Tự phát) để xem lại; màn hình dọc không còn nút này. Nền kính nhòe 60dp và tô đậm hơn bản trước; máy dưới Android 12 hoặc tắt làm mờ thì không nhòe được nên nền đậm hơn cho dễ đọc.
- **Không còn nút "Mốc"**: nút thêm mốc đã bỏ vì app tự nhớ chỗ xem dở (giờ đã xem hiện trong thư viện). Các mốc đã lưu trước đây vẫn hiện dưới video để bấm nhảy tới hoặc xóa, mục này tự ẩn khi video chưa có mốc nào; sao lưu và "Dọn video đã xem xong" vẫn tính các mốc đó.
- **Giao diện Kính và màu nhấn**: nền gradient xanh đêm với ba mảng sáng mờ, thẻ, nút, tab và ô nhập trong mờ có viền sáng mảnh, bo góc lớn hơn, chữ trắng. Màn hình phát video vẫn nền đen. Màu nhấn (nút đang chọn, tab Facebook, thanh tiến độ, nút "Mở"…) mặc định **tím**; chạm vào tên "Mốc Video ●" ở Trang chủ để chọn tím, xanh dương, xanh lá, cam đỏ hoặc hồng (lưu trong cài đặt, giao diện dựng lại ngay). Các hộp thoại hệ thống (xóa, sao lưu, cập nhật…) vẫn kiểu tối mặc định của Android, chỉ bảng hướng dẫn cử chỉ là kính.
- **Icon mới**: icon thích ứng của Android (nền gradient xanh sang tím, khối kính bo tròn, nút play trắng), có bản một màu cho biểu tượng theo hình nền trên Android 13 trở lên. Nằm ở `res/mipmap-anydpi-v26`, `ic_launcher_background/foreground/monochrome` trong `res/drawable`.
- **Báo có bản cập nhật mới**: tìm thấy bản mới thì nút "Cập nhật (v4.5)" đổi sang màu nhấn và chữ "Có bản mới vX.Y", đồng thời hiện thẻ nhắc dưới tiêu đề; cả hai ở lại sau khi bấm "Để sau" và cho tới khi cập nhật xong (nhớ cả khi mở app lúc chưa có mạng). Mở app thì kiểm tra và hiện hộp thoại như trước; quay lại app sau ít nhất 3 giờ thì kiểm tra lại, lần này chỉ báo bằng thẻ nhắc và thông báo, không bật hộp thoại. Thông báo trên thanh trạng thái (kênh "Bản cập nhật Mốc Video") mỗi phiên bản **một lần**, chạm vào mở hộp thoại cập nhật; Android 13 trở lên hỏi quyền thông báo đúng một lần, từ chối thì chỉ còn thẻ nhắc trong app. App **không** tự kiểm tra khi đã đóng hẳn.

## Tốc độ phát

Phim và truyện dùng tốc độ bạn chọn và nhớ cho lần sau. Nhạc (danh mục Âm nhạc của YouTube, kênh "- Topic" hoặc tiêu đề có từ như nhạc, lyrics, MV, remix) luôn bắt đầu ở 1x; chỉnh giữa chừng chỉ áp cho bài đang nghe. Đoán sai thì mở hộp Tốc độ phát và bấm "Đây là nhạc" hoặc "Không phải nhạc", app nhớ riêng cho video đó.

## Tab Web

Tab thứ ba trên Trang chủ, mở web bằng WebView có chặn quảng cáo (chỉ mở được trang https).

- **Chặn quảng cáo**: chặn các yêu cầu tới tên miền quảng cáo/theo dõi trong `app/src/main/assets/adhosts.txt`, ẩn thêm các khung quảng cáo còn sót và chặn cửa sổ bật lên. Menu ⋮ có tắt chặn riêng từng trang và cập nhật danh sách. Chặn theo tên miền nên yếu hơn uBlock Origin; muốn chặn mạnh hơn, bật *DNS riêng tư* của Android với `dns.adguard-dns.com`.
- **Chặn nhảy trang**: bấm nhầm vào quảng cáo hay cửa sổ bật lên không còn kéo tab sang web khác; app chỉ cho đi khi bạn chạm vào một liên kết thật, còn lại hiện thanh "Đã chặn chuyển sang ... [Mở]". Có thể tắt trong menu ⋮.
- **Ẩn quảng cáo nổi**: tự ẩn lớp phủ trong suốt và biểu ngữ nổi của bên thứ ba (`moc_overlay.js`); menu ⋮ có "Ẩn quảng cáo nổi" để chạm vào quảng cáo cần ẩn, app nhớ cho trang đó (`moc_pick.js`).
- **Khóa**: mở bằng vân tay/khuôn mặt trước, không được thì nhập mật khẩu. Tab khóa lại ngay khi rời app. Mật khẩu chỉ lưu dạng băm PBKDF2 trong máy; khóa này che tab Web chứ không mã hóa dữ liệu duyệt web.
- **Lịch sử**: menu ⋮ → "Lịch sử duyệt web" xem các trang đã vào theo ngày, tìm theo tên hoặc địa chỉ, chạm để mở lại, ✕ để xóa từng mục, "Xóa tất cả". Lưu tối đa 500 trang ngay trên máy, có thể tắt bằng "Lưu lịch sử". Tab khóa lại thì hộp thoại lịch sử tự đóng. Lịch sử chỉ được che bằng khóa tab, không mã hóa.
- **Video trên web**: chạm một lần vào mặt video chỉ hiện nút điều khiển của trang, không làm dừng (muốn dừng thì bấm nút dừng của trình phát); bấm đúp 40% trái/phải để tua 10 giây, chạm tiếp để tua thêm (`moc_player.js`). Script được gài bằng `androidx.webkit` (`addDocumentStartJavaScript`) vào mọi khung của trang nên cả trình phát nhúng từ trang khác cũng dùng được; WebView quá cũ không hỗ trợ thì chỉ áp cho khung chính. Video đã có thanh điều khiển sẵn của trình duyệt và trang YouTube được để nguyên. Menu ⋮ có "Video: chạm không dừng, bấm đúp tua" để tắt nếu trang nào đó cần chạm để dừng.
- Cookie dùng chung với tab YouTube nên đăng nhập Google ở đây cũng là đăng nhập ở tab YouTube.

Danh sách tên miền lấy từ [StevenBlack/hosts](https://github.com/StevenBlack/hosts) và [bigdargon/hostsVN](https://github.com/bigdargon/hostsVN) (quảng cáo Việt Nam), cùng giấy phép MIT.
