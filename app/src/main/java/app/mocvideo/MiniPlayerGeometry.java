package app.mocvideo;

/**
 * Tính cho khung xem thu nhỏ (vuốt xuống để video thu nhỏ thành khung nổi như app YouTube): cỡ khung theo tỉ lệ video,
 * và ý nghĩa của cú vuốt dọc ở giữa khung video. Không dùng Android nên kiểm thử được.
 */
final class MiniPlayerGeometry {
    private MiniPlayerGeometry() {
    }

    /** Cạnh dài của khung nhỏ, đơn vị dp: video ngang rộng 200dp, video dọc cao 200dp. */
    static final int LONG_SIDE_DP = 200;
    /** Khung không hẹp hơn mức này, để vẫn thấy nút tạm dừng và nút đóng. */
    static final int MIN_SIDE_DP = 96;
    /** Khung không thấp hơn mức này khi video quá dẹt. */
    static final int MIN_HEIGHT_DP = 80;
    /** Vuốt dọc ít nhất chừng này (dp) mới tính là một cú vuốt. */
    static final int SWIPE_DP = 30;

    static final int NONE = 0;
    static final int FULLSCREEN = 1;
    static final int EXIT_FULLSCREEN = 2;
    static final int MINIMIZE = 3;

    /** Cỡ khung nhỏ {rộng, cao} theo dp. Chưa biết cỡ video (0) thì coi là 16:9. */
    static int[] sizeDp(int videoWidth, int videoHeight) {
        if (videoWidth <= 0 || videoHeight <= 0) {
            videoWidth = 16;
            videoHeight = 9;
        }
        int w;
        int h;
        if (videoHeight > videoWidth) {
            h = LONG_SIDE_DP;
            w = Math.max(MIN_SIDE_DP, Math.round(h * (float) videoWidth / videoHeight));
        } else {
            w = LONG_SIDE_DP;
            h = Math.max(MIN_HEIGHT_DP, Math.round(w * (float) videoHeight / videoWidth));
        }
        return new int[]{w, h};
    }

    /** Điểm chạm có nằm ở giữa khung (30% đến 70% chiều ngang); hai bên là độ sáng và âm lượng. */
    static boolean isMiddleZone(float x, float width) {
        return x >= width * 0.3f && x <= width * 0.7f;
    }

    /**
     * Cú vuốt dọc vừa nhả tay ở giữa khung video. upDyPx dương là vuốt lên, âm là vuốt xuống (tính bằng px).
     * Đang xem dọc: vuốt lên thì toàn màn hình, vuốt xuống thì thu nhỏ thành khung nổi.
     * Đang toàn màn hình: vuốt xuống thì về xem dọc (vuốt thêm lần nữa mới thu nhỏ).
     */
    static int swipeAction(boolean fullscreen, boolean mini, float startX, float width, float upDyPx, float dpPx) {
        if (mini || !isMiddleZone(startX, width)) return NONE;
        float threshold = SWIPE_DP * dpPx;
        if (upDyPx > threshold) return fullscreen ? NONE : FULLSCREEN;
        if (upDyPx < -threshold) return fullscreen ? EXIT_FULLSCREEN : MINIMIZE;
        return NONE;
    }
}
