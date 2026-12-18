package app.mocvideo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Bộ lọc đọc danh sách quảng cáo định dạng Adblock Plus (ví dụ ABPVN): quy tắc chặn yêu cầu mạng và quy tắc ẩn phần tử.
 * Lớp thuần Java, không phụ thuộc Android, dựng xong thì chỉ đọc nên dùng được từ nhiều luồng.
 *
 * Hỗ trợ:
 *  - quy tắc mạng: "||tenmien^", "|dau", "cuoi|", ký tự "*" và "^", ngoại lệ "@@";
 *    tùy chọn: loại tài nguyên (script, image, stylesheet, xmlhttprequest, subdocument, media, font, other, có thể phủ định bằng "~"),
 *    third-party / ~third-party, domain=a.com|~b.com, important, và (chỉ ở ngoại lệ) document, generichide, elemhide
 *  - quy tắc ẩn phần tử: "##bo-chon" chung hoặc theo trang ("a.com,~b.com##bo-chon"), ngoại lệ "#@#"
 * Quy tắc không hỗ trợ (popup, csp, rewrite, redirect, removeparam, biểu thức chính quy, bộ chọn mở rộng của ABP/uBlock...)
 * bị bỏ qua hẳn chứ không áp dụng nửa vời, để không chặn nhầm.
 */
final class AbpFilter {
    static final int T_SCRIPT = 1;
    static final int T_IMAGE = 1 << 1;
    static final int T_STYLESHEET = 1 << 2;
    static final int T_XHR = 1 << 3;
    static final int T_SUBDOCUMENT = 1 << 4;
    static final int T_MEDIA = 1 << 5;
    static final int T_FONT = 1 << 6;
    static final int T_OTHER = 1 << 7;
    static final int T_DOCUMENT = 1 << 8;

    /** Danh sách có ít quy tắc hơn mức này thì coi là hỏng (ví dụ trang báo lỗi) và bỏ qua. */
    static final int MIN_RULES = 200;

    private static final int LEFT_NONE = 0;
    private static final int LEFT_URL = 1;
    private static final int LEFT_HOST = 2;

    private static final class Rule {
        String[] segs;
        int left;
        boolean right;
        int types;      // 0 = mọi loại
        int notTypes;
        int party;      // 0 = bất kỳ, 1 = chỉ bên thứ ba, 2 = chỉ cùng trang
        String[] incDomains = new String[0];
        String[] excDomains = new String[0];
        boolean important;
        String needle = "";
    }

    private static final class Cos {
        String selector;
        String[] inc = new String[0];
        String[] exc = new String[0];
    }

    private final Map<String, List<Rule>> blockByHost = new HashMap<String, List<Rule>>();
    private final List<Rule> blockOther = new ArrayList<Rule>();
    private final Map<String, List<Rule>> allowByHost = new HashMap<String, List<Rule>>();
    private final List<Rule> allowOther = new ArrayList<Rule>();
    private final Set<String> allowDocument = new HashSet<String>();
    private final Set<String> genericHide = new HashSet<String>();
    private final Set<String> elemHide = new HashSet<String>();
    private final List<Cos> genericCos = new ArrayList<Cos>();
    private final Map<String, List<Cos>> cosByDomain = new HashMap<String, List<Cos>>();
    private final Map<String, List<Cos>> cosExceptions = new HashMap<String, List<Cos>>();

    private int networkRules;
    private int allowRules;
    private int cosmeticRules;
    private int skipped;
    private boolean headerOk;
    private String version = "";

    // ---------------------------------------------------------------- thông tin

    /** Số quy tắc chặn yêu cầu mạng đang dùng. */
    int networkRuleCount() {
        return networkRules;
    }

    /** Số quy tắc ngoại lệ mạng (@@) đang dùng. */
    int allowRuleCount() {
        return allowRules;
    }

    /** Số quy tắc ẩn phần tử đang dùng (chưa tính ngoại lệ). */
    int cosmeticRuleCount() {
        return cosmeticRules;
    }

