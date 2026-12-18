package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dấu trang của trình duyệt: trang nào, tên gì, lưu lúc nào. Mới thêm ở đầu, tối đa {@link #MAX} mục.
 * Lớp thuần Java: nơi lưu trữ đưa vào qua {@link WebHistory.Storage}.
 */
final class Bookmarks {

    static final class Entry {
        final String url, title;
        final long time;

        Entry(String url, String title, long time) {
            this.url = url;
            this.title = title;
            this.time = time;
        }
    }

    static final int MAX = 500;

    private final WebHistory.Storage storage;
    private List<Entry> items; // mới nhất ở đầu, nạp lười từ storage

    Bookmarks(WebHistory.Storage storage) {
        this.storage = storage;
    }

    /**
     * Dạng chuẩn để so hai địa chỉ: chỉ http/https, bỏ #mảnh, tên miền viết thường, bỏ dấu / cuối khi không có
     * phần ?truy vấn. Trả null nếu không dùng làm dấu trang được.
     */
    static String canonical(String url) {
        String u = WebHistory.normalize(url);
        if (u == null) return null;
        int schemeEnd = u.indexOf("//") + 2;
        int hostEnd = u.length();
        for (int i = schemeEnd; i < u.length(); i++) {
            char c = u.charAt(i);
            if (c == '/' || c == '?') {
                hostEnd = i;
                break;
            }
        }
        String head = u.substring(0, hostEnd).toLowerCase(Locale.ROOT);
        String tail = u.substring(hostEnd);
        if (tail.indexOf('?') < 0 && tail.endsWith("/")) tail = tail.substring(0, tail.length() - 1);
        return head + tail;
    }

    private static String cleanTitle(String title, String url) {
        String t = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (t.length() > 200) t = t.substring(0, 200);
        return t.isEmpty() ? Shortcuts.hostLabel(url) : t;
    }

    synchronized boolean contains(String url) {
        return indexOf(load(), url) >= 0;
    }

    /** Thêm vào đầu danh sách. False nếu địa chỉ không hợp lệ hoặc đã có (đã có thì chỉ cập nhật tên nếu có tên mới). */
    synchronized boolean add(String url, String title, long now) {
        String key = canonical(url);
        if (key == null) return false;
        List<Entry> all = load();
        int at = indexOf(all, url);
        if (at >= 0) {
            Entry e = all.get(at);
            if (title != null && !title.trim().isEmpty() && !cleanTitle(title, key).equals(e.title)) {
                all.set(at, new Entry(e.url, cleanTitle(title, key), e.time));
                save();
            }
            return false;
        }
        all.add(0, new Entry(key, cleanTitle(title, key), now));
        while (all.size() > MAX) all.remove(all.size() - 1);
        save();
        return true;
    }

    /** Đã có thì bỏ, chưa có thì thêm. Trả true nếu sau đó trang đang là dấu trang. */
    synchronized boolean toggle(String url, String title, long now) {
        if (remove(url)) return false;
        return add(url, title, now);
    }

    synchronized boolean remove(String url) {
        List<Entry> all = load();
        int at = indexOf(all, url);
        if (at < 0) return false;
        all.remove(at);
        save();
        return true;
    }

    /** Mới thêm trước; filter (không phân biệt hoa thường, dấu) lọc theo tên hoặc địa chỉ. */
    synchronized List<Entry> list(String filter) {
        List<Entry> all = load();
        String f = filter == null ? "" : MediaKind.flat(filter).trim();
        if (f.isEmpty()) return new ArrayList<Entry>(all);
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : all) {
            if (MediaKind.flat(e.title + " " + e.url).contains(f)) out.add(e);
        }
        return out;
    }

    synchronized int size() {
        return load().size();
    }

    private static int indexOf(List<Entry> all, String url) {
        String key = canonical(url);
        if (key == null) return -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).url.equals(key)) return i;
        }
        return -1;
    }

    private List<Entry> load() {
        if (items != null) return items;
        List<Entry> out = new ArrayList<Entry>();
        try {
            String raw = storage.load();
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length() && out.size() < MAX; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String u = canonical(o.optString("u", ""));
                    if (u == null) continue;
                    out.add(new Entry(u, cleanTitle(o.optString("t", ""), u), o.optLong("w", 0)));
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
            for (Entry e : items) arr.put(new JSONObject().put("u", e.url).put("t", e.title).put("w", e.time));
            storage.save(arr.toString());
        } catch (Exception ignored) {
        }
    }
}
