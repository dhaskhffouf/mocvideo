package app.mocvideo;

/**
 * Tự dừng khi ngủ quên: video phát liên tục (cộng dồn) đủ số phút đã đặt mà không ai chạm vào app thì báo trước
 * {@link #GRACE_MS} rồi dừng. Lớp này chỉ tính giờ và trả sự kiện; việc hiện thẻ nhắc, thông báo, nhỏ dần âm lượng
 * và dừng video do MainActivity làm.
 *
 * <p>Cách đếm: chỉ cộng giờ của những đoạn video đang phát từ đầu đến cuối đoạn. Video dừng (đệm, cuộc gọi, hết tập
 * rồi chuyển tập) thì tạm ngừng đếm, phát lại đếm tiếp, không về 0. {@link #touch()} (chạm màn hình, phím, nút trên
 * thông báo hoặc tai nghe) thì về 0.
 */
final class IdleStop {

    static final int DEFAULT_MINUTES = 90;
    static final int MIN_MINUTES = 1;
    static final int MAX_MINUTES = 600;
    /** Các mức chọn nhanh trong màn hình Cài đặt (phút). */
    static final int[] CHOICES = {30, 45, 60, 90, 120};

    /** Báo trước bao lâu thì dừng. */
    static final long GRACE_MS = 60_000L;
    /** Âm lượng nhỏ dần trong khoảng cuối này của thời gian báo trước. */
    static final long FADE_MS = 30_000L;
    /** Mỗi lần kiểm tra chỉ cộng tối đa chừng này (máy bị treo giờ hay đồng hồ nhảy thì không cộng lố). */
    static final long MAX_STEP_MS = 30_000L;
    /** Đang báo mà video dừng quá lâu chừng này (không phải do bấm) thì thôi báo. */
    static final long PAUSE_TOLERANCE_MS = 15_000L;

    /** Sự kiện {@link #tick} trả về. */
    static final int NONE = 0, WARN = 1, STOP = 2, CANCEL = 3;

    private long limitMs;
    private long playedMs;
    private long lastNow = -1;
    private boolean lastPlaying;
    private boolean warning;
    private long graceLeftMs;
    private long stalledMs;

    IdleStop(int minutes) {
        setMinutes(minutes);
    }

    /** Đặt số phút (0 hoặc âm: tắt). Số quá lớn bị cắt về {@link #MAX_MINUTES}. Đặt lại toàn bộ bộ đếm. */
    void setMinutes(int minutes) {
        limitMs = minutes <= 0 ? 0 : clampMinutes(minutes) * 60_000L;
        playedMs = 0;
        lastNow = -1;
        lastPlaying = false;
        warning = false;
        graceLeftMs = 0;
        stalledMs = 0;
    }

    boolean enabled() {
        return limitMs > 0;
    }

    static int clampMinutes(int minutes) {
        return Math.max(MIN_MINUTES, Math.min(MAX_MINUTES, minutes));
    }

    /** Số phút người dùng nhập; -1 nếu không phải số nguyên từ 1 đến 600. */
    static int parseMinutes(String text) {
        if (text == null) return -1;
        String s = text.trim();
        if (s.isEmpty() || s.length() > 4) return -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return -1;
        }
        int value = Integer.parseInt(s);
        return value >= MIN_MINUTES && value <= MAX_MINUTES ? value : -1;
    }

    /**
     * Có tương tác của người dùng: về 0 và bỏ báo trước nếu đang báo.
     *
     * @return true nếu vừa bỏ một lần báo trước (để tắt thẻ nhắc, thông báo, trả âm lượng)
     */
    boolean touch() {
        boolean wasWarning = warning;
        playedMs = 0;
        warning = false;
        graceLeftMs = 0;
        stalledMs = 0;
        return wasWarning;
    }

    /**
     * Gọi đều đặn (xem {@link #delayMs()}).
     *
     * @param nowMs   đồng hồ chạy liên tục, ví dụ SystemClock.elapsedRealtime()
     * @param playing video đang phát thật sự
     * @return {@link #NONE}, {@link #WARN} (vừa bắt đầu báo trước), {@link #STOP} (hết báo trước, hãy dừng video)
     * hoặc {@link #CANCEL} (đang báo mà video đã dừng lâu, thôi báo)
     */
    int tick(long nowMs, boolean playing) {
        long delta = lastNow < 0 ? 0 : Math.max(0, Math.min(nowMs - lastNow, MAX_STEP_MS));
        boolean counted = playing && lastPlaying; // đoạn vừa qua video phát từ đầu tới cuối đoạn
        lastNow = nowMs;
        lastPlaying = playing;
        if (limitMs <= 0) return NONE;

        if (warning) {
            if (counted) {
                graceLeftMs -= delta;
                stalledMs = 0;
            } else if (!playing) {
                stalledMs += delta;
                if (stalledMs >= PAUSE_TOLERANCE_MS) {
                    warning = false;
                    graceLeftMs = 0;
                    stalledMs = 0;
                    return CANCEL; // giờ đã cộng dồn vẫn giữ, phát lại là báo lại ngay
                }
            } else {
                stalledMs = 0;
            }
            if (graceLeftMs <= 0) {
                warning = false;
                graceLeftMs = 0;
                playedMs = 0;
                return STOP;
            }
            return NONE;
        }

        if (counted) playedMs += delta;
        if (playedMs >= limitMs) {
            warning = true;
            graceLeftMs = GRACE_MS;
            stalledMs = 0;
            return WARN;
        }
        return NONE;
    }

    boolean warning() {
        return warning;
    }

    long playedMs() {
        return playedMs;
    }

    long graceLeftMs() {
        return warning ? Math.max(0, graceLeftMs) : 0;
    }

    /** Số giây còn lại để hiện trên thẻ nhắc, làm tròn lên. */
    int secondsLeft() {
        return (int) ((graceLeftMs() + 999) / 1000);
    }

    /** Hệ số âm lượng: 1 bình thường, nhỏ dần về 0 trong {@link #FADE_MS} cuối của thời gian báo trước. */
    float volumeFactor() {
        if (!warning || graceLeftMs >= FADE_MS) return 1f;
        return Math.max(0f, graceLeftMs / (float) FADE_MS);
    }

    /** Bao lâu nữa nên gọi {@link #tick} lần sau. */
    long delayMs() {
        if (!warning) return 5000;
        return graceLeftMs <= FADE_MS ? 500 : 1000;
    }
}