    /** Số dòng có quy tắc nhưng app chưa hỗ trợ nên bỏ qua. */
    int skippedCount() {
        return skipped;
    }

    int totalRuleCount() {
        return networkRules + allowRules + cosmeticRules;
    }

    /** Dòng "! Version:" của danh sách, rỗng nếu không có. */
    String version() {
        return version;
    }

    /** Dòng đầu có dạng "[Adblock ...]". */
    boolean headerOk() {
        return headerOk;
    }

    /** Danh sách trông như một danh sách ABP đầy đủ: có dòng tiêu đề "[Adblock" và đủ số quy tắc. */
    boolean isHealthy() {
        return headerOk && totalRuleCount() >= MIN_RULES;
    }

    // ---------------------------------------------------------------- đọc danh sách

    /** Đọc và kiểm tra: ném lỗi nếu nội dung không giống một danh sách ABP đầy đủ (ví dụ trang báo lỗi tải về nhầm). */
    static AbpFilter parseChecked(String text) throws java.io.IOException {
        AbpFilter f = parse(text);
        if (!f.headerOk()) throw new java.io.IOException("Không phải danh sách bộ lọc");
        if (f.totalRuleCount() < MIN_RULES) throw new java.io.IOException("Danh sách chỉ có " + f.totalRuleCount() + " quy tắc, bỏ qua");
        return f;
    }

    static AbpFilter parse(String text) {
        AbpFilter f = new AbpFilter();
        if (text == null) return f;
        int n = text.length();
        int start = 0;
        boolean first = true;
        while (start <= n) {
            int end = text.indexOf('\n', start);
            if (end < 0) end = n;
            String line = text.substring(start, end);
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (first) {
                String head = line.trim();
                if (head.startsWith("\uFEFF")) head = head.substring(1);
                f.headerOk = head.regionMatches(true, 0, "[adblock", 0, 8);
                first = false;
            }
            f.addLine(line);
            start = end + 1;
        }
        return f;
    }

    private void addLine(String raw) {
        String line = raw.trim();
        if (line.isEmpty()) return;
        char c0 = line.charAt(0);
        if (c0 == '[') return;
        if (c0 == '!') {
            if (line.regionMatches(true, 0, "! version:", 0, 10)) version = line.substring(10).trim();
            return;
        }
        int h = cosmeticMark(line);
        if (h >= 0) {
            addCosmetic(line, h);
            return;
        }
        addNetwork(line);
    }

    /** Vị trí dấu "#" mở đầu phần ẩn phần tử, hoặc -1 nếu dòng là quy tắc mạng. */
    private static int cosmeticMark(String line) {
        int i = line.indexOf('#');
        while (i >= 0) {
            if (line.startsWith("##", i) || line.startsWith("#@#", i)
                    || line.startsWith("#?#", i) || line.startsWith("#@?#", i)
                    || line.startsWith("#$#", i) || line.startsWith("#@$#", i)
                    || line.startsWith("#%#", i) || line.startsWith("#@%#", i)) {
                for (int k = 0; k < i; k++) { // phần trước dấu # phải là danh sách tên miền
                    char ch = line.charAt(k);
                    boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                            || ch == '.' || ch == ',' || ch == '~' || ch == '-' || ch == '_' || ch == '*';
                    if (!ok) return -1;
                }
                return i;
            }
            i = line.indexOf('#', i + 1);
        }
        return -1;
    }

    // ---------------------------------------------------------------- quy tắc ẩn phần tử

