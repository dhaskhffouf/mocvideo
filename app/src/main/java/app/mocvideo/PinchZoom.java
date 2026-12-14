package app.mocvideo;

/**
 * Nhận ra cử chỉ hai ngón banh ra hoặc chụm lại như YouTube: mỗi lần chạm hai ngón chỉ báo một lần,
 * khi hệ số thu phóng cộng dồn đủ lớn hoặc đủ nhỏ. Không dùng gì của Android nên kiểm thử được bằng JUnit.
 */
final class PinchZoom {
    static final int NONE = 0;
    /** Banh hai ngón ra: phóng to cho hình lấp đầy màn hình. */
    static final int ZOOM_IN = 1;
    /** Chụm hai ngón lại: thu về vừa khung gốc. */
    static final int ZOOM_OUT = 2;

    static final float DEFAULT_IN = 1.15f;
    static final float DEFAULT_OUT = 0.87f;

    private final float zoomInAt, zoomOutAt;
    private float total = 1f;
    private boolean fired;

    PinchZoom() {
        this(DEFAULT_IN, DEFAULT_OUT);
    }

    PinchZoom(float zoomInAt, float zoomOutAt) {
        this.zoomInAt = zoomInAt;
        this.zoomOutAt = zoomOutAt;
    }

    /** Bắt đầu một lần chạm hai ngón mới. */
    void begin() {
        total = 1f;
        fired = false;
    }

    /** factor: hệ số thu phóng từ lần gọi trước (lớn hơn 1 là banh ra, nhỏ hơn 1 là chụm lại). */
    int onScale(float factor) {
        if (fired || !(factor > 0f)) return NONE;
        total *= factor;
        if (total >= zoomInAt) {
            fired = true;
            return ZOOM_IN;
        }
        if (total <= zoomOutAt) {
            fired = true;
            return ZOOM_OUT;
        }
        return NONE;
    }
}
