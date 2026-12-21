package app.mocvideo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Hướng dẫn giữ app nghe nền khi hệ thống tự tắt app (hay gặp trên Xiaomi, Oppo, Samsung...): nhận hãng máy,
 * soạn các bước theo hãng, và biết lần mở này có phải ngay sau khi cài mới không. Lớp thuần Java.
 * Tên mục trong cài đặt của từng hãng có thể khác chút tùy phiên bản hệ thống, nên màn hướng dẫn luôn nhắc điều đó.
 */
final class BackgroundTips {
    enum Brand { XIAOMI, SAMSUNG, OPPO, VIVO, HUAWEI, OTHER }

    /** Cài mới: lần cập nhật cuối cách lần cài đầu không quá chừng này (mili giây). */
    static final long FRESH_INSTALL_WINDOW_MS = 10_000;
    /** Hộp lần đầu chỉ cho ngắn gọn: tối đa chừng này bước. */
    static final int DIALOG_STEPS = 3;

    private BackgroundTips() {
    }

    /** Nhận hãng từ Build.MANUFACTURER và Build.BRAND (không phân biệt hoa thường, chấp nhận null). */
    static Brand detect(String manufacturer, String brand) {
        String s = ((manufacturer == null ? "" : manufacturer) + " " + (brand == null ? "" : brand)).toLowerCase(Locale.ROOT);
        if (has(s, "xiaomi", "redmi", "poco")) return Brand.XIAOMI;
        if (has(s, "samsung")) return Brand.SAMSUNG;
        if (has(s, "oppo", "realme", "oneplus")) return Brand.OPPO;
        if (has(s, "vivo", "iqoo")) return Brand.VIVO;
        if (has(s, "huawei", "honor")) return Brand.HUAWEI;
        return Brand.OTHER;
    }

    private static boolean has(String s, String... keys) {
        for (String k : keys) {
            if (s.contains(k)) return true;
        }
        return false;
    }

    /** Tên hiển thị của hãng, null với máy chưa nhận ra hãng. */
    static String brandName(Brand brand) {
        switch (brand) {
            case XIAOMI:
                return "Xiaomi, Redmi hoặc POCO";
            case SAMSUNG:
                return "Samsung";
            case OPPO:
                return "Oppo, Realme hoặc OnePlus";
            case VIVO:
                return "Vivo hoặc iQOO";
            case HUAWEI:
                return "Huawei hoặc Honor";
            default:
                return null;
        }
    }

    /** Tất cả các bước cho hãng đó (3 đến 4 bước). */
    static List<String> steps(Brand brand) {
        switch (brand) {
            case XIAOMI:
                return list(
                        "Mở màn hình đa nhiệm, giữ thẻ Mốc Video rồi chọn biểu tượng khóa.",
                        "Bấm \"Mở cài đặt của app\", vào Tiết kiệm pin và chọn \"Không hạn chế\".",
                        "Cùng trang đó, bật \"Tự khởi động\".",
                        "Tắt \"Tạm dừng hoạt động ứng dụng nếu không sử dụng\" nếu có.");
            case SAMSUNG:
                return list(
                        "Mở màn hình đa nhiệm, bấm biểu tượng Mốc Video ở đầu thẻ rồi chọn \"Giữ mở\".",
                        "Bấm \"Mở cài đặt của app\", vào Pin và chọn \"Không hạn chế\".",
                        "Vào Cài đặt, Pin, Giới hạn sử dụng ở chế độ nền: tắt \"Đưa ứng dụng không dùng vào chế độ ngủ\" "
                                + "hoặc thêm Mốc Video vào \"Ứng dụng không bao giờ ngủ\".");
            case OPPO:
                return list(
                        "Mở màn hình đa nhiệm, bấm dấu ba chấm hoặc biểu tượng trên thẻ Mốc Video rồi chọn \"Khóa\".",
                        "Bấm \"Mở cài đặt của app\", vào Mức sử dụng pin và bật \"Cho phép hoạt động nền\".",
                        "Cùng trang đó, bật \"Cho phép tự khởi động\".");
            case VIVO:
                return list(
                        "Mở màn hình đa nhiệm, kéo thẻ Mốc Video xuống hoặc bấm biểu tượng khóa để khóa app.",
                        "Vào Cài đặt, Pin, Tiêu thụ điện ở chế độ nền, chọn Mốc Video và cho phép chạy nền.",
                        "Bật \"Tự khởi động\" cho Mốc Video ở mục quản lý quyền.");
            case HUAWEI:
                return list(
                        "Mở màn hình đa nhiệm, kéo thẻ Mốc Video xuống để khóa.",
                        "Vào Cài đặt, Pin, Khởi chạy ứng dụng, tắt \"Quản lý tự động\" của Mốc Video.",
                        "Bật cả 3 mục thủ công: Tự khởi chạy, Khởi chạy phụ, Chạy nền.");
            default:
                return list(
                        "Bấm \"Mở cài đặt của app\", vào Pin và chọn \"Không hạn chế\" (hoặc \"Không tối ưu hóa\").",
                        "Nếu có mục \"Tạm dừng hoạt động ứng dụng nếu không sử dụng\" thì tắt nó.",
                        "Nếu máy có chức năng khóa ứng dụng trong màn hình đa nhiệm thì khóa Mốc Video.");
        }
    }

    /** Các bước ngắn gọn cho hộp lần đầu: những bước đầu của {@link #steps}. */
    static List<String> dialogSteps(Brand brand) {
        List<String> all = steps(brand);
        return new ArrayList<String>(all.subList(0, Math.min(DIALOG_STEPS, all.size())));
    }

    /** Câu dẫn của hộp lần đầu. */
    static String intro(Brand brand) {
        String name = brandName(brand);
        String lead = "Một số máy (Xiaomi, Oppo, Samsung...) tự tắt app khi màn hình tắt. ";
        if (name == null) return lead + "Làm các bước này một lần để Mốc Video nghe nền ổn định:";
        return lead + "Làm các bước này một lần cho máy " + name + " của bạn:";
    }

    /**
     * Lần mở này có ngay sau khi cài mới không: thời điểm cài đầu và cập nhật cuối (từ PackageInfo) gần như trùng.
     * Máy đã cài từ trước rồi cập nhật lên bản mới thì không phải cài mới.
     */
    static boolean isFreshInstall(long firstInstallTime, long lastUpdateTime) {
        if (firstInstallTime <= 0 || lastUpdateTime < firstInstallTime) return false;
        return lastUpdateTime - firstInstallTime <= FRESH_INSTALL_WINDOW_MS;
    }

    private static List<String> list(String... items) {
        return new ArrayList<String>(Arrays.asList(items));
    }
}