    private void addCosmetic(String line, int h) {
        boolean except;
        int selStart;
        if (line.startsWith("##", h)) {
            except = false;
            selStart = h + 2;
        } else if (line.startsWith("#@#", h)) {
            except = true;
            selStart = h + 3;
        } else {
            skipped++; // dạng mở rộng (#?#, #$#, #%#...)
            return;
        }
        String selector = line.substring(selStart).trim();
        if (selector.isEmpty() || !selectorUsable(selector)) {
            skipped++;
            return;
        }
        Cos c = new Cos();
        c.selector = selector;
        List<String> inc = new ArrayList<String>();
        List<String> exc = new ArrayList<String>();
        if (h > 0) {
            String[] parts = line.substring(0, h).split(",");
            for (String p : parts) {
                String d = p.trim().toLowerCase(Locale.ROOT);
                if (d.isEmpty()) continue;
                if (d.charAt(0) == '~') {
                    if (d.length() > 1) exc.add(d.substring(1));
                } else {
                    inc.add(d);
                }
            }
        }
        c.inc = inc.toArray(new String[0]);
        c.exc = exc.toArray(new String[0]);
        if (except) {
            List<Cos> list = cosExceptions.get(selector);
            if (list == null) {
                list = new ArrayList<Cos>();
                cosExceptions.put(selector, list);
            }
            list.add(c);
            return;
        }
        cosmeticRules++;
        boolean wildcard = false;
        for (String d : c.inc) if (d.indexOf('*') >= 0) wildcard = true;
        if (c.inc.length == 0 || wildcard) {
            genericCos.add(c);
        } else {
            for (String d : c.inc) {
                List<Cos> list = cosByDomain.get(d);
                if (list == null) {
                    list = new ArrayList<Cos>();
                    cosByDomain.put(d, list);
                }
                list.add(c);
            }
        }
    }

