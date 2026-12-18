package app.mocvideo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bỏ các mã theo dõi gắn thêm vào địa chỉ (utm_*, fbclid, gclid...) trước khi mở trang. Chỉ bỏ những mã chỉ dùng để theo dõi
 * nguồn bấm, không đụng tới tham số nào khác; giữ nguyên thứ tự, cách mã hóa và phần sau dấu #.
 */
final class UrlCleaner {
    private UrlCleaner() {
    }

    /** Tham số theo dõi chung cho mọi trang (so không phân biệt hoa thường). */
    private static final Set<String> TRACKING = new HashSet<String>();

    static {
        String[] names = {"fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "mc_eid", "mc_cid", "igshid", "igsh",
                "yclid", "_ga", "_gl", "ref_src", "ref_url", "mibextid", "zarsrc", "__tn__", "twclid", "ttclid", "li_fat_id",
                "_hsenc", "_hsmi", "vero_id", "oly_enc_id", "oly_anon_id", "s_kwcid", "ef_id", "wickedid"};
        for (String n : names) TRACKING.add(n);
    }

    /** Tham số chỉ bỏ trên YouTube (trên trang khác "si" hay "feature" có thể có nghĩa khác). */
    private static final Set<String> YOUTUBE_ONLY = new HashSet<String>();

    static {
        YOUTUBE_ONLY.add("si");
        YOUTUBE_ONLY.add("feature");
        YOUTUBE_ONLY.add("pp");
        YOUTUBE_ONLY.add("ab_channel");
    }

    /**
     * Trả về địa chỉ đã bỏ mã theo dõi, hoặc null nếu không có gì để bỏ (hoặc không phải địa chỉ http/https).
     */
    static String clean(String url) {
        if (url == null) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null;
        int hash = url.indexOf('#');
        String fragment = hash >= 0 ? url.substring(hash) : "";
        String beforeHash = hash >= 0 ? url.substring(0, hash) : url;
        int q = beforeHash.indexOf('?');
        if (q < 0) return null;
        String base = beforeHash.substring(0, q);
        String query = beforeHash.substring(q + 1);
        if (query.isEmpty()) return null;
        boolean youtube = isYoutube(hostOf(base));
        String[] parts = query.split("&", -1);
        List<String> kept = new ArrayList<String>();
        boolean removed = false;
        for (String part : parts) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String name = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
            if (isTracking(name, youtube)) {
                removed = true;
            } else {
                kept.add(part);
            }
        }
        if (!removed) return null;
        StringBuilder sb = new StringBuilder(base);
        for (int i = 0; i < kept.size(); i++) sb.append(i == 0 ? '?' : '&').append(kept.get(i));
        sb.append(fragment);
        return sb.toString();
    }

    private static boolean isTracking(String name, boolean youtube) {
        if (name.startsWith("utm_") || name.startsWith("__cft__") || name.startsWith("__xts__")) return true;
        if (TRACKING.contains(name)) return true;
        return youtube && YOUTUBE_ONLY.contains(name);
    }

    private static String hostOf(String base) {
        int s = base.indexOf("://");
        if (s < 0) return "";
        s += 3;
        int e = s;
        while (e < base.length()) {
            char c = base.charAt(e);
            if (c == '/' || c == '?' || c == '#') break;
            e++;
        }
        String authority = base.substring(s, e);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.indexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase(Locale.ROOT);
    }

    private static boolean isYoutube(String host) {
        return YtAds.appliesTo(host) || host.equals("youtu.be");
    }
}
