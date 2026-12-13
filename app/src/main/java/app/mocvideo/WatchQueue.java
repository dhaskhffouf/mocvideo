package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Hàng đợi "Xem sau": danh sách video người dùng chọn để phát lần lượt. Lớp thuần Java, không phụ thuộc Android:
 * nơi lưu trữ đưa vào qua {@link Storage} (SharedPreferences ở app, bộ nhớ giả ở test). Mỗi thay đổi được lưu ngay.
 */
final class WatchQueue {

    /** Nơi giữ chuỗi JSON. */
    interface Storage {
        String load();

        void save(String json);
    }

    /** Một video trong hàng đợi. */
    static final class Entry {
        final String id, url, title, thumbnail;
        final long durationMs;

        Entry(String id, String url, String title, String thumbnail, long durationMs) {
            this.id = id;
            this.url = url;
            this.title = title == null ? "" : title;
            this.thumbnail = thumbnail;
            this.durationMs = Math.max(0, durationMs);
        }
    }

    static final int MAX = 100;
    /** Kết quả của {@link #add}. */
    static final int ADDED = 1, EXISTS = 0, FULL = -1, INVALID = -2;

    private final Storage storage;
    private final List<Entry> items = new ArrayList<Entry>();

    WatchQueue(Storage storage) {
        this.storage = storage;
        load();
    }

    private void load() {
        String json = storage == null ? null : storage.load();
        if (json == null || json.isEmpty()) return;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length() && items.size() < MAX; i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "");
                String url = o.optString("url", "");
                if (id.isEmpty() || url.isEmpty() || indexOf(id) >= 0) continue;
                String thumb = o.optString("thumb", "");
                items.add(new Entry(id, url, o.optString("title", ""), thumb.isEmpty() ? null : thumb,
                        o.optLong("dur", 0)));
            }
        } catch (Exception ignored) {
            items.clear(); // dữ liệu hỏng thì bắt đầu lại từ hàng đợi trống
        }
    }

    private void save() {
        if (storage == null) return;
        JSONArray array = new JSONArray();
        try {
            for (Entry e : items) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("url", e.url);
                o.put("title", e.title);
                if (e.thumbnail != null) o.put("thumb", e.thumbnail);
                o.put("dur", e.durationMs);
                array.put(o);
            }
        } catch (Exception ignored) {
            return;
        }
        storage.save(array.toString());
    }

    private int indexOf(String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(id)) return i;
        }
        return -1;
    }

    /** Thêm vào cuối hàng đợi. Trả {@link #ADDED}, {@link #EXISTS} (đã có), {@link #FULL} hoặc {@link #INVALID}. */
    synchronized int add(Entry entry) {
        if (entry == null || entry.id == null || entry.id.isEmpty() || entry.url == null || entry.url.isEmpty()) {
            return INVALID;
        }
        if (indexOf(entry.id) >= 0) return EXISTS;
        if (items.size() >= MAX) return FULL;
        items.add(entry);
        save();
        return ADDED;
    }

    /** Bỏ khỏi hàng đợi; true nếu có trong hàng đợi. */
    synchronized boolean remove(String id) {
        if (id == null) return false;
        int i = indexOf(id);
        if (i < 0) return false;
        items.remove(i);
        save();
        return true;
    }

    synchronized boolean contains(String id) {
        return id != null && indexOf(id) >= 0;
    }

    synchronized int size() {
        return items.size();
    }

    synchronized boolean isEmpty() {
        return items.isEmpty();
    }

    /** Bản sao danh sách theo thứ tự phát. */
    synchronized List<Entry> list() {
        return new ArrayList<Entry>(items);
    }

    /** Video sẽ phát tiếp: đầu hàng đợi, bỏ qua video có id là excludeId (đang xem). Không có thì null. */
    synchronized Entry first(String excludeId) {
        for (Entry e : items) {
            if (excludeId == null || !excludeId.equals(e.id)) return e;
        }
        return null;
    }

    synchronized void clear() {
        if (items.isEmpty()) return;
        items.clear();
        save();
    }
}