    /** Bộ chọn dùng được trong CSS thường: loại các bộ chọn mở rộng của ABP/uBlock và ký tự có thể phá cú pháp CSS. */
    private static boolean selectorUsable(String s) {
        if (s.indexOf('{') >= 0 || s.indexOf('}') >= 0 || s.indexOf('<') >= 0 || s.contains("/*")
                || s.indexOf('\u2028') >= 0 || s.indexOf('\u2029') >= 0 || s.indexOf('\\') == s.length() - 1) {
            return false;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        String[] banned = {":-abp-", ":has-text(", ":contains(", ":xpath(", ":matches-css", ":matches-attr", ":matches-path",
                ":matches-media", ":properties(", ":style(", ":remove(", ":upward(", ":nth-ancestor(", ":min-text-length(",
                ":others(", ":watch-attr(", ":if(", ":if-not(", ":not-has(", ":-moz-", ":has-sibling("};
        for (String b : banned) if (lower.contains(b)) return false;
        return true;
    }

    // ---------------------------------------------------------------- quy tắc mạng

    private void addNetwork(String line) {
        boolean allow = false;
        if (line.startsWith("@@")) {
            allow = true;
            line = line.substring(2);
        }
        String pattern = line;
        String options = "";
        int dollar = line.lastIndexOf('$');
        if (dollar >= 0 && optionsLookValid(line.substring(dollar + 1))) {
            pattern = line.substring(0, dollar);
            options = line.substring(dollar + 1);
        }
        pattern = pattern.trim();
        if (pattern.length() > 1 && pattern.charAt(0) == '/' && pattern.charAt(pattern.length() - 1) == '/') {
            skipped++; // biểu thức chính quy
            return;
        }
        Rule r = new Rule();
        List<String> inc = new ArrayList<String>();
        List<String> exc = new ArrayList<String>();
        boolean optDocument = false, optGenericHide = false, optElemHide = false;
        if (!options.isEmpty()) {
            for (String o : options.split(",")) {
                String opt = o.trim().toLowerCase(Locale.ROOT);
                if (opt.isEmpty()) continue;
                boolean neg = opt.charAt(0) == '~';
                String name = neg ? opt.substring(1) : opt;
                String value = "";
                int eq = name.indexOf('=');
                if (eq >= 0) {
                    value = name.substring(eq + 1);
                    name = name.substring(0, eq);
                }
                if (name.equals("domain")) {
                    if (neg) {
                        skipped++;
                        return;
                    }
                    for (String d : value.split("\\|")) {
                        d = d.trim();
                        if (d.isEmpty()) continue;
                        if (d.charAt(0) == '~') {
                            if (d.length() > 1) exc.add(d.substring(1));
                        } else {
                            inc.add(d);
                        }
                    }
                    continue;
                }
                if (name.equals("third-party") || name.equals("3p")) {
                    r.party = neg ? 2 : 1;
                    continue;
                }
                if (name.equals("first-party") || name.equals("1p")) {
                    r.party = neg ? 1 : 2;
                    continue;
                }
                if (name.equals("important") && !neg) {
                    r.important = true;
                    continue;
                }
                if (name.equals("generichide") && allow && !neg) {
                    optGenericHide = true;
                    continue;
                }
                if (name.equals("elemhide") && allow && !neg) {
                    optElemHide = true;
                    continue;
                }
                if (name.equals("document") && allow && !neg) {
                    optDocument = true;
                    continue;
                }
                int type = typeOfName(name);
                if (type != 0 && value.isEmpty()) {
                    if (neg) r.notTypes |= type;
                    else r.types |= type;
                    continue;
                }
                skipped++; // popup, csp, rewrite, redirect, removeparam, match-case, denyallow...
                return;
            }
        }
        r.incDomains = inc.toArray(new String[0]);
        r.excDomains = exc.toArray(new String[0]);

        if (allow && (optDocument || optGenericHide || optElemHide)) {
            String host = hostOfPattern(pattern);
            if (host == null) {
                skipped++;
                return;
            }
            if (optDocument) allowDocument.add(host);
            if (optGenericHide) genericHide.add(host);
            if (optElemHide) elemHide.add(host);
            allowRules++;
            return;
        }

        if (!compilePattern(r, pattern)) {
            skipped++;
            return;
        }
        // Quy tắc không có mẫu sẽ khớp mọi địa chỉ: chỉ chấp nhận khi giới hạn theo trang bằng domain=.
        boolean emptyPattern = true;
        for (String seg : r.segs) if (!seg.isEmpty()) emptyPattern = false;
        if (emptyPattern && r.incDomains.length == 0) {
            skipped++;
            return;
        }
        String key = hostKey(r);
        if (allow) {
            allowRules++;
            put(key, r, allowByHost, allowOther);
        } else {
            networkRules++;
            put(key, r, blockByHost, blockOther);
        }
    }

    private static void put(String key, Rule r, Map<String, List<Rule>> byHost, List<Rule> other) {
        if (key == null) {
            other.add(r);
            return;
        }
        List<Rule> list = byHost.get(key);
        if (list == null) {
            list = new ArrayList<Rule>(2);
            byHost.put(key, list);
        }
        list.add(r);
    }

    /** Phần sau dấu $ có đúng dạng danh sách tùy chọn (và không phải một phần của đường dẫn). */
    private static boolean optionsLookValid(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || ch == '-' || ch == '_' || ch == '~' || ch == '=' || ch == '|' || ch == ',' || ch == '.' || ch == ':'
                    || ch == '*' || ch == ' ';
            if (!ok) return false;
        }
        return true;
    }

    private static int typeOfName(String name) {
        if (name.equals("script")) return T_SCRIPT;
        if (name.equals("image")) return T_IMAGE;
        if (name.equals("stylesheet") || name.equals("css")) return T_STYLESHEET;
        if (name.equals("xmlhttprequest") || name.equals("xhr")) return T_XHR;
        if (name.equals("subdocument") || name.equals("frame")) return T_SUBDOCUMENT;
        if (name.equals("media")) return T_MEDIA;
        if (name.equals("font")) return T_FONT;
        if (name.equals("other") || name.equals("object") || name.equals("ping") || name.equals("websocket")) return T_OTHER;
        return 0;
    }

