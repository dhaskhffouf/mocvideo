package app.mocvideo;

/**
 * Cổng cho việc quét tập kế: video phải tải và chạy trước, quét tập kế (vài lần gọi mạng) chỉ bắt đầu sau đó,
 * để hai việc không tranh băng thông khi mạng yếu. Mỗi video (đánh số bằng {@code seq}) được quét đúng một lần.
 *
 * <p>Quy trình: {@link #arm} khi mở video, {@link #videoReady} khi video đã chạy được (trả về số mili giây còn phải
 * đợi), {@link #due} khi hết thời gian đợi (true là bắt đầu quét). Video bị lỗi phát thì {@link #videoFailed}
 * cho quét ngay vì lúc đó video không còn dùng mạng. Gọi với {@code seq} của video cũ thì bị bỏ qua.
 */
final class RelatedGate {
    /** Từ lúc video chạy được đến lúc bắt đầu quét: để video đệm thêm một đoạn trước. */
    static final long DELAY_AFTER_READY_MS = 8000;

    private static final int IDLE = 0, WAITING_VIDEO = 1, WAITING_DELAY = 2;

    private int state = IDLE;
    private int armedSeq = -1;

    /** Video mới đang mở: đợi nó chạy rồi mới quét. Lần chờ của video trước (nếu còn) bị bỏ. */
    void arm(int seq) {
        state = WAITING_VIDEO;
        armedSeq = seq;
    }

    /** Hủy lần chờ đang có (đổi video, hay không cần quét kiểu chờ nữa). */
    void cancel() {
        state = IDLE;
        armedSeq = -1;
    }

    /** Đang chờ (chưa bắt đầu quét) cho video {@code seq}. */
    boolean isWaiting(int seq) {
        return state != IDLE && armedSeq == seq;
    }

    /**
     * Video đã chạy được. Trả về số mili giây phải đợi rồi mới hỏi {@link #due}, hoặc -1 nếu không có gì để làm
     * (video khác, chưa cài cổng, hay đã hẹn giờ rồi).
     */
    long videoReady(int seq) {
        if (state != WAITING_VIDEO || armedSeq != seq) return -1;
        state = WAITING_DELAY;
        return DELAY_AFTER_READY_MS;
    }

    /** Video không phát được: true nếu cần quét ngay (chỉ một lần). */
    boolean videoFailed(int seq) {
        if (state == IDLE || armedSeq != seq) return false;
        cancel();
        return true;
    }

    /** Hết thời gian đợi: true nếu bây giờ phải bắt đầu quét (chỉ một lần). */
    boolean due(int seq) {
        if (state != WAITING_DELAY || armedSeq != seq) return false;
        cancel();
        return true;
    }
}
