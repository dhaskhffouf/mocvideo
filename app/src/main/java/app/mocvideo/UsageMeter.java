package app.mocvideo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Đo theo phiên (chỉ bản thử): pin, thời gian dùng và data, chia theo trạng thái (đang hiện / nền màn sáng / nền tắt
 * màn) và theo mạng (Wi-Fi / 4G). Không dùng Android nên kiểm thử được: bên ngoài đọc số liệu của máy rồi đưa vào
 * {@link #sample} dưới dạng {@link Sample}.
 *
 * <p>Mỗi lần lấy mẫu, phần chênh so với mẫu trước được tính cho trạng thái và mạng của mẫu trước (đoạn thời gian vừa
 * qua đã diễn ra ở trạng thái đó). Vì vậy cần lấy mẫu ngay lúc đổi trạng thái hoặc đổi mạng, còn lấy mẫu định kỳ chỉ
 * để giữ số liệu tươi. Bộ đếm data của hệ thống chỉ tăng; nếu bị đặt lại (số nhỏ đi) thì đoạn đó coi là 0.
 *
 * <p>Pin là của cả máy, không riêng app. Đoạn nào đang sạc thì không tính pin.
 */
final class UsageMeter {
    static final int NET_NONE = 0;
    static final int NET_WIFI = 1;
    static final int NET_MOBILE = 2;
    static final int NET_OTHER = 3;
    static final int NETS = 4;

    static final int ST_SHOWN = 0;
    static final int ST_BG_ON = 1;
    static final int ST_BG_OFF = 2;
    static final int STATES = 3;

    /** Loại nào dưới mức này thì chưa tính tốc độ mỗi giờ (số quá nhiễu). */
    static final long MIN_RATE_MS = 5 * 60_000L;
    /** Cứ chừng này thì ghi một dòng mốc, để app bị tắt giữa chừng vẫn còn số liệu. */
    static final long MILESTONE_MS = 10 * 60_000L;

    private static final String MINUS = "\u2212";

    /** Một lần đọc số liệu của máy. -1 ở một số nghĩa là máy không cho đọc. */
    static final class Sample {
        long atMs;
        long rxBytes = -1;
        long txBytes = -1;
        int net = NET_NONE;
        int pct = -1;
        /** Dung lượng pin còn lại, microampe-giờ; -1 nếu máy không báo. */
        long chargeUah = -1;
        boolean charging;
        int state = ST_SHOWN;
        boolean playing;
    }

    private boolean running;
    private long startWallMs;
    private Sample first;
    private Sample last;
    private long lastMilestoneAt;
    private boolean charged;

    private final long[][] ms = new long[STATES][NETS];
    private final long[][] rx = new long[STATES][NETS];
    private final long[][] tx = new long[STATES][NETS];
    private final long[][] dropUah = new long[STATES][NETS];
    private final int[][] dropPct = new int[STATES][NETS];
    private long playMs;

    static int stateOf(boolean appVisible, boolean screenOn) {
        if (!screenOn) return ST_BG_OFF;
        return appVisible ? ST_SHOWN : ST_BG_ON;
    }

    synchronized boolean isRunning() {
        return running;
    }

    synchronized long startedWallMs() {
        return startWallMs;
    }

    synchronized void start(long wallMs, Sample s) {
        for (int i = 0; i < STATES; i++) {
            for (int j = 0; j < NETS; j++) {
                ms[i][j] = 0;
                rx[i][j] = 0;
                tx[i][j] = 0;
                dropUah[i][j] = 0;
                dropPct[i][j] = 0;
            }
        }
        playMs = 0;
        charged = s.charging;
        startWallMs = wallMs;
        first = s;
        last = s;
        lastMilestoneAt = s.atMs;
        running = true;
    }

    synchronized void sample(Sample s) {
        if (!running || last == null || s == null) return;
        long dt = Math.max(0, s.atMs - last.atMs);
        int st = clamp(last.state, STATES);
        int nt = clamp(last.net, NETS);
        ms[st][nt] += dt;
        if (last.playing) playMs += dt;
        if (s.rxBytes >= 0 && last.rxBytes >= 0) rx[st][nt] += Math.max(0, s.rxBytes - last.rxBytes);
        if (s.txBytes >= 0 && last.txBytes >= 0) tx[st][nt] += Math.max(0, s.txBytes - last.txBytes);
        if (s.charging || last.charging) {
            charged = true;
        } else {
            if (s.pct >= 0 && last.pct >= 0 && last.pct > s.pct) dropPct[st][nt] += last.pct - s.pct;
            if (s.chargeUah > 0 && last.chargeUah > 0 && last.chargeUah > s.chargeUah) {
                dropUah[st][nt] += last.chargeUah - s.chargeUah;
            }
        }
        last = s;
    }

    /** Đã tới lúc ghi dòng mốc chưa. */
    synchronized boolean milestoneDue(long atMs) {
        return running && atMs - lastMilestoneAt >= MILESTONE_MS;
    }

    synchronized void milestoneDone(long atMs) {
        lastMilestoneAt = atMs;
    }

    /** Dừng đo. Gọi {@link #sample} lần cuối trước đó để số liệu đủ. Trả về báo cáo cuối. */
    synchronized String stop(TimeZone zone, String note) {
        String text = reportLocked(zone, false, note);
        running = false;
        return text;
    }

    synchronized String report(TimeZone zone) {
        return reportLocked(zone, running, null);
    }

    /** Một dòng gọn cho mốc định kỳ. */
    synchronized String compactLine() {
        if (first == null || last == null) return "";
        long elapsed = last.atMs - first.atMs;
        StringBuilder out = new StringBuilder("Mốc ").append(dur(elapsed)).append(": ");
        out.append(pinText(first, last)).append(" | Wi-Fi ").append(mb(sumNetRx(NET_WIFI)));
        out.append(" | 4G ").append(mb(sumNetRx(NET_MOBILE)));
        out.append(" | nền tắt màn ").append(dur(sumState(ST_BG_OFF)));
        if (charged) out.append(" | có sạc");
        return out.toString();
    }

    private String reportLocked(TimeZone zone, boolean live, String note) {
        if (first == null || last == null) return "Chưa có số liệu.";
        long elapsed = last.atMs - first.atMs;
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.US);
        fmt.setTimeZone(zone);
        String from = fmt.format(new Date(startWallMs));
        String to = fmt.format(new Date(startWallMs + elapsed));
        StringBuilder out = new StringBuilder();
        if (live) out.append("ĐANG ĐO từ ").append(from).append(" (").append(dur(elapsed)).append(")");
        else out.append("ĐO ").append(from).append("→").append(to).append(" (").append(dur(elapsed)).append(")");
        if (note != null && !note.isEmpty()) out.append(" - ").append(note);
        out.append('\n').append(pinLine());
        out.append("\nThời gian: Hiện ").append(dur(sumState(ST_SHOWN)));
        out.append(" | Nền màn sáng ").append(dur(sumState(ST_BG_ON)));
        out.append(" | Nền tắt màn ").append(dur(sumState(ST_BG_OFF)));
        out.append(" | Đang phát ").append(dur(playMs));
        out.append("\nData nhận: Wi-Fi ").append(mb(sumNetRx(NET_WIFI)));
        out.append(" | 4G ").append(mb(sumNetRx(NET_MOBILE)));
        long other = sumNetRx(NET_OTHER) + sumNetRx(NET_NONE);
        if (other > 0) out.append(" | Khác ").append(mb(other));
        out.append("\nData gửi: Wi-Fi ").append(mb(sumNetTx(NET_WIFI)));
        out.append(" | 4G ").append(mb(sumNetTx(NET_MOBILE)));
        long otherTx = sumNetTx(NET_OTHER) + sumNetTx(NET_NONE);
        if (otherTx > 0) out.append(" | Khác ").append(mb(otherTx));
        boolean any = false;
        boolean uahKnown = totalUah() > 0;
        for (int st = 0; st < STATES; st++) {
            for (int nt = 0; nt < NETS; nt++) {
                if (ms[st][nt] < MIN_RATE_MS) continue;
                if (!any) out.append("\nMỗi giờ theo từng loại (từ 5 phút trở lên):");
                any = true;
                out.append("\n- ").append(stateName(st)).append(", ").append(netName(nt)).append(", ")
                        .append(dur(ms[st][nt])).append(": nhận ").append(mb(perHour(rx[st][nt], ms[st][nt])))
                        .append("/giờ, gửi ").append(mb(perHour(tx[st][nt], ms[st][nt]))).append("/giờ");
                if (uahKnown) {
                    out.append(", pin ").append(MINUS).append(oneDecimal(perHour(dropUah[st][nt], ms[st][nt]) / 1000.0))
                            .append(" mAh/giờ");
                } else if (first.pct >= 0) {
                    out.append(", pin ").append(MINUS).append(oneDecimal(dropPct[st][nt] * 3_600_000.0 / ms[st][nt]))
                            .append("%/giờ (thô)");
                }
            }
        }
        if (!any) out.append("\nChưa đủ 5 phút ở loại nào để tính mỗi giờ.");
        return out.toString();
    }

    private String pinLine() {
        StringBuilder out = new StringBuilder("Pin: ").append(pinText(first, last));
        if (charged) out.append(" (có sạc giữa chừng, đoạn sạc không tính)");
        return out.toString();
    }

    private String pinText(Sample a, Sample b) {
        if (a.pct < 0 || b.pct < 0) return "không đọc được pin";
        StringBuilder out = new StringBuilder();
        out.append(a.pct).append("%→").append(b.pct).append("%");
        int drop = 0;
        for (int i = 0; i < STATES; i++) for (int j = 0; j < NETS; j++) drop += dropPct[i][j];
        long uah = totalUah();
        out.append(" (").append(MINUS).append(drop).append("%");
        if (uah > 0) out.append(", ").append(MINUS).append(Math.round(uah / 1000.0)).append(" mAh");
        out.append(")");
        return out.toString();
    }

    private long totalUah() {
        long t = 0;
        for (int i = 0; i < STATES; i++) for (int j = 0; j < NETS; j++) t += dropUah[i][j];
        return t;
    }

    private long sumState(int st) {
        long t = 0;
        for (int j = 0; j < NETS; j++) t += ms[st][j];
        return t;
    }

    private long sumNetRx(int nt) {
        long t = 0;
        for (int i = 0; i < STATES; i++) t += rx[i][nt];
        return t;
    }

    private long sumNetTx(int nt) {
        long t = 0;
        for (int i = 0; i < STATES; i++) t += tx[i][nt];
        return t;
    }

    private static int clamp(int v, int size) {
        return v < 0 || v >= size ? 0 : v;
    }

    private static long perHour(long amount, long millis) {
        if (millis <= 0) return 0;
        return Math.round(amount * 3_600_000.0 / millis);
    }

    static String stateName(int st) {
        if (st == ST_SHOWN) return "Đang hiện";
        if (st == ST_BG_ON) return "Nền màn sáng";
        return "Nền tắt màn";
    }

    static String netName(int nt) {
        if (nt == NET_WIFI) return "Wi-Fi";
        if (nt == NET_MOBILE) return "4G";
        if (nt == NET_OTHER) return "mạng khác";
        return "không mạng";
    }

    /** "45 giây", "28 phút", "1 giờ 05 phút". */
    static String dur(long millis) {
        long sec = Math.max(0, millis) / 1000;
        if (sec < 60) return sec + " giây";
        long min = sec / 60;
        if (min < 60) return min + " phút";
        long m = min % 60;
        return (min / 60) + " giờ " + (m < 10 ? "0" : "") + m + " phút";
    }

    /** Số byte thành MB, dấu phẩy thập phân: "0 MB", "<0,1 MB", "21,4 MB", "1151 MB". */
    static String mb(long bytes) {
        if (bytes <= 0) return "0 MB";
        double v = bytes / 1048576.0;
        if (v < 0.05) return "<0,1 MB";
        if (v < 100) return oneDecimal(v) + " MB";
        return Math.round(v) + " MB";
    }

    private static String oneDecimal(double v) {
        long tenths = Math.round(v * 10);
        return (tenths / 10) + "," + (tenths % 10);
    }
}
