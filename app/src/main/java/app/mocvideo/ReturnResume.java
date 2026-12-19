package app.mocvideo;

/**
 * Bản thử: khi người dùng quay lại app sau lúc video YouTube chạy nền, đôi khi video bị dừng ngay sau đó mà không ai bấm
 * (log bản 18: dừng, readyState tụt từ 4 xuống 1, người dùng phải bấm phát lại sau vài giây). Lớp này quyết định khi nào app
 * nên tự bấm phát lại: chỉ trong một khoảng ngắn kể từ lúc quay lại, chỉ khi người dùng không chủ động dừng, không phải cuối
 * video, tối đa vài lần và cách nhau một chút. Nếu video không tự dừng thì lớp này không làm gì. Chỉ tính toán, không dùng Android.
 */
final class ReturnResume {
    /** Chỉ tự phát lại trong khoảng này kể từ lúc quay lại app. */
    static final long WINDOW_MS = 8000;
    /** Hai lần thử phát lại cách nhau ít nhất khoảng này. */
    static final long RETRY_MS = 1500;
    static final int MAX_TRIES = 2;

    private boolean armed;
    private long armedAt;
    private long pausedSince = -1;
    private long lastTryAt = -1;
    private int tries;

    /** Vừa quay lại app lúc video đang chạy nền và không do người dùng dừng: bắt đầu canh chừng. */
    void arm(long nowMs) {
        armed = true;
        armedAt = nowMs;
        pausedSince = -1;
        lastTryAt = -1;
        tries = 0;
    }

    /** Video mới, trang mới hoặc người dùng đã dừng: thôi canh chừng. */
    void reset() {
        armed = false;
        pausedSince = -1;
        lastTryAt = -1;
        tries = 0;
    }

    boolean armed() {
        return armed;
    }

    /** Số lần đã tự bấm phát lại trong lần canh chừng này. */
    int tries() {
        return tries;
    }

    /** Đã bao lâu (ms) kể từ lúc quay lại app. */
    long sinceArmedMs(long nowMs) {
        return armed ? Math.max(0, nowMs - armedAt) : 0;
    }

    /** Video đã dừng bao lâu (ms) tính từ lần đầu thấy dừng sau khi quay lại; 0 nếu chưa thấy dừng. */
    long pausedForMs(long nowMs) {
        return pausedSince < 0 ? 0 : Math.max(0, nowMs - pausedSince);
    }

    /**
     * Gọi mỗi lần hỏi trạng thái (khi trang không có quảng cáo).
     *
     * @param atEnd video đã gần hết (dừng ở cuối là bình thường)
     * @return true nếu app nên bấm phát lại video ngay lúc này
     */
    boolean shouldResume(long nowMs, boolean paused, boolean userPaused, boolean atEnd) {
        if (!armed) return false;
        if (userPaused || atEnd || nowMs - armedAt > WINDOW_MS || tries >= MAX_TRIES) {
            armed = false;
            return false;
        }
        if (!paused) {
            pausedSince = -1; // đang chạy: chờ xem có dừng trong khoảng canh chừng không
            return false;
        }
        if (pausedSince < 0) pausedSince = nowMs;
        if (lastTryAt >= 0 && nowMs - lastTryAt < RETRY_MS) return false;
        tries++;
        lastTryAt = nowMs;
        return true;
    }
}
