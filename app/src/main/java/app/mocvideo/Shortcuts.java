package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lối tắt ở trang chủ trình duyệt: ô tròn có chữ cái đầu và tên, bấm để mở trang. Chưa lưu lần nào thì dùng danh
 * sách mặc định; người dùng sửa, xóa hết cũng được (xóa hết khác với chưa lưu). Lớp thuần Java: nơi lưu trữ đưa vào
 * qua {@link WebHistory.Storage}.
 */
final class Shortcuts {

    static final class Item {
        final String title, url;

        Item(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    static final int MAX = 24;
    private static final int MAX_TITLE = 24;

    private final WebHistory.Storage storage;
    private List<Item> items;

    Shortcuts(WebHistory.Storage storage) {
        this.storage = storage;
    }

    static List<Item> defaults() {
        List<Item> d = new ArrayList<Item>();
        d.add(new Item("Google", "https://www.google.com"));
        d.add(new Item("YouTube", "https://m.youtube.com"));
        d.add(new Item("Facebook", "https://m.facebook.com"));
        d.add(new Item("Gemini", "https://gemini.google.com"));
        d.add(new Item("Wikipedia", "https://vi.wikipedia.org"));
        d.add(new Item("Zing MP3", "https://zingmp3.vn"));
        d.add(new Item("VnExpress", "https://vnexpress.net"));
        return d;
    }

    /**
     * Địa chỉ người dùng gõ → địa chỉ đầy đủ. Có http/https thì giữ, không có thì thêm https:// nếu trông giống tên
     * miền (có dấu chấm, không khoảng trắng). Trả null nếu không dùng được (rỗng, có khoảng trắng, scheme lạ).
     */
    static String fixUrl(String input) {
        if (input == null) return null;
        String s = input.trim();
        if (s.isEmpty()) return null;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return null;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://")) return WebHistory.normalize(s);
        if (s.contains("://") || s.startsWith(".") || s.indexOf('.') < 0) return null;
        return WebHistory.normalize("https://" + s);
    }

    /** Tên miền của địa chỉ, bỏ "www." đầu. Địa chỉ không hợp lệ trả về chính nó. */
    static String hostLabel(String url) {
        if (url == null) return "";
        int at = url.indexOf("//");
        if (at < 0) return url;
        String rest = url.substring(at + 2);
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String host = rest.substring(0, end);
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    /** Chữ cái hiện trong ô tròn: chữ đầu của tên (viết hoa), không có thì chữ đầu của tên miền. */
    static String letterOf(Item item) {
        String t = item.title.trim();
        if (t.isEmpty()) t = hostLabel(item.url);
        return t.isEmpty() ? "?" : t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    private static String cleanTitle(String title, String url) {
        String t = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (t.length() > MAX_TITLE) t = t.substring(0, MAX_TITLE).trim();
        return t.isEmpty() ? hostLabel(url) : t;
    }

    synchronized List<Item> list() {
        return new ArrayList<Item>(load());
    }

    synchronized int size() {
        return load().size();
    }

    synchronized boolean isFull() {
        return load().size() >= MAX;
    }

    /** False nếu địa chỉ không dùng được, đã đủ {@link #MAX} ô, hoặc địa chỉ này đã có. */
    synchronized boolean add(String title, String url) {
        String u = fixUrl(url);
        List<Item> all = load();
        if (u == null || all.size() >= MAX || indexOfUrl(all, u, -1) >= 0) return false;
        all.add(new Item(cleanTitle(title, u), u));
        save();
        return true;
    }

    /** Sửa ô số index. False nếu chỉ số sai, địa chỉ không dùng được hoặc trùng với ô khác. */
    synchronized boolean update(int index, String title, String url) {
        List<Item> all = load();
        String u = fixUrl(url);
        if (index < 0 || index >= all.size() || u == null || indexOfUrl(all, u, index) >= 0) return false;
        all.set(index, new Item(cleanTitle(title, u), u));
        save();
        return true;
    }

    synchronized boolean remove(int index) {
        List<Item> all = load();
        if (index < 0 || index >= all.size()) return false;
        all.remove(index);
        save();
        return true;
    }

    /** Về danh sách mặc định. */
    synchronized void reset() {
        items = defaults();
        save();
    }

    private static int indexOfUrl(List<Item> all, String url, int skip) {
        for (int i = 0; i < all.size(); i++) {
            if (i != skip && Bookmarks.canonical(all.get(i).url) != null
                    && Bookmarks.canonical(all.get(i).url).equals(Bookmarks.canonical(url))) return i;
        }
        return -1;
    }

    private List<Item> load() {
        if (items != null) return items;
        List<Item> out = null;
        try {
            String raw = storage.load();
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                out = new ArrayList<Item>();
                for (int i = 0; i < arr.length() && out.size() < MAX; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String u = fixUrl(o.optString("u", ""));
                    if (u == null) continue;
                    out.add(new Item(cleanTitle(o.optString("t", ""), u), u));
                }
            }
        } catch (Exception ignored) {
            out = null; // dữ liệu hỏng: dùng lại danh sách mặc định
        }
        items = out != null ? out : defaults();
        return items;
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) arr.put(new JSONObject().put("t", it.title).put("u", it.url));
            storage.save(arr.toString());
        } catch (Exception ignored) {
        }
    }
}
