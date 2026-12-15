package app.mocvideo;

import java.net.URI;
import java.util.Locale;

/**
 * Trang chủ của tab Web (nút 🏠). Mặc định là trang tìm kiếm của công cụ đang chọn; người dùng có thể đặt trang
 * hiện tại làm trang chủ. Chỉ nhận địa chỉ https (tab Web không mở http thường), nên một giá trị lạ trong cài đặt
 * không bao giờ trở thành đích chuyển trang.
 */
final class HomePage {
    static final String DUCKDUCKGO = "https://duckduckgo.com/";
    static final String GOOGLE = "https://www.google.com/";
    static final int MAX_URL = 2000;

    private HomePage() {
    }

    /** Địa chỉ dùng được làm trang chủ: https, có tên miền, không có khoảng trắng hay ký tự điều khiển, không quá dài. */
    static boolean isUsable(String url) {
        if (url == null) return false;
        String t = url.trim();
        if (t.length() > MAX_URL || !t.toLowerCase(Locale.ROOT).startsWith("https://")) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c <= ' ' || c == 0x7f) return false;
        }
        try {
            String host = new URI(t).getHost();
            return host != null && !host.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** Trang chủ cần mở: trang người dùng đặt nếu còn dùng được, không thì trang tìm kiếm của công cụ đang chọn. */
    static String urlFor(String custom, boolean google) {
        if (isUsable(custom)) return custom.trim();
        return google ? GOOGLE : DUCKDUCKGO;
    }

    /** Giá trị cần lưu khi đặt trang hiện tại làm trang chủ, hoặc null nếu trang này không dùng được. */
    static String toStore(String currentUrl) {
        return isUsable(currentUrl) ? currentUrl.trim() : null;
    }
}
