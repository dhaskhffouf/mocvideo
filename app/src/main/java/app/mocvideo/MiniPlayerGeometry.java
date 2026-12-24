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
     * Cú vuốt dọc vừa nhả tay trên khung video. upDyPx dương là vuốt lên, âm là vuốt xuống (tính bằng px).
     * Đang xem dọc: vuốt lên thì toàn màn hình, vuốt xuống thì thu nhỏ thành khung nổi.
     * Đang toàn màn hình: vuốt xuống thì về xem dọc (vuốt thêm lần nữa mới thu nhỏ).
     */
    static int swipeAction(boolean fullscreen, boolean mini, float startX, float width, float upDyPx, float dpPx) {
        // Xem dọc: vuốt ở đâu cũng được (hai bên không có chỉnh sáng, âm lượng). Toàn màn hình: chỉ vùng giữa, hai bên là sáng và âm lượng.
        if (mini || (fullscreen && !isMiddleZone(startX, width))) return NONE;
        float threshold = SWIPE_DP * dpPx;
        if (upDyPx > threshold) return fullscreen ? NONE : FULLSCREEN;
        if (upDyPx < -threshold) return fullscreen ? EXIT_FULLSCREEN : MINIMIZE;
        return NONE;
    }

    /** Quãng kéo xuống ngắn nhất (dp) để khung đi hết đường, phòng khi màn quá thấp. */
    static final int MIN_RANGE_DP = 120;
    /** Kéo được chừng này (0..1) quãng đường thì nhả tay là thu nhỏ luôn. */
    static final float COMMIT_PROGRESS = 0.33f;
    /** Hất xuống nhanh hơn mức này (dp mỗi giây) thì nhả tay cũng thu nhỏ, dù kéo chưa xa. */
    static final int FLICK_DP_PER_S = 700;

    /**
     * Quãng ngón phải kéo để khung đi hết đường: bằng đúng quãng mép trên khung video phải dời xuống tới khung nhỏ,
     * nên khung đi bao nhiêu thì ngón đi bấy nhiêu (1:1).
     */
    static float dragRange(float stageTopPx, float miniTopPx, float dpPx) {
        return Math.max(MIN_RANGE_DP * dpPx, miniTopPx - stageTopPx);
    }

    /** Tiến độ 0..1 của cú kéo xuống; downPx là quãng ngón đã kéo xuống (âm là kéo ngược lên). */
    static float dragProgress(float downPx, float rangePx) {
        if (rangePx <= 0f || downPx <= 0f) return 0f;
        return Math.min(1f, downPx / rangePx);
    }

    /** Nhả tay: thu nhỏ hẳn hay bật về lại. velDownPxPerS dương là đang đi xuống. */
    static boolean shouldCommit(float downPx, float rangePx, float velDownPxPerS, float dpPx) {
        if (dragProgress(downPx, rangePx) >= COMMIT_PROGRESS) return true;
        return downPx >= SWIPE_DP * dpPx && velDownPxPerS >= FLICK_DP_PER_S * dpPx;
    }

    /**
     * Khung video chạy từ chỗ cũ (p = 0) tới khung nhỏ (p = 1), pivot ở góc trên trái của khung video.
     * Trả {scaleX, scaleY, translationX, translationY}, nội suy tuyến tính theo p.
     */
    static float[] stageTransform(float p, float stageLeft, float stageTop, float stageW, float stageH,
                                  float miniLeft, float miniTop, float miniW, float miniH) {
        if (stageW <= 0f || stageH <= 0f) return new float[]{1f, 1f, 0f, 0f};
        float q = Math.max(0f, Math.min(1f, p));
        float sx = 1f + q * (miniW / stageW - 1f);
        float sy = 1f + q * (miniH / stageH - 1f);
        return new float[]{sx, sy, q * (miniLeft - stageLeft), q * (miniTop - stageTop)};
    }
}
