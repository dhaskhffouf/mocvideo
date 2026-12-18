package app.mocvideo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Danh sách nhà cung cấp DNS-over-HTTPS để chọn trong Cài đặt trình duyệt. Mặc định là Cloudflare 1.1.1.1. */
final class DohProviders {

    static final String CUSTOM = "custom";
    static final String DEFAULT_ID = "cloudflare";

    static final class Provider {
        final String id;
        final String name;
        final String url;

        Provider(String id, String name, String url) {
            this.id = id;
            this.name = name;
            this.url = url;
        }
    }

    private DohProviders() {
    }

    static List<Provider> all() {
        List<Provider> list = new ArrayList<Provider>();
        list.add(new Provider("cloudflare", "Cloudflare 1.1.1.1", "https://1.1.1.1/dns-query"));
        list.add(new Provider("google", "Google 8.8.8.8", "https://dns.google/dns-query"));
        list.add(new Provider("quad9", "Quad9 9.9.9.9", "https://dns.quad9.net/dns-query"));
        list.add(new Provider("adguard", "AdGuard (chặn quảng cáo)", "https://dns.adguard-dns.com/dns-query"));
        return list;
    }

    static Provider byId(String id) {
        for (Provider p : all()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /** Link DoH tự nhập: bắt buộc https://, có tên máy chủ, không khoảng trắng, không quá dài. */
    static boolean isValidUrl(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.length() > 200 || !t.toLowerCase(Locale.ROOT).startsWith("https://")) return false;
        String rest = t.substring(8);
        if (rest.isEmpty() || rest.startsWith("/")) return false;
        for (int i = 0; i < t.length(); i++) {
            if (Character.isWhitespace(t.charAt(i))) return false;
        }
        return true;
    }

    /** Link DoH sẽ dùng cho lựa chọn đã lưu. Lựa chọn lạ hoặc link tự nhập hỏng thì dùng Cloudflare. */
    static String urlFor(String id, String customUrl) {
        if (CUSTOM.equals(id) && isValidUrl(customUrl)) return customUrl.trim();
        Provider p = byId(id);
        return p != null ? p.url : byId(DEFAULT_ID).url;
    }

    /** Tên hiện trong Cài đặt. */
    static String labelFor(String id, String customUrl) {
        if (CUSTOM.equals(id) && isValidUrl(customUrl)) {
            String host = customUrl.trim().substring(8);
            int slash = host.indexOf('/');
            if (slash >= 0) host = host.substring(0, slash);
            return "Tự nhập: " + host;
        }
        Provider p = byId(id);
        return p != null ? p.name : byId(DEFAULT_ID).name;
    }
}
