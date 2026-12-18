package app.mocvideo;

/**
 * Sau khi app bỏ qua quảng cáo YouTube, trang thường để video chính ở trạng thái dừng (đen, nút ▶) và không tự
 * phát tiếp. Lớp này quyết định khi nào app nên tự bấm phát lại: chỉ khi người dùng không chủ động dừng,
 * trong một khoảng ngắn sau quảng cáo cuối cùng, tối đa vài lần và cách nhau một chút. Chỉ tính toán, không dùng Android.
 */
final class AdResume {
    /** Chỉ tự phát lại trong khoảng này kể từ lần cuối thấy quảng cáo. */
    static final long WINDOW_MS = 8000;
    /** Hai lần thử phát lại cách nhau ít nhất khoảng này. */
    static final long RETRY_MS = 1200;
    static final int MAX_TRIES = 4;

    private boolean pending;
    private long lastAdAt;
    private long lastTryAt = -1;
    private int tries;

    /** Đang thấy quảng cáo (gọi mỗi lần hỏi trạng thái mà trang còn quảng cáo): bắt đầu hoặc kéo dài việc chờ. */
    void adSeen(long nowMs) {
        pending = true;
        lastAdAt = nowMs;
        lastTryAt = -1;
        tries = 0;
    }

    /** Video mới hoặc trang mới: bỏ việc đang chờ. */
    void reset() {
        pending = false;
        lastAdAt = 0;
        lastTryAt = -1;
        tries = 0;
    }

    /**
     * Gọi mỗi lần hỏi trạng thái mà trang không còn quảng cáo.
     *
     * @return true nếu app nên bấm phát lại video ngay lúc này
     */
    boolean shouldResume(long nowMs, boolean paused, boolean userPaused) {
        if (!pending) return false;
        if (!paused || userPaused || nowMs - lastAdAt > WINDOW_MS || tries >= MAX_TRIES) {
            pending = false;
            return false;
        }
        if (lastTryAt >= 0 && nowMs - lastTryAt < RETRY_MS) return false;
        tries++;
        lastTryAt = nowMs;
        return true;
    }
}
