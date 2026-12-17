package app.mocvideo;

/**
 * Thông số bộ đệm của trình phát Facebook (ExoPlayer). Đệm trước nhiều khi mạng còn chạy được để che những lúc kết
 * nối bị treo vài chục giây (mạng công ty, Wi-Fi chập chờn). Máy ít RAM thì đệm ít hơn để không hết bộ nhớ: bộ đệm
 * nằm trong RAM của app.
 *
 * <p>Quy tắc của {@code DefaultLoadControl.Builder#setBufferDurationsMs}: sai là app sập ngay lúc mở, nên mọi mức
 * ở đây có test kiểm tra ({@code PlayBufferTest}).
 * <ul>
 *   <li>{@code minMs >= forPlaybackMs} và {@code minMs >= afterRebufferMs}</li>
 *   <li>{@code maxMs >= minMs}</li>
 * </ul>
 */
final class PlayBuffer {

    private PlayBuffer() {
    }

    /** Đủ chừng này đệm thì bắt đầu phát (như trước đây). */
    static final int FOR_PLAYBACK_MS = 1500;

    /** Sau khi đứng hình, đủ chừng này đệm thì phát tiếp (như trước đây). */
    static final int AFTER_REBUFFER_MS = 3000;

    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;

    /** Ngưỡng RAM vật lý. Máy báo RAM hơi thấp hơn số trên hộp (máy 8 GB báo ~7,4 GB) nên ngưỡng chừa chỗ. */
    static final long TOP_RAM = 7 * GIB;
    static final long HIGH_RAM = (long) (5.5 * GIB);
    static final long MID_RAM = (long) (3.5 * GIB);

    /** Bộ đệm không chiếm quá 1/{@value} giới hạn bộ nhớ app được cấp. */
    static final int HEAP_SHARE = 3;

    /** Trần dung lượng không bao giờ thấp hơn mức này, kể cả khi giới hạn bộ nhớ app rất nhỏ. */
    static final long MIN_CAP_BYTES = 8 * MIB;

    /** Một bộ thông số cho {@code DefaultLoadControl}. */
    static final class Config {
        /** Còn đệm dưới mức này thì nạp tiếp. */
        final int minMs;
        /** Đệm tối đa bấy nhiêu phía trước vị trí đang xem. */
        final int maxMs;
        /** Trần dung lượng RAM cho bộ đệm; video nét cao chạm trần này trước khi đủ {@link #maxMs}. */
        final int maxBytes;

        Config(int minMs, int maxMs, long maxBytes) {
            this.minMs = minMs;
            this.maxMs = maxMs;
            this.maxBytes = (int) maxBytes;
        }
    }

    /**
     * Chọn thông số theo máy.
     *
     * @param totalRamBytes  RAM vật lý (0 hoặc âm là không biết: coi như máy yếu)
     * @param appHeapBytes   giới hạn bộ nhớ app được cấp (0 hoặc âm là không biết: không giới hạn thêm)
     * @param lowRamDevice   Android đánh dấu đây là máy RAM thấp
     */
    static Config forDevice(long totalRamBytes, long appHeapBytes, boolean lowRamDevice) {
        int minMs;
        int maxMs;
        long bytes;
        if (lowRamDevice || totalRamBytes < MID_RAM) {
            minMs = 15000; // như trước đây
            maxMs = 50000;
            bytes = 24 * MIB;
        } else if (totalRamBytes < HIGH_RAM) {
            maxMs = 2 * 60 * 1000;
            minMs = maxMs - 30 * 1000;
            bytes = 48 * MIB;
        } else if (totalRamBytes < TOP_RAM) {
            maxMs = 3 * 60 * 1000;
            minMs = maxMs - 30 * 1000;
            bytes = 72 * MIB;
        } else {
            maxMs = 5 * 60 * 1000;
            minMs = maxMs - 30 * 1000;
            bytes = 96 * MIB;
        }
        if (appHeapBytes > 0) {
            bytes = Math.min(bytes, Math.max(MIN_CAP_BYTES, appHeapBytes / HEAP_SHARE));
        }
        return new Config(minMs, maxMs, bytes);
    }
}
