package app.mocvideo;

/**
 * Chọn hướng màn hình khi xem toàn màn hình theo hình dạng video: video dọc giữ màn dọc, video ngang xoay ngang.
 * Không dùng Android nên kiểm thử được; MainActivity đổi kết quả thành hằng của ActivityInfo.
 */
final class FullscreenOrientation {
    private FullscreenOrientation() {
    }

    /** Giữ màn hình dọc. */
    static final int PORTRAIT = 1;
    /** Xoay ngang (cả hai chiều ngang). */
    static final int LANDSCAPE = 2;

    /** Video phải cao hơn rộng chừng này lần mới tính là video dọc, để video gần vuông vẫn xoay ngang. */
    static final float PORTRAIT_RATIO = 1.05f;

    /**
     * Hướng cho video có kích thước cho trước. Chưa biết kích thước (0 hoặc âm) thì coi là video ngang, vì đa số video
     * là ngang; có kích thước rồi thì gọi lại để đổi nếu cần.
     */
    static int forVideo(int width, int height) {
        if (width <= 0 || height <= 0) return LANDSCAPE;
        return height > width * PORTRAIT_RATIO ? PORTRAIT : LANDSCAPE;
    }
}
