package app.mocvideo;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Từ khóa đã tìm ở tab YouTube: mới nhất ở đầu, tối đa {@link #MAX} mục, mỗi mục tối đa {@link #MAX_CHARS} ký tự.
 * Chỉ lưu từ khóa, không bao giờ lưu link. Hai từ khóa chỉ khác hoa thường hay khoảng trắng thừa là một mục.
 * Lớp thuần Java: nơi lưu trữ đưa vào qua {@link WebHistory.Storage}, lưu một mảng JSON các chuỗi.
 */
final class SearchHistory {

    static final int MAX = 100;
    static final int MAX_CHARS = 100;

    /** Một dòng trong hộp gợi ý: từ khóa đã tìm (có nút xóa) hoặc gợi ý của YouTube. */
    static final class Row {
        final String text;
        final boolean fromHistory;

        Row(String text, boolean fromHistory) {
            this.text = text;
            this.fromHistory = fromHistory;
        }
    }

    private final WebHistory.Storage storage;
    private List<String> items; // mới nhất ở đầu, nạp lười từ storage

    SearchHistory(WebHistory.Storage storage) {
        this.storage = storage;
    }

    /** Gộp khoảng trắng thừa, cắt còn {@link #MAX_CHARS} ký tự. Trả null nếu trống hoặc là link. */
    static String clean(String query) {
        if (query == null) return null;
        String s = query.replaceAll("[\\s\\u00A0]+", " ").trim();
        if (s.length() > MAX_CHARS) {
            int end = MAX_CHARS;
            if (Character.isHighSurrogate(s.charAt(end - 1))) end--; // không cắt đôi một ký tự hai nửa
            s = s.substring(0, end).trim();
        }
        if (s.isEmpty() || s.contains("://")) return null;
        return s;
    }

    private static String key(String clean) {
        return clean.toLowerCase(Locale.ROOT);
    }

    /** Ghi một lần tìm. Từ khóa cũ được đưa lên đầu. Trả false nếu bị bỏ qua (trống hoặc là link). */
    synchronized boolean record(String query) {
        String q = clean(query);
        if (q == null) return false;
        List<String> all = load();
        String k = key(q);
        for (int i = 0; i < all.size(); i++) {
            if (key(all.get(i)).equals(k)) {
                all.remove(i);
                break;
            }
        }
        all.add(0, q);
        while (all.size() > MAX) all.remove(all.size() - 1);
        save();
        return true;
    }

    /** Xóa một từ khóa (không phân biệt hoa thường). Trả true nếu có xóa. */
    synchronized boolean remove(String query) {
        String q = clean(query);
        if (q == null) return false;
        List<String> all = load();
        String k = key(q);
        for (int i = 0; i < all.size(); i++) {
            if (key(all.get(i)).equals(k)) {
                all.remove(i);
                save();
                return true;
            }
        }
        return false;
    }

    /** Tối đa limit từ khóa mới nhất. */
    synchronized List<String> recent(int limit) {
        List<String> all = load();
        return new ArrayList<String>(all.subList(0, Math.max(0, Math.min(limit, all.size()))));
    }

    /**
     * Các từ khóa đã tìm có chứa chữ đang gõ (không phân biệt hoa thường và dấu, nên gõ "nhac" vẫn ra "nhạc"),
     * mới nhất trước, tối đa limit. Chữ gõ trống hoặc chỉ toàn ký hiệu thì không có kết quả.
     */
    synchronized List<String> match(String typed, int limit) {
        List<String> out = new ArrayList<String>();
        String t = typed == null ? "" : typed.trim();
        if (t.isEmpty()) return out;
        String f = MediaKind.flat(t).trim();
        if (f.isEmpty()) return out;
        for (String s : load()) {
            if (out.size() >= limit) break;
            if (MediaKind.flat(s).contains(f)) out.add(s);
        }
        return out;
    }

    /**
     * Gộp thành các dòng của hộp gợi ý: từ khóa đã tìm trước, gợi ý của YouTube sau, bỏ dòng trùng (không phân biệt
     * hoa thường), tổng tối đa limit dòng.
     */
    static List<Row> mix(List<String> history, List<String> suggestions, int limit) {
        List<Row> out = new ArrayList<Row>();
        Set<String> seen = new HashSet<String>();
        addRows(out, seen, history, true, limit);
        addRows(out, seen, suggestions, false, limit);
        return out;
    }

    private static void addRows(List<Row> out, Set<String> seen, List<String> source, boolean fromHistory, int limit) {
        if (source == null) return;
        for (String s : source) {
            if (out.size() >= limit) return;
            String c = clean(s);
            if (c == null || !seen.add(key(c))) continue;
            out.add(new Row(c, fromHistory));
        }
    }

    private List<String> load() {
        if (items != null) return items;
        List<String> out = new ArrayList<String>();
        try {
            String raw = storage.load();
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                Set<String> seen = new HashSet<String>();
                for (int i = 0; i < arr.length() && out.size() < MAX; i++) {
                    String c = clean(arr.optString(i, ""));
                    if (c != null && seen.add(key(c))) out.add(c);
                }
            }
        } catch (Exception ignored) {
        }
        items = out;
        return items;
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (String s : items) arr.put(s);
            storage.save(arr.toString());
        } catch (Exception ignored) {
        }
    }
}
