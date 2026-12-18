package app.mocvideo;

import java.util.Locale;

/** Quy ước chặn quảng cáo YouTube trong trình duyệt: script moc_yt_ads.js chỉ được chèn vào các trang youtube.com. */
final class YtAds {
    private YtAds() {
    }

    /** Trang này có phải youtube.com (hoặc tên miền con như m.youtube.com, music.youtube.com) không. */
    static boolean appliesTo(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h.equals("youtube.com") || h.endsWith(".youtube.com");
    }
}
