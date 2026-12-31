package app.mocvideo;

/**
 * Khi nào các nút nổi trên khung video (nút giữa, công tắc tự phát, hàng điều khiển toàn màn hình) được tự ẩn. Không dùng
 * Android nên kiểm thử được.
 */
final class ControlsHide {
    private ControlsHide() {
    }

    /** Sau chừng này mili giây kể từ lúc hiện thì ẩn. */
    static final long DELAY_MS = 2000;

    /**
     * Tới giờ ẩn: ẩn khi video đã sẵn sàng, đang phát (hoặc đang đệm giữa chừng lúc đang phát: {@code playingIntent}),
     * người dùng không đang kéo thanh tua và bảng danh sách tập không mở. Video đã tạm dừng thì giữ nút hiện.
     */
    static boolean shouldHide(boolean ready, boolean playingNow, boolean playingIntent, boolean dragging,
                              boolean episodesOpen) {
        return ready && (playingNow || playingIntent) && !dragging && !episodesOpen;
    }

    /**
     * Đổi trạng thái phát mà các nút đang hiện thì phải hẹn giờ ẩn: lúc video vừa sẵn sàng nút hiện ra khi chưa phát nên
     * chưa hẹn giờ, tới khi bắt đầu phát mà không hẹn thì nút nằm đó mãi.
     */
    static boolean scheduleOnStateChange(boolean wasPlaying, boolean isPlaying, boolean overlayVisible) {
        return isPlaying && !wasPlaying && overlayVisible;
    }
}
