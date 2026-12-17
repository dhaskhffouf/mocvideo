package app.mocvideo;

/**
 * Thông số bộ đệm của trình phát Facebook (ExoPlayer). Đệm trước nhiều khi mạng còn chạy được để che những lúc kết
 * nối bị treo vài chục giây (mạng công ty, Wi-Fi chập chờn).
 *
 * <p>Quy tắc của {@code DefaultLoadControl.Builder#setBufferDurationsMs}: sai là app sập ngay lúc mở, nên các giá trị
 * ở đây có test kiểm tra ({@code PlayBufferTest}).
 * <ul>
 *   <li>{@code MIN_MS >= FOR_PLAYBACK_MS} và {@code MIN_MS >= AFTER_REBUFFER_MS}</li>
 *   <li>{@code MAX_MS >= MIN_MS}</li>
 * </ul>
 */
final class PlayBuffer {

    private PlayBuffer() {
    }

    /** Đệm tối đa bấy nhiêu mili giây phía trước vị trí đang xem (5 phút). */
    static final int MAX_MS = 5 * 60 * 1000;

    /**
     * Còn đệm dưới mức này thì nạp tiếp. Đặt sát mức tối đa để bộ đệm luôn gần đầy khi mạng chạy được: lúc kết nối
     * treo thì phần đệm còn lại là phần dự trữ.
     */
    static final int MIN_MS = MAX_MS - 30 * 1000;

    /** Đủ chừng này đệm thì bắt đầu phát (như trước đây). */
    static final int FOR_PLAYBACK_MS = 1500;

    /** Sau khi đứng hình, đủ chừng này đệm thì phát tiếp (như trước đây). */
    static final int AFTER_REBUFFER_MS = 3000;

    /**
     * Trần dung lượng RAM cho bộ đệm (ExoPlayer giữ phần đệm trong bộ nhớ của app). Video nét cao như 1080p chạm trần
     * này trước khi đủ {@link #MAX_MS}, nên đệm ít phút hơn.
     */
    static final int MAX_BYTES = 96 * 1024 * 1024;
}
