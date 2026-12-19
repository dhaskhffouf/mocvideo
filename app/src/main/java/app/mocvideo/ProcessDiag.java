package app.mocvideo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Chỉ bản thử: dựng các dòng nhật ký cho chuyện app bị hệ thống tắt hẳn khi nghe nền (lý do lần chạy trước kết
 * thúc, báo thiếu bộ nhớ, màn hình chính bị hủy, tiến trình vẽ của WebView bị tắt). Thuần Java, không dùng Android
 * nên kiểm thử được: chỗ gọi truyền số nguyên lấy từ {@code ApplicationExitInfo}, {@code ComponentCallbacks2}
 * và {@code RenderProcessGoneDetail}. Không ghi tên app khác, địa chỉ hay cookie.
 */
final class ProcessDiag {
    private ProcessDiag() {
    }

    /** Lý do thoát lấy từ {@code ApplicationExitInfo.getReason()}. */
    static String reasonName(int reason, int status) {
        switch (reason) {
            case 0: return "không rõ lý do";
            case 1: return "app tự thoát";
            case 2: return "bị buộc dừng bằng tín hiệu" + (status == 9 ? " (SIGKILL)" : status > 0 ? " (số " + status + ")" : "");
            case 3: return "hệ thống tắt vì thiếu bộ nhớ";
            case 4: return "app bị lỗi (Java)";
            case 5: return "app bị lỗi (mã gốc, native)";
            case 6: return "app không phản hồi (ANR)";
            case 7: return "khởi tạo app thất bại";
            case 8: return "đổi quyền của app";
            case 9: return "dùng tài nguyên quá mức";
            case 10: return "người dùng tắt (buộc dừng hoặc vuốt khỏi danh sách)";
            case 11: return "người dùng dừng app";
            case 12: return "thành phần app phụ thuộc đã chết";
            case 13: return "lý do khác";
            case 14: return "hệ thống đóng băng app (freezer)";
            case 15: return "đổi trạng thái gói app";
            case 16: return "app vừa được cập nhật";
            default: return "lý do số " + reason;
        }
    }

    /** Mức ưu tiên của tiến trình lúc thoát, lấy từ {@code getImportance()}. */
    static String importanceName(int importance) {
        String name;
        if (importance <= 100) name = "đang hiển thị trên cùng";
        else if (importance <= 125) name = "dịch vụ phát nền đang chạy (foreground service)";
        else if (importance == 150 || importance == 325) name = "màn hình tắt, app ở trên cùng";
        else if (importance <= 200) name = "còn hiển thị";
        else if (importance <= 230) name = "người dùng còn cảm nhận được";
        else if (importance <= 300) name = "dịch vụ nền thường";
        else if (importance <= 350) name = "không giữ được trạng thái";
        else if (importance <= 400) name = "nằm trong nhóm nền (cached)";
        else if (importance < 1000) name = "tiến trình rỗng";
        else name = "đã biến mất";
        return name + " (" + importance + ")";
    }

    /**
     * Dòng ghi lúc mở app cho lần chạy trước đã kết thúc (một mục của {@code getHistoricalProcessExitReasons}).
     *
     * @param rssKb bộ nhớ đang dùng lúc thoát, tính bằng KB (0 nếu không biết)
     * @param description mô tả do hệ thống ghi (có thể rỗng), được cắt ngắn
     */
    static String exitLine(int reason, int status, int importance, long exitAtMs, long rssKb, String description,
                           long nowMs, TimeZone zone) {
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss dd/MM", Locale.US);
        fmt.setTimeZone(zone);
        StringBuilder out = new StringBuilder();
        out.append(PlaybackWatch.MARK).append("Lần chạy trước của app kết thúc lúc ").append(fmt.format(new Date(exitAtMs)))
                .append(" (").append(ago(nowMs - exitAtMs)).append("): ").append(reasonName(reason, status))
                .append("; mức ưu tiên lúc đó: ").append(importanceName(importance));
        if (rssKb > 0) out.append("; bộ nhớ app dùng ~").append(rssKb / 1024).append(" MB");
        String d = description == null ? "" : description.trim();
        if (!d.isEmpty()) out.append("; hệ thống ghi: ").append(d.length() > 100 ? d.substring(0, 100) : d);
        return out.toString();
    }

