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
| `MainActivity.java` | Màn Trang chủ và màn xem, trình phát, mốc thời gian |
| `Ui.java` | Màu sắc và nút bấm dùng chung |
| `FbExtractor.java` | Đọc link video từ trang Facebook (**sửa ở đây khi Facebook đổi trang**) |
| `Downloader.java` | Tải, ghép hình và tiếng, lưu vào `Movies/MocVideo` |
| `Http.java` | Tải trang và tải file theo đoạn |
| `Store.java` | Cơ sở dữ liệu SQLite |

Chạy test: `./gradlew test` (Windows: `gradlew.bat test`).

Chỉ tải video bạn có quyền lưu.