    /** Tên miền ở đầu mẫu dạng "||tenmien..." hoặc "tenmien" (cho ngoại lệ generichide/document), null nếu không rút ra được. */
    private static String hostOfPattern(String pattern) {
        String p = pattern;
        if (p.startsWith("||")) p = p.substring(2);
        else if (p.startsWith("|")) p = p.substring(1);
        int end = 0;
        while (end < p.length()) {
            char ch = p.charAt(end);
            if (ch == '/' || ch == '^' || ch == '*' || ch == '?' || ch == ':' || ch == '|') break;
            end++;
        }
        String host = p.substring(0, end).toLowerCase(Locale.ROOT);
        if (host.indexOf('.') < 0 || host.endsWith(".")) return null;
        return host;
    }

    private static boolean compilePattern(Rule r, String pattern) {
        String p = pattern.toLowerCase(Locale.ROOT);
        r.left = LEFT_NONE;
        if (p.startsWith("||")) {
            r.left = LEFT_HOST;
            p = p.substring(2);
        } else if (p.startsWith("|")) {
            r.left = LEFT_URL;
            p = p.substring(1);
        }
        r.right = false;
        if (p.endsWith("|")) {
            r.right = true;
            p = p.substring(0, p.length() - 1);
        }
        if (p.startsWith("*")) {
            r.left = LEFT_NONE;
            while (p.startsWith("*")) p = p.substring(1);
        }
        if (p.endsWith("*")) {
            r.right = false;
            while (p.endsWith("*")) p = p.substring(0, p.length() - 1);
        }
        if (p.indexOf('|') >= 0 || p.indexOf(' ') >= 0) return false; // dấu | giữa mẫu là hiếm, không đoán
        String[] segs = p.split("\\*", -1);
        r.segs = segs;
        String best = "";
        for (String seg : segs) {
            int from = 0;
            for (int i = 0; i <= seg.length(); i++) {
                if (i == seg.length() || seg.charAt(i) == '^') {
                    if (i - from > best.length()) best = seg.substring(from, i);
                    from = i + 1;
                }
            }
        }
        r.needle = best.length() >= 3 ? best : "";
        return true;
    }

    /** Khóa tên miền để tra nhanh: chỉ có ở mẫu "||tenmien/..." đầy đủ tên miền. */
    private static String hostKey(Rule r) {
        if (r.left != LEFT_HOST || r.segs.length == 0) return null;
        String first = r.segs[0];
        int end = 0;
        while (end < first.length()) {
            char ch = first.charAt(end);
            if (ch == '/' || ch == '^' || ch == '?' || ch == ':') break;
            end++;
        }
        if (end == 0) return null;
        if (end == first.length() && r.segs.length > 1) return null; // sau tên miền là dấu * nên tên miền chưa chắc đã hết
        String key = first.substring(0, end);
        if (key.indexOf('.') < 0 || key.endsWith(".") || key.indexOf('*') >= 0) return null;
        return key;
    }

    // ---------------------------------------------------------------- khớp quy tắc mạng

    /** Đoán loại tài nguyên từ địa chỉ và dòng Accept (có thể null). Trả về tập bit T_*. */
    static int guessType(String url, String accept, boolean mainFrame) {
        if (mainFrame) return T_DOCUMENT;
        String path = url == null ? "" : url;
        int cut = path.indexOf('?');
        if (cut >= 0) path = path.substring(0, cut);
        cut = path.indexOf('#');
        if (cut >= 0) path = path.substring(0, cut);
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        if (dot > slash && dot >= 0 && path.length() - dot <= 6) {
            String ext = path.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (ext.equals("js") || ext.equals("mjs")) return T_SCRIPT;
            if (ext.equals("css")) return T_STYLESHEET;
            if (ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("gif") || ext.equals("webp")
                    || ext.equals("svg") || ext.equals("ico") || ext.equals("bmp") || ext.equals("avif") || ext.equals("apng")
                    || ext.equals("jfif")) return T_IMAGE;
            if (ext.equals("woff") || ext.equals("woff2") || ext.equals("ttf") || ext.equals("otf") || ext.equals("eot")) return T_FONT;
            if (ext.equals("mp4") || ext.equals("webm") || ext.equals("mp3") || ext.equals("m4a") || ext.equals("ogg")
                    || ext.equals("oga") || ext.equals("ogv") || ext.equals("m3u8") || ext.equals("mpd") || ext.equals("m4s")
                    || ext.equals("wav") || ext.equals("aac") || ext.equals("flac") || ext.equals("mov") || ext.equals("mkv")) return T_MEDIA;
            if (ext.equals("html") || ext.equals("htm")) return T_SUBDOCUMENT;
            if (ext.equals("json") || ext.equals("xml") || ext.equals("txt")) return T_XHR | T_OTHER;
        }
        if (accept != null) {
            String a = accept.toLowerCase(Locale.ROOT);
            if (a.contains("text/html")) return T_SUBDOCUMENT;
            if (a.contains("image/")) return T_IMAGE;
            if (a.contains("text/css")) return T_STYLESHEET;
            if (a.contains("javascript")) return T_SCRIPT;
            if (a.startsWith("video/") || a.startsWith("audio/")) return T_MEDIA;
            if (a.startsWith("font/")) return T_FONT;
        }
        return T_SCRIPT | T_XHR | T_OTHER;
    }

