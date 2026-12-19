package app.mocvideo;

/**
 * Giữ vị trí xem khi YouTube chèn quảng cáo. Sau khi app bỏ qua quảng cáo, trang có thể tua video chính về mốc bắt đầu
 * của link (&t=…) thay vì tiếp tục chỗ đang xem. Lớp này nhớ vị trí video chính lần gần nhất còn bình thường, và trong
 * một khoảng ngắn sau quảng cáo, nếu vị trí lùi hơn DROP_MS thì báo cho app tua về vị trí đã nhớ (tối đa MAX_TRIES lần).
 * Không làm gì khi người dùng tự tua, khi bật lặp hay khi vị trí đã sát cuối video. Chỉ tính toán, không dùng Android.
 */
final class PositionGuard {
    /** Chỉ canh trong khoảng này kể từ lúc hết quảng cáo. */
    static final long WINDOW_MS = 30000;
    /** Lùi hơn khoảng này so với vị trí đã nhớ thì coi là bị tua nhầm. */
    static final long DROP_MS = 10000;
    /** Hai lần tua lại cách nhau ít nhất khoảng này (cho trang kịp tua). */
    static final long RETRY_MS = 2500;
    /** Vị trí đã nhớ cách cuối video gần hơn khoảng này thì không canh (video sắp hết, lùi có thể là do lặp hay hết video). */
    static final long END_MARGIN_MS = 15000;
    static final int MAX_TRIES = 2;

    static final int NONE = 0;
    /** App cần tua về target() ngay. */
    static final int SEEK = 1;
    /** Đã tua lại MAX_TRIES lần mà vị trí vẫn lùi: ghi một dòng rồi thôi. */
    static final int GAVE_UP = 2;

    private long good = -1;      // vị trí video chính lần gần nhất còn bình thường
    private long beforeAd = -1;  // vị trí ngay trước quảng cáo đang canh
    private long target = -1;
    private long mainDur;        // thời lượng video chính lúc thấy quảng cáo (0 = chưa biết)
    private long adEnd;          // lúc thăm dò đầu tiên không còn quảng cáo (0 = chưa có)
    private long lastTry;
    private int tries;
    private boolean armed;

    /**
     * Vừa thấy quảng cáo: ghi nhớ vị trí trước đó và bắt đầu canh (hai quảng cáo liền nhau giữ vị trí đầu tiên).
     *
     * @param mainDurMs thời lượng video chính đã biết (ms), 0 nếu chưa biết; dùng để bỏ qua lúc phần tử video còn là quảng cáo
     */
    void adSeen(long mainDurMs) {
        if (!armed) {
            armed = true;
            mainDur = mainDurMs;
            beforeAd = good;
            tries = 0;
            lastTry = 0;
        }
        adEnd = 0;
    }

    /** Người dùng tự tua: thôi canh, không ép về vị trí cũ. */
    void userSeek() {
        armed = false;
    }

    /** Video mới hoặc chạy nền: quên hết. */
    void reset() {
        armed = false;
        good = -1;
        beforeAd = -1;
        target = -1;
        mainDur = 0;
        adEnd = 0;
        tries = 0;
        lastTry = 0;
    }

    /**
     * Gọi mỗi lần thăm dò thấy video chính (không phải quảng cáo).
     *
     * @param cur vị trí hiện tại (ms), 0 hoặc nhỏ hơn nghĩa là chưa biết
     * @param dur thời lượng (ms), 0 nếu chưa biết
     * @param loop đang bật lặp video
     */
    int observe(long now, long cur, long dur, boolean loop) {
        if (cur <= 0) return NONE;
        if (!armed) {
            good = cur;
            return NONE;
        }
        if (mainDur > 0 && dur > 0 && Math.abs(dur - mainDur) > 1500) return NONE; // vẫn là video quảng cáo, chưa phải video chính
        if (adEnd == 0) adEnd = now;
        if (now - adEnd > WINDOW_MS || good < 0) {
            armed = false;
            good = cur;
            return NONE;
        }
        if (cur >= good - DROP_MS) {
            if (tries > 0) armed = false; // tua lại đã có tác dụng
            good = cur;
            return NONE;
        }
        if (loop || (dur > 0 && good > dur - END_MARGIN_MS)) {
            armed = false;
            good = cur;
            return NONE;
        }
        if (tries >= MAX_TRIES) {
            if (now - lastTry < RETRY_MS) return NONE;
            armed = false;
            good = cur;
            return GAVE_UP;
        }
        if (tries > 0 && now - lastTry < RETRY_MS) return NONE;
        tries++;
        lastTry = now;
        target = good;
        return SEEK;
    }

    /** Vị trí cần tua về khi observe trả SEEK. */
    long target() {
        return target;
    }

    /** Số lần đã tua lại trong lần quảng cáo này. */
    int tries() {
        return tries;
    }

    /** Vị trí video ngay trước quảng cáo gần nhất (-1 nếu không biết). */
    long beforeAd() {
        return beforeAd;
    }
}
