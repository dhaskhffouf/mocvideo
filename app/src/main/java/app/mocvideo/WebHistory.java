package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Lịch sử duyệt web của tab Web: trang nào, tên gì, lúc nào, vào mấy lần. Mới nhất ở đầu, tối đa {@link #MAX} mục.
 * Lớp thuần Java: nơi lưu trữ đưa vào qua {@link Storage}.
 */
final class WebHistory {

    interface Storage {
        String load();

        void save(String json);
    }

    static final class Entry {
        final String url, title;
        final long time;
        final int visits;

        Entry(String url, String title, long time, int visits) {
            this.url = url;
            this.title = title;
            this.time = time;
            this.visits = visits;
        }
    }

    static final int MAX = 500;
    private static final int MAX_URL = 2000;
    /** Tải lại cùng trang trong khoảng này thì chỉ làm mới, không tính thêm một lần vào. */
    private static final long SAME_VISIT_MS = 30000;

    private final Storage storage;
    private List<Entry> items; // mới nhất ở đầu, nạp lười từ storage

    WebHistory(Storage storage) {
        this.storage = storage;
    }

    /** Chỉ nhận địa chỉ http/https, bỏ phần #mảnh. Trả null nếu không ghi nhận được. */
    static String normalize(String url) {
        if (url == null) return null;
        String u = url.trim();
        String lower = u.toLowerCase(Locale.ROOT);
        if (!(lower.startsWith("https://") || lower.startsWith("http://")) || u.length() > MAX_URL) return null;
        int hash = u.indexOf('#');
        if (hash >= 0) u = u.substring(0, hash);
        String rest = u.substring(u.indexOf("//") + 2);
        return rest.isEmpty() || rest.startsWith("/") ? null : u;
    }

    private static String hostOf(String url) {
        String rest = url.substring(url.indexOf("//") + 2);
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?') {
                end = i;
                break;
            }
        }
        return rest.substring(0, end);
    }

    private static String cleanTitle(String title, String url) {
        String t = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (t.length() > 200) t = t.substring(0, 200);
        return t.isEmpty() ? hostOf(url) : t;
    }

    /** Ghi một lần vào trang. Trả true nếu đã ghi, false nếu bị bỏ qua (không phải http/https). */
    synchronized boolean record(String url, String title, long now) {
        String u = normalize(url);
        if (u == null) return false;
        List<Entry> all = load();
        int visits = 1;
        String name = cleanTitle(title, u);
        for (int i = 0; i < all.size(); i++) {
            Entry e = all.get(i);
            if (!e.url.equals(u)) continue;
            all.remove(i);
            visits = now - e.time < SAME_VISIT_MS ? e.visits : e.visits + 1;
            // Tên chưa có (đang tải) thì giữ tên đã biết
            if (title == null || title.trim().isEmpty()) name = e.title;
            break;
        }
        all.add(0, new Entry(u, name, now, visits));
        while (all.size() > MAX) all.remove(all.size() - 1);
        save();
        return true;
    }

    /** Trang đang xem vừa có tên (tên về sau khi trang đã tải): cập nhật mục mới nhất cùng địa chỉ, không thêm lần vào. */
    synchronized void updateTitle(String url, String title) {
        String u = normalize(url);
        if (u == null || title == null || title.trim().isEmpty()) return;
        List<Entry> all = load();
        if (all.isEmpty() || !all.get(0).url.equals(u)) return;
        Entry e = all.get(0);
        String name = cleanTitle(title, u);
        if (name.equals(e.title)) return;
        all.set(0, new Entry(e.url, name, e.time, e.visits));
        save();
    }

    /** Các mục mới nhất trước; filter (không phân biệt hoa thường, dấu) lọc theo tên hoặc địa chỉ. */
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

    synchronized void remove(String url) {
        List<Entry> all = load();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).url.equals(url)) {
                all.remove(i);
                save();
                return;
            }
        }
    }

    synchronized void clear() {
        items = new ArrayList<Entry>();
        save();
    }

    /** "Hôm nay", "Hôm qua" hoặc ngày/tháng/năm, để chia nhóm trong danh sách. */
    static String dayLabel(long time, long now, TimeZone zone) {
        Calendar t = Calendar.getInstance(zone);
        t.setTimeInMillis(time);
        Calendar n = Calendar.getInstance(zone);
        n.setTimeInMillis(now);
        if (sameDay(t, n)) return "Hôm nay";
        n.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(t, n)) return "Hôm qua";
        return String.format(Locale.ROOT, "%02d/%02d/%d", t.get(Calendar.DAY_OF_MONTH),
                t.get(Calendar.MONTH) + 1, t.get(Calendar.YEAR));
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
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
                    String u = normalize(o.optString("u", ""));
                    if (u == null) continue;
                    out.add(new Entry(u, cleanTitle(o.optString("t", ""), u), o.optLong("w", 0), Math.max(1, o.optInt("n", 1))));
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
            for (Entry e : items) {
                arr.put(new JSONObject().put("u", e.url).put("t", e.title).put("w", e.time).put("n", e.visits));
            }
            storage.save(arr.toString());
        } catch (Exception ignored) {
        }
    }
}
