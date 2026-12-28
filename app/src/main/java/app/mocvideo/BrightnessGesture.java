package app.mocvideo;

/**
 * Cú vuốt chỉnh độ sáng khi xem ngang: vuốt lên sáng hơn, vuốt xuống tối hơn. Một lần vuốt từ mức cao chỉ xuống tới mức
 * thấp nhất rồi dừng, để chọn được mọi mức từ 100% đến 1%. Muốn về chế độ Tự động (độ sáng do hệ thống quyết định) thì
 * phải nhấc tay, rồi vuốt xuống thêm một lần nữa khi đang ở mức thấp nhất. Không dùng Android nên kiểm thử được.
 *
 * Giá trị độ sáng dùng như WindowManager.LayoutParams.screenBrightness: từ 0.01 đến 1.0, và âm (AUTO) là theo hệ thống.
 */
final class BrightnessGesture {
    private BrightnessGesture() {
    }

    /** Theo độ sáng của hệ thống (BRIGHTNESS_OVERRIDE_NONE của Android). */
    static final float AUTO = -1f;
    /** Mức tối thấp nhất khi chỉnh tay, không để màn hình tắt hẳn. */
    static final float MIN = 0.01f;
    /** Lần vuốt bắt đầu ở mức này trở xuống thì coi là đang ở mức thấp nhất (chừa chút sai số của số thực). */
    static final float AT_MIN_TOLERANCE = 0.005f;
    /** Từ mức thấp nhất, phải vuốt xuống thêm chừng này (tính theo thang 0 đến 1) mới chuyển sang Tự động. */
    static final float AUTO_MARGIN = 0.08f;
    /** Đang ở Tự động, phải vuốt (lên hoặc xuống) ít nhất chừng này mới rời Tự động, để chạm nhẹ không làm đổi chế độ. */
    static final float LEAVE_AUTO = 0.03f;

    static boolean isAuto(float value) {
        return value < 0f;
    }

    /**
     * Độ sáng mới sau một cú vuốt.
     *
     * @param startRaw    giá trị độ sáng của cửa sổ lúc bắt đầu chạm (âm là đang Tự động)
     * @param systemLevel mức sáng hiện tại của hệ thống, từ 0 đến 1; dùng làm điểm xuất phát khi rời Tự động
     * @param percent     quãng vuốt tính theo thang 0 đến 1 (dương là vuốt lên)
     * @param leftAuto    trong lần vuốt này đã rời Tự động rồi (đã có kết quả chỉnh tay); đã rời thì không về Tự động
     *                    nữa, kể cả khi ngón tay quay lại đúng chỗ bắt đầu
     */
    static float resolve(float startRaw, float systemLevel, float percent, boolean leftAuto) {
        boolean wasAuto = isAuto(startRaw);
        if (wasAuto && !leftAuto && Math.abs(percent) < LEAVE_AUTO) return AUTO;
        float base = wasAuto ? clamp(systemLevel) : startRaw;
        float raw = base + percent;
        // Chỉ lần vuốt bắt đầu ngay ở mức thấp nhất mới được sang Tự động. Vuốt từ mức cao, kể cả vuốt rất nhanh, chỉ
        // dừng ở mức thấp nhất, nên không bao giờ nhảy thẳng sang Tự động bỏ qua các mức ở giữa.
        boolean startedAtMin = !wasAuto && startRaw <= MIN + AT_MIN_TOLERANCE;
        if (startedAtMin && raw < MIN - AUTO_MARGIN) return AUTO;
        return clamp(raw);
    }

    private static float clamp(float v) {
        if (v < MIN) return MIN;
        if (v > 1f) return 1f;
        return v;
    }

    /** Chữ hiện trên màn hình khi chỉnh độ sáng. */
    static String hudText(float value) {
        if (isAuto(value)) return "Độ sáng: Tự động";
        return "Độ sáng: " + Math.round(value * 100f) + "%";
    }

    /**
     * Đổi giá trị cài đặt độ sáng của hệ thống (Settings.System.SCREEN_BRIGHTNESS) thành thang 0 đến 1. Giá trị này là
     * thang tuyến tính, cùng thang với độ sáng của cửa sổ, nhưng mỗi hãng đặt mức tối đa khác nhau (255, 2047, 4095...).
     * Không đọc được thì trả 0.5.
     */
    static float systemLevel(int setting, int min, int max) {
        if (setting < 0 || max <= min) return 0.5f;
        float v = (setting - min) / (float) (max - min);
        return clamp(v);
    }
}
