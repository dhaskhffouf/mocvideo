package app.mocvideo;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * Công cụ tìm kiếm của trình duyệt: Google, DuckDuckGo hoặc link người dùng tự nhập.
 * Link tự nhập là một mẫu có chữ %s thay cho từ khóa, ví dụ https://www.bing.com/search?q=%s
 */
final class SearchEngines {

    static final String GOOGLE = "google";
    static final String DUCK = "ddg";
    static final String CUSTOM = "custom";
    /** Mặc định như các bản trước: DuckDuckGo. */
    static final String DEFAULT_ID = DUCK;
    static final String PLACEHOLDER = "%s";
    static final int MAX_LENGTH = 200;

    private static final String GOOGLE_URL = "https://www.google.com/search?q=%s";
    private static final String DUCK_URL = "https://duckduckgo.com/?q=%s";

    private SearchEngines() {
    }

    /**
     * Mẫu tự nhập hợp lệ khi: bắt đầu bằng https://, tên máy chủ rõ ràng (có dấu chấm, không có user@),
     * có chữ %s ở phần sau tên máy chủ, không khoảng trắng/ký tự lạ, tối đa 200 ký tự.
     */
    static boolean isValidTemplate(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.length() > MAX_LENGTH || !t.toLowerCase(Locale.ROOT).startsWith("https://")) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c <= 0x20 || c >= 0x7f || c == '"' || c == '<' || c == '>' || c == '\\') return false;
        }
        String rest = t.substring(8);
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = rest.substring(0, end);
        if (authority.isEmpty() || authority.indexOf('@') >= 0 || authority.indexOf('%') >= 0) return false;
        String host = authority;
        int colon = authority.indexOf(':');
        if (colon >= 0) {
            host = authority.substring(0, colon);
            String port = authority.substring(colon + 1);
            if (port.isEmpty() || port.length() > 5) return false;
            for (int i = 0; i < port.length(); i++) {
                if (port.charAt(i) < '0' || port.charAt(i) > '9') return false;
            }
        }
        if (!isHostName(host)) return false;
        return rest.indexOf(PLACEHOLDER, end) >= 0;
    }

    /** Tên máy chủ: ít nhất hai nhãn ngăn bởi dấu chấm, mỗi nhãn chỉ có chữ, số, gạch nối và không bắt đầu/kết thúc bằng gạch nối. */
    private static boolean isHostName(String host) {
        if (host.indexOf('.') < 0) return false;
        int start = 0;
        while (start <= host.length()) {
            int dot = host.indexOf('.', start);
            int stop = dot < 0 ? host.length() : dot;
            if (stop == start) return false; // nhãn rỗng: ".a", "a..b", "a."
            if (host.charAt(start) == '-' || host.charAt(stop - 1) == '-') return false;
            for (int i = start; i < stop; i++) {
                char c = host.charAt(i);
                boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-';
                if (!ok) return false;
            }
            if (dot < 0) break;
            start = dot + 1;
        }
        return true;
    }

    /** Mã công cụ thật sự được dùng: mã lạ hoặc mẫu tự nhập hỏng thì quay về mặc định. */
    static String effectiveId(String id, String customTemplate) {
        if (GOOGLE.equals(id)) return GOOGLE;
        if (CUSTOM.equals(id) && isValidTemplate(customTemplate)) return CUSTOM;
        return DEFAULT_ID;
    }

    /** Link tìm kiếm cho một từ khóa (từ khóa được mã hóa URL, khoảng trắng thành +). */
    static String searchUrl(String id, String customTemplate, String query) {
        String template;
        String use = effectiveId(id, customTemplate);
        if (GOOGLE.equals(use)) template = GOOGLE_URL;
        else if (CUSTOM.equals(use)) template = customTemplate.trim();
        else template = DUCK_URL;
        return template.replace(PLACEHOLDER, encode(query));
    }

    /** Tên hiện trong Cài đặt: Google, DuckDuckGo hoặc tên miền của link tự nhập. */
    static String labelFor(String id, String customTemplate) {
        String use = effectiveId(id, customTemplate);
        if (GOOGLE.equals(use)) return "Google";
        if (CUSTOM.equals(use)) return hostOf(customTemplate);
        return "DuckDuckGo";
    }

    /** Tên miền của mẫu tự nhập, bỏ "www." và cổng. Mẫu hỏng thì trả về chuỗi rỗng. */
    static String hostOf(String customTemplate) {
        if (!isValidTemplate(customTemplate)) return "";
        String rest = customTemplate.trim().substring(8);
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == ':') {
                end = i;
                break;
            }
        }
        String host = rest.substring(0, end).toLowerCase(Locale.ROOT);
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    private static String encode(String query) {
        try {
            return URLEncoder.encode(query, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return query;
        }
    }
}