    /**
     * Yêu cầu này có bị chặn không.
     * @param url        địa chỉ đầy đủ của yêu cầu
     * @param host       tên miền của yêu cầu
     * @param pageHost   tên miền của trang đang mở (rỗng nếu không biết)
     * @param type       tập bit T_* (xem guessType)
     */
    boolean blocks(String url, String host, String pageHost, int type) {
        if (url == null || host == null || host.isEmpty()) return false;
        if (type == T_DOCUMENT) return false; // không bao giờ chặn chính trang đang mở
        if (networkRules == 0) return false;
        String u = url.toLowerCase(Locale.ROOT);
        String h = host.toLowerCase(Locale.ROOT);
        String page = pageHost == null ? "" : pageHost.toLowerCase(Locale.ROOT);
        if (!page.isEmpty() && inSet(allowDocument, page)) return false;
        boolean third = !page.isEmpty() && !sameSite(h, page);
        Rule hit = findMatch(blockByHost, blockOther, u, h, page, type, third, false);
        if (hit == null) return false;
        if (hit.important) return true;
        if (findMatch(blockByHost, blockOther, u, h, page, type, third, true) != null) return true; // có quy tắc important khác
        return findMatch(allowByHost, allowOther, u, h, page, type, third, false) == null;
    }

    private static Rule findMatch(Map<String, List<Rule>> byHost, List<Rule> other, String u, String host, String page,
                                  int type, boolean third, boolean onlyImportant) {
        String key = host;
        while (true) {
            List<Rule> list = byHost.get(key);
            if (list != null) {
                for (Rule r : list) {
                    if ((!onlyImportant || r.important) && ruleApplies(r, u, host, page, type, third)) return r;
                }
            }
            int dot = key.indexOf('.');
            if (dot < 0) break;
            key = key.substring(dot + 1);
        }
        for (Rule r : other) {
            if ((!onlyImportant || r.important) && ruleApplies(r, u, host, page, type, third)) return r;
        }
        return null;
    }

    private static boolean ruleApplies(Rule r, String u, String host, String page, int type, boolean third) {
        if (r.types != 0 && (r.types & type) == 0) return false;
        if (r.notTypes != 0 && (type & ~r.notTypes) == 0) return false;
        if (r.party != 0) {
            if (page.isEmpty()) return false; // không biết trang nào thì không đoán bên thứ ba hay không
            if (r.party == 1 && !third) return false;
            if (r.party == 2 && third) return false;
        }
        if (r.incDomains.length > 0) {
            if (page.isEmpty() || !matchesAny(r.incDomains, page)) return false;
        }
        if (r.excDomains.length > 0 && !page.isEmpty() && matchesAny(r.excDomains, page)) return false;
        if (!r.needle.isEmpty() && !u.contains(r.needle)) return false;
        return matchUrl(r, u);
    }

