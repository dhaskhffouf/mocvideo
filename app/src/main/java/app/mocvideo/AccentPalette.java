package app.mocvideo;

/** Các màu nhấn người dùng chọn được (nút, tab, thanh tiến độ). Mặc định là tím. */
final class AccentPalette {
    static final int[] COLORS = {0xff8b6cff, 0xff4c8dff, 0xff1fb584, 0xffff6a3d, 0xffff4d85};
    static final String[] NAMES = {"Tím", "Xanh dương", "Xanh lá", "Cam đỏ", "Hồng"};
    static final int DEFAULT = 0;

    private AccentPalette() {
    }

    /** Giá trị lưu hỏng hoặc ngoài khoảng thì dùng màu mặc định. */
    static int clamp(int index) {
        return index < 0 || index >= COLORS.length ? DEFAULT : index;
    }

    static int color(int index) {
        return COLORS[clamp(index)];
    }
}
