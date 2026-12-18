package app.mocvideo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Danh sách tên thương hiệu cá độ/cờ bạc dùng để ẩn banner quảng cáo theo đích đến (xem assets/moc_banner.js).
 * Gồm bản đi kèm app (assets/banner_brands.txt) và bản tải mới từ GitHub mỗi ngày; bản tải về chỉ được dùng khi
 * hợp lệ, nếu hỏng thì quay về bản đi kèm. Chỉ Java chuẩn (và WebHistory.Storage) để kiểm thử được ngoài điện thoại.
 */
final class BannerBrands {
    static final int MIN_LEN = 3;
    static final int MAX_LEN = 20;
    static final int MAX_TOKENS = 2000;
    /** Bản tải về phải có ít nhất chừng này tên, tránh nhận nhầm một trang lỗi. */
    static final int MIN_REMOTE_TOKENS = 5;

    private final String bundledText;
    private final WebHistory.Storage cache;
    private List<String> tokens;

    BannerBrands(String bundledText, WebHistory.Storage cache) {
        this.bundledText = bundledText == null ? "" : bundledText;
        this.cache = cache;
    }

    /** Đọc văn bản thành danh sách tên: bỏ ghi chú, viết thường, bỏ tên sai định dạng và trùng. */
    static List<String> parse(String text) {
        Set<String> out = new LinkedHashSet<String>();
        if (text == null) return new ArrayList<String>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw;
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash);
            line = line.trim().toLowerCase(Locale.ROOT);
            if (!isToken(line)) continue;
            out.add(line);
            if (out.size() >= MAX_TOKENS) break;
        }
        return new ArrayList<String>(out);
    }

    static boolean isToken(String s) {
        if (s == null || s.length() < MIN_LEN || s.length() > MAX_LEN) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))) return false;
        }
        return true;
    }

    /** Danh sách đang dùng: bản tải về nếu có và hợp lệ, không thì bản đi kèm. */
    synchronized List<String> tokens() {
        if (tokens != null) return tokens;
        List<String> list = null;
        try {
            String saved = cache == null ? null : cache.load();
            if (saved != null) {
                List<String> parsed = parse(saved);
                if (parsed.size() >= MIN_REMOTE_TOKENS) list = parsed;
            }
        } catch (RuntimeException ignored) {
            // bộ nhớ lỗi: dùng bản đi kèm
        }
        tokens = list != null ? list : parse(bundledText);
        return tokens;
    }

    /** Nhận bản tải về. True nếu hợp lệ và đã lưu để dùng từ giờ. */
    synchronized boolean acceptRemote(String text) {
        List<String> parsed = parse(text);
        if (parsed.size() < MIN_REMOTE_TOKENS) return false;
        if (cache != null) cache.save(text);
        tokens = parsed;
        return true;
    }

    /** Mảng JSON để đưa vào script: ["ok9","fly88"]. Tên chỉ có a-z và số nên không cần thoát ký tự. */
    synchronized String json() {
        StringBuilder b = new StringBuilder("[");
        List<String> list = tokens();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) b.append(',');
            b.append('"').append(list.get(i)).append('"');
        }
        return b.append(']').toString();
    }

    /** Một "từ" (a-z0-9) có thuộc thương hiệu token không: bằng token, token + số, hoặc token + "vn". */
    static boolean partMatches(String part, String token) {
        if (part.equals(token)) return true;
        if (part.length() <= token.length() || !part.startsWith(token)) return false;
        String rest = part.substring(token.length());
        if (rest.equals("vn")) return true;
        for (int i = 0; i < rest.length(); i++) {
            if (rest.charAt(i) < '0' || rest.charAt(i) > '9') return false;
        }
        return true;
    }

    /** Tên miền có nhãn nào (tách thêm theo dấu gạch ngang) khớp thương hiệu không. Bỏ "www." đầu. */
    static boolean hostMatches(String host, List<String> tokens) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        if (h.startsWith("www.")) h = h.substring(4);
        for (String label : h.split("\\.")) {
            for (String part : label.split("-")) {
                if (matchesAny(part, tokens)) return true;
            }
        }
        return false;
    }

    /** Một đoạn chữ tự do (đường dẫn, tên file ảnh, alt...) có chứa "từ" khớp thương hiệu không. */
    static boolean textMatches(String text, List<String> tokens) {
        if (text == null) return false;
        for (String part : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (!part.isEmpty() && matchesAny(part, tokens)) return true;
        }
        return false;
    }

    private static boolean matchesAny(String part, List<String> tokens) {
        for (String t : tokens) {
            if (partMatches(part, t)) return true;
        }
        return false;
    }
}
