package app.mocvideo;

/**
 * Bộ lọc ánh sáng xanh: một lớp phủ màu hổ phách mỏng đặt lên toàn bộ app. Lớp này chỉ tính độ mạnh (0 đến 100) thành
 * màu phủ; việc đặt lớp phủ lên màn hình do MainActivity làm. Không dùng Android nên kiểm thử được.
 *
 * Đây là lớp phủ màu ấm: kéo bớt kênh xanh lam và một phần xanh lục của mọi điểm ảnh, nên hình ngả vàng và hơi tối đi.
 */
final class BlueLight {
    private BlueLight() {
    }

    static final int MIN_LEVEL = 0;
    static final int MAX_LEVEL = 100;
    /** Độ mạnh lúc mới bật lần đầu: vừa phải, vẫn xem rõ màu. */
    static final int DEFAULT_LEVEL = 40;
    /** Màu phủ (hổ phách), không kèm độ trong suốt. */
    static final int COLOR_RGB = 0xFF7800;
    /** Độ đặc tối đa của lớp phủ khi kéo hết cỡ (45%), để không phủ kín đến mức khó xem. */
    static final float MAX_ALPHA = 0.45f;

    /** Đưa độ mạnh về khoảng 0 đến 100. */
    static int clamp(int level) {
        if (level < MIN_LEVEL) return MIN_LEVEL;
        if (level > MAX_LEVEL) return MAX_LEVEL;
        return level;
    }

    /** Có cần phủ lớp lọc không: đang bật và độ mạnh lớn hơn 0. */
    static boolean isActive(boolean enabled, int level) {
        return enabled && clamp(level) > MIN_LEVEL;
    }

    /** Màu ARGB của lớp phủ cho độ mạnh cho trước. Độ mạnh 0 cho ra màu trong suốt hoàn toàn. */
    static int overlayColor(int level) {
        int l = clamp(level);
        int alpha = Math.round(l / (float) MAX_LEVEL * MAX_ALPHA * 255f);
        return (alpha << 24) | COLOR_RGB;
    }

    /** Tên mức để hiện cạnh thanh trượt. */
    static String label(int level) {
        int l = clamp(level);
        if (l <= 0) return "Tắt";
        if (l <= 30) return "Nhẹ";
        if (l <= 65) return "Vừa";
        return "Mạnh";
    }
}
