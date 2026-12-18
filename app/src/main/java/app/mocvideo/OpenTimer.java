package app.mocvideo;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Đo thời gian từ lúc bấm mở một video YouTube đến lúc video thật sự phát, chia theo mốc (trang bắt đầu tải, tải xong,
 * thấy khung video, sẵn sàng), cộng thêm có quảng cáo đầu hay không. Chỉ để bản thử ghi nhật ký tìm chỗ chậm.
 * Không dùng Android (thời gian do nơi gọi đưa vào) nên kiểm thử được.
 */
final class OpenTimer {
    static final String PAGE_START = "trang bắt đầu tải";
    static final String PAGE_DONE = "trang tải xong";
    static final String VIDEO_TAG = "thấy khung video";
    static final String READY = "video sẵn sàng";
    private static final String[] ORDER = {PAGE_START, PAGE_DONE, VIDEO_TAG, READY};

    private boolean active;
    private boolean first;
    private boolean timeoutReported;
    private boolean adSeen;
    private long start;
    private long adFirst;
    private long adLast;
    private String note = "";
    private final Map<String, Long> marks = new LinkedHashMap<String, Long>();

    /** Bắt đầu đo lần mở mới (xóa số đo cũ). note là ghi chú kèm vào dòng báo (ví dụ trạng thái khởi động sẵn). */
    void begin(long now, boolean firstSinceLaunch, String note) {
        active = true;
        first = firstSinceLaunch;
        timeoutReported = false;
        adSeen = false;
        start = now;
        adFirst = 0;
        adLast = 0;
        this.note = note == null ? "" : note;
        marks.clear();
    }

    boolean active() {
        return active;
    }

    /** Ghi một mốc, chỉ lần đầu. Trả true nếu vừa ghi mới. Không đang đo thì bỏ qua. */
    boolean mark(String step, long now) {
        if (!active || step == null || marks.containsKey(step)) return false;
        marks.put(step, Long.valueOf(Math.max(0, now - start)));
        return true;
    }

    /** Vừa thấy video quảng cáo (gọi mỗi lần thăm dò thấy quảng cáo): nhớ lần đầu và lần cuối. */
    void adSeen(long now) {
        if (!active) return;
        long at = Math.max(0, now - start);
        if (!adSeen) {
            adSeen = true;
            adFirst = at;
        }
        adLast = at;
    }

    /** Thôi đo, không báo gì (ví dụ chạy nền: không còn thăm dò theo vòng như lúc đang xem). */
    void cancel() {
        active = false;
    }

    /** Video đã phát: trả dòng báo và dừng đo. Không đang đo thì trả null. */
    String finish(long now) {
        if (!active) return null;
        active = false;
        return "Mở YouTube: phát sau " + seconds(now - start) + " (" + (first ? "video YouTube đầu tiên từ lúc mở app" : "không phải video đầu tiên") + ")"
                + details(false);
    }

    /** Bỏ dở (mở video khác, đóng trình phát) khi chưa phát: trả dòng báo và dừng đo. Không đang đo thì trả null. */
    String abandon(long now) {
        if (!active) return null;
        active = false;
        return "Mở YouTube bỏ dở sau " + seconds(now - start) + " mà chưa phát (" + (first ? "video đầu tiên từ lúc mở app" : "không phải video đầu tiên") + ")"
                + details(true);
    }

    /** Quá limitMs mà vẫn chưa phát: trả dòng báo, chỉ một lần cho mỗi lần mở; vẫn tiếp tục đo. Chưa tới hạn hoặc đã báo rồi thì null. */
    String timeoutReport(long now, long limitMs) {
        if (!active || timeoutReported || now - start < limitMs) return null;
        timeoutReported = true;
        return "Mở YouTube: quá " + seconds(now - start) + " vẫn chưa phát (" + (first ? "video đầu tiên từ lúc mở app" : "không phải video đầu tiên") + ")"
                + details(true);
    }

    /** Các mốc đã qua, quảng cáo và ghi chú. Khi missing = true thì liệt kê cả mốc chưa tới. */
    private String details(boolean missing) {
        StringBuilder done = new StringBuilder();
        StringBuilder todo = new StringBuilder();
        for (String step : ORDER) {
            Long at = marks.get(step);
            if (at != null) {
                if (done.length() > 0) done.append(", ");
                done.append(step).append(' ').append(seconds(at.longValue()));
            } else {
                if (todo.length() > 0) todo.append(", ");
                todo.append(step);
            }
        }
        StringBuilder out = new StringBuilder();
        out.append(" | mốc: ").append(done.length() == 0 ? "chưa có" : done.toString());
        if (missing && todo.length() > 0) out.append(" | chưa tới: ").append(todo);
        out.append(" | quảng cáo: ");
        if (adSeen) out.append("có, thấy từ ").append(seconds(adFirst)).append(" đến ").append(seconds(adLast));
        else out.append("không thấy");
        if (!note.isEmpty()) out.append(" | ").append(note);
        return out.toString();
    }

    /** Số giây một chữ số thập phân, dấu phẩy kiểu Việt, làm tròn nửa lên: 6249 ms thành "6,2 s". */
    static String seconds(long ms) {
        long tenths = (Math.max(0, ms) + 50) / 100;
        return (tenths / 10) + "," + (tenths % 10) + " s";
    }
}