    /** "5 giây", "12 phút", "3 giờ 12 phút", "2 ngày" trước đây. */
    static String ago(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s < 60) return s + " giây trước";
        long m = s / 60;
        if (m < 60) return m + " phút trước";
        long h = m / 60;
        if (h < 48) return h + " giờ " + (m % 60) + " phút trước";
        return (h / 24) + " ngày trước";
    }

    /** Dòng đánh dấu lúc app mở lại sau khi tiến trình cũ đã mất, để phân cách nhật ký cũ với mới. */
    static String restartLine(int oldLines) {
        return "App khởi động mới (tiến trình mới); nạp lại " + oldLines + " dòng nhật ký cũ từ file";
    }

    /** Có cần ghi dòng cho mức báo thiếu bộ nhớ này không (bỏ mức "giao diện đã ẩn" vì lúc nào vào nền cũng có). */
    static boolean shouldLogTrim(int level) {
        return level != 20;
    }

    /** Mức báo thiếu bộ nhớ lấy từ {@code onTrimMemory}. */
    static String trimName(int level) {
        switch (level) {
            case 5: return "máy bắt đầu thiếu bộ nhớ, app đang chạy";
            case 10: return "máy thiếu bộ nhớ, app đang chạy";
            case 15: return "máy rất thiếu bộ nhớ, app đang chạy";
            case 20: return "giao diện đã ẩn";
            case 40: return "app nằm trong nhóm nền, hệ thống bắt đầu dọn";
            case 60: return "app ở giữa danh sách sắp bị tắt";
            case 80: return "app ở cuối danh sách, sắp bị tắt";
            default: return "mức " + level;
        }
    }

    /**
     * Dòng khi hệ thống báo thiếu bộ nhớ.
     *
     * @param javaUsedMb bộ nhớ Java app đang dùng (MB), javaMaxMb mức trần của app (MB)
     */
    static String trimLine(int level, boolean inBackground, long javaUsedMb, long javaMaxMb) {
        return PlaybackWatch.MARK + "Hệ thống báo thiếu bộ nhớ: " + trimName(level) + " (mức " + level + ") | "
                + (inBackground ? "đang chạy nền" : "đang ở trong app") + " | bộ nhớ Java " + javaUsedMb + "/" + javaMaxMb + " MB";
    }

    /** Dòng khi màn hình chính bị đóng ({@code onDestroy}). */
    static String destroyLine(boolean finishing, boolean changingConfig, boolean inBackground, boolean playing) {
        String cause;
        if (finishing) cause = "do người dùng thoát hoặc app tự đóng";
        else if (changingConfig) cause = "do đổi cấu hình (xoay màn hình...), sẽ dựng lại ngay";
        else cause = "do hệ thống hủy (thường vì thiếu bộ nhớ), phát nền sẽ dừng theo";
        String line = "Màn hình chính bị đóng: " + cause + " | " + (inBackground ? "đang chạy nền" : "đang ở trong app")
                + " | video " + (playing ? "đang phát" : "không phát");
        return finishing || changingConfig ? line : PlaybackWatch.MARK + line;
    }

    /** Mức ưu tiên của tiến trình vẽ WebView lúc bị tắt ({@code rendererPriorityAtExit}). */
    static String rendererPriorityName(int priority) {
        switch (priority) {
            case 0: return "bị hạ ưu tiên (WebView không được tính là đang hiển thị)";
            case 1: return "theo ưu tiên của app";
            case 2: return "quan trọng (WebView đang hiển thị)";
            default: return "số " + priority;
        }
    }

    /** Dòng khi tiến trình vẽ của WebView YouTube ẩn bị tắt. Không có xử lý nên app bị hệ thống tắt theo. */
    static String renderGoneLine(boolean didCrash, int priority, boolean inBackground) {
        return PlaybackWatch.MARK + "Tiến trình vẽ của WebView YouTube bị tắt: "
                + (didCrash ? "bị lỗi (crash)" : "bị hệ thống tắt (thường vì thiếu bộ nhớ)")
                + "; mức ưu tiên lúc đó: " + rendererPriorityName(priority)
                + " | " + (inBackground ? "đang chạy nền" : "đang ở trong app")
                + " | app chưa xử lý nên sẽ bị tắt theo";
    }
}