    private static boolean matchesAny(String[] domains, String host) {
        for (String d : domains) {
            if (d.indexOf('*') >= 0) {
                if (wildcardHostMatches(d, host)) return true;
            } else if (host.equals(d) || host.endsWith("." + d)) {
                return true;
            }
        }
        return false;
    }

    /** Mục dạng "ten.*" khớp tên miền có nhãn "ten" đứng ngay trước phần đuôi miền. */
    private static boolean wildcardHostMatches(String entry, String host) {
        if (!entry.endsWith(".*")) return false;
        String base = entry.substring(0, entry.length() - 2);
        if (base.isEmpty() || base.indexOf('*') >= 0) return false;
        return host.startsWith(base + ".") || host.contains("." + base + ".");
    }

    private static boolean inSet(Set<String> set, String host) {
        String key = host;
        while (true) {
            if (set.contains(key)) return true;
            int dot = key.indexOf('.');
            if (dot < 0) return false;
            key = key.substring(dot + 1);
        }
    }

    /** Cùng một trang chủ (so theo tên miền gốc, có xử lý đuôi kép như com.vn). */
    static boolean sameSite(String a, String b) {
        return baseDomain(a).equals(baseDomain(b));
    }

    static String baseDomain(String host) {
        if (host == null) return "";
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        String[] labels = h.split("\\.");
        int n = labels.length;
        if (n <= 2) return h;
        boolean isIp = true;
        for (String l : labels) {
            if (l.isEmpty() || !Character.isDigit(l.charAt(0))) isIp = false;
        }
        if (isIp) return h;
        String tld = labels[n - 1];
        String sld = labels[n - 2];
        int take = 2;
        if (tld.length() == 2 && (sld.equals("com") || sld.equals("net") || sld.equals("org") || sld.equals("edu")
                || sld.equals("gov") || sld.equals("co") || sld.equals("ac") || sld.equals("ne") || sld.equals("or"))) {
            take = 3;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = n - take; i < n; i++) {
            if (sb.length() > 0) sb.append('.');
            sb.append(labels[i]);
        }
        return sb.toString();
    }

    // ---- so mẫu với địa chỉ

    private static boolean matchUrl(Rule r, String u) {
        String[] segs = r.segs;
        int n = segs.length;
        if (r.left == LEFT_NONE) return rest(r, 0, 0, u);
        String first = segs[0];
        if (r.left == LEFT_URL) {
            int e = segMatch(first, u, 0);
            if (e < 0) return false;
            if (n == 1) return !r.right || e == u.length();
            return rest(r, 1, e, u);
        }
        // "||": bắt đầu ngay sau "://" hoặc ngay sau một dấu chấm trong phần tên miền
        int hostStart = u.indexOf("://");
        hostStart = hostStart < 0 ? 0 : hostStart + 3;
        int hostEnd = hostStart;
        while (hostEnd < u.length()) {
            char ch = u.charAt(hostEnd);
            if (ch == '/' || ch == '?' || ch == '#') break;
            hostEnd++;
        }
        int s = hostStart;
        while (s <= hostEnd) {
            if (s == hostStart || u.charAt(s - 1) == '.') {
                int e = segMatch(first, u, s);
                if (e >= 0) {
                    if (n == 1) {
                        if (!r.right || e == u.length()) return true;
                    } else if (rest(r, 1, e, u)) {
                        return true;
                    }
                }
            }
            s++;
        }
        return false;
    }

    /** Các đoạn từ chỉ số i trở đi, mỗi đoạn tìm lần xuất hiện sớm nhất sau vị trí pos. */
    private static boolean rest(Rule r, int i, int pos, String u) {
        String[] segs = r.segs;
        int n = segs.length;
        for (; i < n; i++) {
            String seg = segs[i];
            boolean last = i == n - 1;
            if (seg.isEmpty()) continue;
            if (last && r.right) {
                for (int s = pos; s <= u.length(); s++) {
                    if (segMatch(seg, u, s) == u.length()) return true;
                }
                return false;
            }
            int found = -1;
            for (int s = pos; s <= u.length(); s++) {
                int e = segMatch(seg, u, s);
                if (e >= 0) {
                    found = e;
                    break;
                }
            }
            if (found < 0) return false;
            pos = found;
        }
        return true;
    }

