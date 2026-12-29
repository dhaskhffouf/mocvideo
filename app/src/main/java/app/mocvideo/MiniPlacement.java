package app.mocvideo;

/**
 * Vị trí khung xem thu nhỏ khi người dùng kéo: giữ khung trong màn hình, hít vào mép trái hoặc phải gần nhất, nhớ độ cao
 * theo tỉ lệ để xoay màn hình vẫn hợp lý. Mọi số là px, tọa độ góc trên trái của khung trong khung chứa. Không dùng
 * Android nên kiểm thử được.
 */
final class MiniPlacement {
    private MiniPlacement() {
    }

    /** Cách mép trái/phải khi đã hít vào, đơn vị dp. */
    static final int SIDE_MARGIN_DP = 12;
    /** Cách mép trên và dưới ít nhất (dp) khi kéo. */
    static final int TOP_MARGIN_DP = 8;
    static final int BOTTOM_MARGIN_DP = 12;
    /** Vị trí mặc định (chưa kéo lần nào): cách mép dưới chừng này (dp), như trước đây. */
    static final int DEFAULT_BOTTOM_DP = 24;

    /** Kẹp một tọa độ vào [min, max]; khung rộng hơn chỗ chứa thì đặt giữa. */
    private static float clamp1(float v, float min, float max) {
        if (max < min) return (min + max) / 2f;
        return Math.max(min, Math.min(max, v));
    }

    /** Kẹp tọa độ x của khung rộng w vào trong khung chứa rộng pw, chừa lề. */
    static float clampX(float x, float w, float pw, float margin) {
        return clamp1(x, margin, pw - w - margin);
    }

    /** Kẹp tọa độ y của khung cao h vào trong khung chứa cao ph. */
    static float clampY(float y, float h, float ph, float top, float bottom) {
        return clamp1(y, top, ph - h - bottom);
    }

    /** Thả tay: khung hít về bên phải nếu tâm khung nằm ở nửa phải màn hình. */
    static boolean snapRight(float x, float w, float pw) {
        return x + w / 2f > pw / 2f;
    }

    /** Tọa độ x khi khung nằm sát mép trái hoặc phải. */
    static float snappedX(boolean right, float w, float pw, float margin) {
        return right ? Math.max(margin, pw - w - margin) : margin;
    }

    /** Độ cao của khung theo tỉ lệ 0..1 trên quãng được phép (0 là sát mép trên, 1 là sát mép dưới). */
    static float fractionOfY(float y, float h, float ph, float top, float bottom) {
        float range = ph - h - top - bottom;
        if (range <= 0f) return 1f;
        return Math.max(0f, Math.min(1f, (y - top) / range));
    }

    /** Ngược lại với {@link #fractionOfY}. */
    static float yFromFraction(float frac, float h, float ph, float top, float bottom) {
        float range = ph - h - top - bottom;
        if (range <= 0f) return clampY(top, h, ph, top, bottom);
        return top + Math.max(0f, Math.min(1f, frac)) * range;
    }

    /** Ngón đã đi đủ xa để tính là kéo khung (không phải chạm). */
    static boolean isDrag(float dx, float dy, float slopPx) {
        return dx * dx + dy * dy > slopPx * slopPx;
    }
}
