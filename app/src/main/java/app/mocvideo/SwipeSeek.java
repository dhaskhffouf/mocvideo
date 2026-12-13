package app.mocvideo;

/**
 * Tính toán cho cử chỉ vuốt ngang trên khung video để tua: vuốt hết chiều ngang khung tương đương
 * {@link #FULL_WIDTH_MS}. Không dùng gì của Android nên kiểm thử được bằng JUnit.
 */
final class SwipeSeek {
    /** Vuốt hết chiều ngang khung video thì tua 2 phút (vuốt ngắn tua mịn, vuốt dài tua xa). */
    static final long FULL_WIDTH_MS = 120000L;

    private SwipeSeek() {
    }

    /** Cú kéo bắt đầu là vuốt ngang: đã quá ngưỡng chạm và lệch ngang nhiều hơn lệch dọc. */
    static boolean isHorizontalStart(float dx, float dy, float slop) {
        float ax = Math.abs(dx);
        return ax > slop && ax > Math.abs(dy);
    }

    /**
     * Vị trí sẽ tua tới (ms) khi ngón đã kéo dx điểm ảnh từ lúc chạm xuống. Làm tròn tới giây,
     * không vượt ngoài 0 và hết video (durationMs <= 0 nghĩa là chưa biết độ dài thì chỉ chặn ở 0).
     */
    static long targetMs(long startMs, float dxPx, int widthPx, long durationMs) {
        if (widthPx <= 0) return Math.max(0, startMs);
        long deltaSeconds = Math.round(dxPx / widthPx * FULL_WIDTH_MS / 1000f);
        long target = startMs + deltaSeconds * 1000L;
        if (durationMs > 0 && target > durationMs) target = durationMs;
        return Math.max(0, target);
    }

    /** Dòng hiện lúc đang vuốt, ví dụ "12:34 (+0:35)" hoặc "11:59 (-0:20)". */
    static String hint(long startMs, long targetMs) {
        long delta = targetMs - startMs;
        long seconds = Math.round(Math.abs(delta) / 1000f);
        return clock(targetMs) + " (" + (delta < 0 ? "-" : "+") + clock(seconds * 1000L) + ")";
    }

    /** m:ss, hoặc h:mm:ss từ một giờ trở lên (cùng kiểu với đồng hồ của trình phát). */
    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = s % 3600 / 60;
        String sec = (s % 60 < 10 ? "0" : "") + s % 60;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + sec : m + ":" + sec;
    }
}
