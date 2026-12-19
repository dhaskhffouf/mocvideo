package app.mocvideo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Ghi lại mỗi lần YouTube chèn quảng cáo (đầu hoặc giữa video) để bản thử biết video đứng bao lâu: lúc app thấy quảng cáo,
 * lúc hết, app có phải bấm phát lại không, và lúc video chạy lại. Chỉ tính toán và dựng dòng nhật ký, không dùng Android.
 * Không đổi cách phát hay cách bỏ qua quảng cáo.
 */
final class AdTimeline {
    /** Hết quảng cáo mà quá khoảng này video vẫn chưa chạy lại thì ghi một dòng "chưa chạy lại". */
    static final long STALL_MS = 15000;

    private static final int IDLE = 0;
    private static final int IN_AD = 1;
    private static final int AFTER_AD = 2; // quảng cáo đã hết, đang chờ video chính chạy lại

    private int state = IDLE;
    private boolean atOpen;
    private long wallStart;
    private long adStart;
    private long adEnd;
    private int segments;
    private final List<Long> adLengths = new ArrayList<Long>(); // thời lượng của từng video quảng cáo (ms), theo thứ tự thấy
    private int tries;
    private long firstTry;
    private boolean stallReported;

    /** Như {@link #adSeen(long, long, boolean, long)} khi chưa biết thời lượng video quảng cáo. */
    void adSeen(long now, long wallNow, boolean duringOpen) {
        adSeen(now, wallNow, duringOpen, 0);
    }

    /**
     * Thăm dò thấy quảng cáo. Hai quảng cáo liền nhau (chưa kịp chạy lại video chính) được tính là một lần.
     *
     * @param adDurMs thời lượng của video quảng cáo (ms), 0 nếu chưa biết
     */
    void adSeen(long now, long wallNow, boolean duringOpen, long adDurMs) {
        if (state == IDLE) {
            adLengths.clear();
            atOpen = duringOpen;
            wallStart = wallNow;
            adStart = now;
            segments = 1;
            tries = 0;
            firstTry = 0;
            stallReported = false;
        } else if (state == AFTER_AD) {
            segments++;
        }
        if (adDurMs > 0 && (adLengths.isEmpty() || Math.abs(adLengths.get(adLengths.size() - 1) - adDurMs) > 500)) {
            adLengths.add(adDurMs);
        }
        state = IN_AD;
    }

    /** Thăm dò đầu tiên không còn thấy quảng cáo. Bỏ qua nếu đang không có quảng cáo hay đã hết từ trước. */
    void adGone(long now) {
        if (state != IN_AD) return;
        adEnd = now;
        state = AFTER_AD;
    }

    /** App vừa bấm phát lại sau quảng cáo. */
    void resumeTried(long now) {
        if (state != AFTER_AD) return;
        if (tries == 0) firstTry = now;
        tries++;
    }

    /** Video chính đã chạy lại. Trả dòng nhật ký nếu vừa có quảng cáo, không thì null. */
    String playing(long now, TimeZone tz) {
        if (state != AFTER_AD) return null;
        String line = head(tz) + " | " + resumeNote() + " | video chạy lại sau " + OpenTimer.seconds(now - adEnd)
                + " kể từ lúc hết quảng cáo";
        if (stallReported) line += " (rồi cũng chạy lại)";
        line += " | TỔNG video đứng " + OpenTimer.seconds(now - adStart);
        state = IDLE;
        return line;
    }

    /** Gọi mỗi lần thăm dò khi video chưa chạy lại: quá STALL_MS thì trả một dòng (chỉ một lần) kèm trạng thái video. */
    String stalled(long now, String videoState, TimeZone tz) {
        if (state != AFTER_AD || stallReported || now - adEnd < STALL_MS) return null;
        stallReported = true;
        return head(tz) + " | CHƯA chạy lại sau " + OpenTimer.seconds(now - adEnd) + " (" + videoState + ") | " + resumeNote();
    }

    /** Đóng hoặc đổi video giữa chừng: trả dòng nếu đang có quảng cáo chưa xong việc, rồi bỏ theo dõi. */
    String abandon(long now, TimeZone tz) {
        if (state == IDLE) return null;
        String line;
        if (state == IN_AD) {
            line = head(tz, now - adStart) + " | chưa hết thì đã đóng hoặc đổi video";
        } else {
            line = head(tz) + " | hết quảng cáo " + OpenTimer.seconds(now - adEnd) + " trước, video chưa chạy lại thì đã đóng hoặc đổi video | "
                    + resumeNote();
        }
        state = IDLE;
        return line;
    }

    /** Bỏ theo dõi, không ghi gì (chạy nền, không còn thăm dò theo vòng). */
    void reset() {
        state = IDLE;
    }

    boolean active() {
        return state != IDLE;
    }

    private String head(TimeZone tz) {
        return head(tz, adEnd - adStart);
    }

    private String head(TimeZone tz, long shownMs) {
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss", Locale.US);
        clock.setTimeZone(tz);
        return (atOpen ? "Quảng cáo đầu video" : "Quảng cáo giữa video") + ": thấy lúc " + clock.format(new Date(wallStart))
                + (segments > 1 ? ", " + segments + " quảng cáo liền nhau" : "")
                + ", quảng cáo hiện " + OpenTimer.seconds(shownMs) + lengthsNote();
    }

    private String lengthsNote() {
        if (adLengths.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(" (video quảng cáo dài ");
        for (int i = 0; i < adLengths.size(); i++) {
            if (i > 0) sb.append(" + ");
            sb.append(OpenTimer.seconds(adLengths.get(i)));
        }
        return sb.append(")").toString();
    }

    private String resumeNote() {
        if (tries == 0) return "app không phải bấm phát lại";
        return "app bấm phát lại " + tries + " lần (lần đầu sau " + OpenTimer.seconds(firstTry - adEnd) + " kể từ lúc hết quảng cáo)";
    }
}
