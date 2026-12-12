package app.mocvideo;

import java.util.Locale;

/**
 * Quyết định cho phép hay chặn một lần chuyển trang của tab Web, để bấm nhầm vào quảng cáo
 * (lớp phủ trong suốt, cửa sổ bật lên, quảng cáo tự chuyển trang) không kéo trang đang xem sang web khác.
 *
 * Chỉ là logic thuần, không đụng tới Android, nên kiểm thử được trên máy tính.
 * WebTab đo xem người dùng vừa chạm vào cái gì rồi đưa vào đây.
 */
final class NavGuard {
    /** Thứ nằm dưới ngón tay ở lần chạm gần nhất. */
    enum Tap {
        /** Không có lần chạm nào gần đây. */
        NONE,
        /** Một liên kết chữ; biết địa chỉ đích ghi trên liên kết. */
        LINK,
        /** Ảnh nằm trong liên kết; không đọc được địa chỉ đích. */
        IMAGE_LINK,
        /** Thứ khác (khung trống, nút, video...). */
        OTHER
    }

    private static final String[] SECOND_LEVEL = {"com", "net", "org", "gov", "edu", "co", "ac", "or", "ne"};
    private static final String[] SEARCH_ENGINES = {"google", "duckduckgo", "bing", "yahoo", "coccoc", "startpage",
            "ecosia", "brave"};
    private static final String[] TRUSTED_HOSTS = {"accounts.google.com", "appleid.apple.com",
            "login.microsoftonline.com", "login.live.com", "facebook.com", "www.facebook.com", "m.facebook.com"};

    private NavGuard() {
    }

    /**
     * @param targetHost  tên miền sắp được mở
     * @param pageHost    tên miền của trang đang xem
     * @param popup       đây là cửa sổ bật lên (window.open, target=_blank)
     * @param gesture     trình duyệt báo có thao tác chạm của người dùng gắn với lần chuyển trang này
     * @param tap         thứ nằm dưới ngón tay ở lần chạm gần nhất
     * @param anchorHost  tên miền ghi trên liên kết vừa chạm (khi tap == LINK), có thể null
     * @param targetIsAd  tên miền đích nằm trong danh sách quảng cáo
     * @return true nếu cho đi
     */
    static boolean allow(String targetHost, String pageHost, boolean popup, boolean gesture,
                         Tap tap, String anchorHost, boolean targetIsAd) {
        if (targetHost == null || targetHost.isEmpty()) return false;
        if (targetIsAd) return false;
        if (!gesture) return !popup; // trang tự chuyển (đăng nhập, http -> https...) cho qua; popup tự bật thì chặn
        if (sameSite(targetHost, pageHost)) return true;
        if (isSearchEngine(pageHost) || isTrusted(targetHost)) return true;
        switch (tap) {
            case LINK:
                // Liên kết ghi một nơi mà đích thật lại là nơi khác: trang đã gài mã bắt cú chạm
                return anchorHost != null && !anchorHost.isEmpty() && sameSite(anchorHost, targetHost);
            case IMAGE_LINK:
                return true;
            default:
                // Chạm vào chỗ không phải liên kết mà trang lại nhảy sang site khác: lớp phủ bắt click
                return false;
        }
    }

    /** Tên miền gốc (đăng ký được): m.vnexpress.net -> vnexpress.net, a.b.com.vn -> b.com.vn. */
    static String siteOf(String host) {
        if (host == null) return "";
        String h = host.trim().toLowerCase(Locale.ROOT);
        int colon = h.indexOf(':');
        if (colon >= 0) h = h.substring(0, colon);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        String[] p = h.split("\\.");
        if (p.length <= 2 || h.matches("[0-9.]+")) return h;
        String last = p[p.length - 1], prev = p[p.length - 2];
        int keep = 2;
        if (last.length() == 2) {
            for (String s : SECOND_LEVEL) {
                if (s.equals(prev)) {
                    keep = 3;
                    break;
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = p.length - keep; i < p.length; i++) {
            if (sb.length() > 0) sb.append('.');
            sb.append(p[i]);
        }
        return sb.toString();
    }

    static boolean sameSite(String a, String b) {
        String x = siteOf(a), y = siteOf(b);
        return !x.isEmpty() && x.equals(y);
    }

    static boolean isSearchEngine(String host) {
        String site = siteOf(host);
        int dot = site.indexOf('.');
        String name = dot > 0 ? site.substring(0, dot) : site;
        for (String s : SEARCH_ENGINES) {
            if (s.equals(name)) return true;
        }
        return false;
    }

    private static boolean isTrusted(String host) {
        String h = host == null ? "" : host.toLowerCase(Locale.ROOT);
        for (String t : TRUSTED_HOSTS) {
            if (t.equals(h)) return true;
        }
        return false;
    }
}
