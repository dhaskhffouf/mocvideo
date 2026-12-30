package app.mocvideo;

/**
 * Vuốt ngang ở danh sách trang chủ để đổi qua lại giữa hai tab Facebook và YouTube: nhận ra cú vuốt ngang (đủ xa, đủ nhanh,
 * đủ "ngang") và chọn tab đích. Không dùng Android nên kiểm thử được.
 */
final class TabSwipe {
    private TabSwipe() {
    }

    /** Các tab đổi bằng vuốt, theo thứ tự từ trái sang phải. */
    static final String[] TABS = {"fb", "yt"};

    /** Ngón phải đi ngang ít nhất chừng này (dp). */
    static final int MIN_DISTANCE_DP = 72;
    /** Tốc độ ngang ít nhất (dp mỗi giây) để tính là vuốt (không phải kéo chậm rồi thả). */
    static final int MIN_VELOCITY_DP = 400;
    /** Đi ngang phải gấp chừng này lần đi dọc, để cuộn danh sách lên xuống không bị nhầm. */
    static final float HORIZONTAL_RATIO = 2f;

    /**
     * Hướng của cú vuốt: -1 là vuốt sang phải (về tab bên trái), +1 là vuốt sang trái (sang tab bên phải), 0 là không phải
     * cú vuốt đổi tab. dx, dy là quãng ngón đi (px), vx là tốc độ ngang (px mỗi giây).
     */
    static int direction(float dx, float dy, float vx, float dpPx) {
        float adx = Math.abs(dx);
        if (adx < MIN_DISTANCE_DP * dpPx) return 0;
        if (Math.abs(vx) < MIN_VELOCITY_DP * dpPx) return 0;
        if (adx < Math.abs(dy) * HORIZONTAL_RATIO) return 0;
        if ((dx < 0) != (vx < 0)) return 0; // ngón đi một hướng rồi hất ngược lại: không tính
        return dx < 0 ? 1 : -1;
    }

    /** Tab đích khi vuốt theo hướng dir từ tab hiện tại; null nếu đã ở đầu hoặc cuối (không vòng lại) hoặc tab lạ. */
    static String target(String current, int dir) {
        if (dir == 0 || current == null) return null;
        for (int i = 0; i < TABS.length; i++) {
            if (TABS[i].equals(current)) {
                int j = i + dir;
                return j >= 0 && j < TABS.length ? TABS[j] : null;
            }
        }
        return null;
    }
}
