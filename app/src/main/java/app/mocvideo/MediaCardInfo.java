package app.mocvideo;

/**
 * Thông tin gửi cho thẻ điều khiển phát nhạc của hệ thống (màn hình khóa, thanh thông báo, tai nghe):
 * đang phát hay dừng, vị trí, thời lượng, tốc độ, nguồn. Chỉ tính toán, không dùng Android, để kiểm thử được.
 */
final class MediaCardInfo {
    /** Khi đang phát, thẻ được làm mới lại mỗi khoảng này để tự sửa nếu bị lệch. */
    static final long REFRESH_MS = 5000;

    final boolean playing;
    final long positionMs;
    /** Thời lượng; -1 nếu chưa biết (thẻ sẽ không cho tua). */
    final long durationMs;
    /** Tốc độ gửi cho hệ thống: đang phát thì là tốc độ thật, đang dừng thì 0 (hệ thống không tự cộng thêm thời gian). */
    final float speed;
    final String source;

    private MediaCardInfo(boolean playing, long positionMs, long durationMs, float speed, String source) {
        this.playing = playing;
        this.positionMs = positionMs;
        this.durationMs = durationMs;
        this.speed = speed;
        this.source = source;
    }

    static MediaCardInfo of(boolean playing, long positionMs, long liveDurationMs, long savedDurationMs,
                            float speed, boolean youtube) {
        long duration = duration(liveDurationMs, savedDurationMs);
        return new MediaCardInfo(playing, clamp(positionMs, duration), duration, playing ? speed(speed) : 0f,
                source(youtube));
    }

    /** Thời lượng đang đọc được từ trình phát; chưa có thì dùng thời lượng đã lưu; không có nữa thì -1. */
    static long duration(long liveMs, long savedMs) {
        if (liveMs > 0) return liveMs;
        if (savedMs > 0) return savedMs;
        return -1;
    }

    /** Đưa vị trí về trong khoảng 0 đến thời lượng (thời lượng chưa biết thì chỉ chặn số âm). */
    static long clamp(long positionMs, long durationMs) {
        if (positionMs < 0) return 0;
        if (durationMs > 0 && positionMs > durationMs) return durationMs;
        return positionMs;
    }

    /** Tốc độ hợp lệ phải lớn hơn 0; không thì coi là 1x. */
    static float speed(float s) {
        if (Float.isNaN(s) || Float.isInfinite(s) || s <= 0f) return 1f;
        return s;
    }

    static String source(boolean youtube) {
        return youtube ? "YouTube" : "Facebook";
    }

    /** Đã đến lúc làm mới thẻ chưa? Chưa làm lần nào (last âm) hoặc đồng hồ chạy lùi thì làm ngay. */
    static boolean refreshDue(long nowMs, long lastMs, long intervalMs) {
        if (lastMs < 0 || nowMs < lastMs) return true;
        return nowMs - lastMs >= intervalMs;
    }

    /**
     * Mức thu nhỏ khi giải mã ảnh bìa (lũy thừa của 2): ảnh vẫn giữ cạnh dài tối thiểu {@code maxEdge},
     * không phóng to ảnh nhỏ.
     */
    static int sampleSize(int width, int height, int maxEdge) {
        int longest = Math.max(width, height);
        int size = 1;
        if (maxEdge <= 0) return size;
        while (longest / (size * 2) >= maxEdge) size *= 2;
        return size;
    }
}