    /** Khớp đoạn (không có dấu *) tại vị trí s; trả về vị trí ngay sau chỗ khớp hoặc -1. */
    private static int segMatch(String seg, String u, int s) {
        int ui = s;
        int len = u.length();
        for (int i = 0; i < seg.length(); i++) {
            char c = seg.charAt(i);
            if (c == '^') {
                if (ui == len) continue; // hết địa chỉ cũng tính là ký tự phân cách (không ăn ký tự nào)
                if (!isSeparator(u.charAt(ui))) return -1;
                ui++;
            } else {
                if (ui >= len || u.charAt(ui) != c) return -1;
                ui++;
            }
        }
        return ui;
    }

    private static boolean isSeparator(char c) {
        boolean word = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                || c == '_' || c == '-' || c == '.' || c == '%';
        return !word;
    }

    // ---------------------------------------------------------------- ẩn phần tử

    /**
     * CSS ẩn phần tử cho một trang: mỗi bộ chọn là một luật riêng để một bộ chọn hỏng không làm hỏng các bộ chọn khác.
     * Rỗng nếu không có gì cần ẩn.
     */
    String cosmeticCss(String pageHost) {
        if (pageHost == null) return "";
        String host = pageHost.toLowerCase(Locale.ROOT);
        if (host.isEmpty()) return "";
        if (inSet(allowDocument, host) || inSet(elemHide, host)) return "";
        LinkedHashSet<String> sels = new LinkedHashSet<String>();
        if (!inSet(genericHide, host)) {
            for (Cos c : genericCos) {
                if (domainOk(c, host) && !excepted(c.selector, host)) sels.add(c.selector);
            }
        }
        String key = host;
        while (true) {
            List<Cos> list = cosByDomain.get(key);
            if (list != null) {
                for (Cos c : list) {
                    if (domainOk(c, host) && !excepted(c.selector, host)) sels.add(c.selector);
                }
            }
            int dot = key.indexOf('.');
            if (dot < 0) break;
            key = key.substring(dot + 1);
        }
        if (sels.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String s : sels) sb.append(s).append("{display:none!important}\n");
        return sb.toString();
    }

    private static boolean domainOk(Cos c, String host) {
        if (c.inc.length > 0 && !matchesAny(c.inc, host)) return false;
        return c.exc.length == 0 || !matchesAny(c.exc, host);
    }

    private boolean excepted(String selector, String host) {
        List<Cos> list = cosExceptions.get(selector);
        if (list == null) return false;
        for (Cos c : list) if (domainOk(c, host)) return true;
        return false;
    }

    /**
     * Đoạn JS gắn CSS ẩn phần tử của trang vào trang; chạy lại thì thay bản cũ, không chồng thêm.
     * Rỗng nếu trang không có gì cần ẩn.
     */
    String cosmeticJs(String pageHost) {
        String css = cosmeticCss(pageHost);
        if (css.isEmpty()) return "";
        return "(function(){try{var id='__mocAbpCss';var o=document.getElementById(id);if(o&&o.parentNode)o.parentNode.removeChild(o);"
                + "var s=document.createElement('style');s.id=id;s.textContent=" + jsQuote(css) + ";"
                + "(document.head||document.documentElement).appendChild(s);}catch(e){}})();";
    }

    /** Chuỗi JS trong nháy đơn, an toàn với mọi ký tự (kể cả xuống dòng, nháy, gạch chéo ngược, U+2028). */
    static String jsQuote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append('\'');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '\'': sb.append("\\'"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\u2028': sb.append("\\u2028"); break;
                case '\u2029': sb.append("\\u2029"); break;
                case '<': sb.append("\\x3c"); break;
                default:
                    if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\x%02x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('\'');
        return sb.toString();
    }
}
