package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * "Điểm bắt đầu" theo từng bộ phim: người dùng đánh dấu giây mà đoạn mở đầu kết thúc ở một tập, các tập khác của
 * cùng bộ sau này tự nhảy tới đó. Lớp thuần Java, không phụ thuộc Android: nơi lưu đưa vào qua {@link Storage}
 * (SharedPreferences ở app, bộ nhớ giả ở test). Mỗi thay đổi được lưu ngay.
 *
 * <p>Chỉ coi là cùng bộ khi {@link SeriesMatch} trả về khớp chắc; khớp yếu thì không nhảy, để khỏi tua nhầm sang
 * phim khác.
 */
final class SkipIntro {

    /** Nơi giữ chuỗi JSON. */
    interface Storage {
        String load();

        void save(String json);
    }

    /** Điểm bắt đầu của một bộ phim, nhận ra qua tiêu đề của tập đã đánh dấu. */
    static final class Entry {
        final String title;
        final int ms;

        Entry(String title, int ms) {
            this.title = title == null ? "" : title;
            this.ms = ms;
        }
    }

    static final int MAX = 100;
    /** Điểm bắt đầu ngắn hơn mức này coi như không có đoạn mở đầu để bỏ qua. */
    static final int MIN_MS = 3000;
    /** Vị trí đang xem dở quá mốc này (mili giây) thì coi là xem dở thật, không nhảy. Khớp ngưỡng tiếp tục xem. */
    static final int RESUME_MS = 1500;
    /** Kết quả của {@link #set}. */
    static final int SAVED = 1, UNKNOWN_SERIES = -1, TOO_EARLY = -2;

    private final Storage storage;
    /** Mới đặt hoặc mới dùng đứng đầu. */
    private final List<Entry> items = new ArrayList<Entry>();

    SkipIntro(Storage storage) {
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
                String title = o.optString("title", "");
                int ms = o.optInt("ms", 0);
                if (title.isEmpty() || ms < MIN_MS) continue;
                items.add(new Entry(title, ms));
            }
        } catch (Exception ignored) {
            items.clear(); // dữ liệu hỏng thì bắt đầu lại từ trống
        }
    }

    private void save() {
        if (storage == null) return;
        JSONArray array = new JSONArray();
        try {
            for (Entry e : items) {
                JSONObject o = new JSONObject();
                o.put("title", e.title);
                o.put("ms", e.ms);
                array.put(o);
            }
        } catch (Exception ignored) {
            return;
        }
        storage.save(array.toString());
    }

    private int indexOf(String title) {
        if (title == null) return -1;
        for (int i = 0; i < items.size(); i++) {
            if (SeriesMatch.level(items.get(i).title, title) == SeriesMatch.STRONG) return i;
        }
        return -1;
    }

    /** Giây (mili giây) cần nhảy tới khi mở tập này, hoặc 0 nếu bộ phim chưa có điểm bắt đầu. */
    synchronized int startFor(String title) {
        int i = indexOf(title);
        return i < 0 ? 0 : items.get(i).ms;
    }

    /**
     * Đặt điểm bắt đầu cho bộ phim của {@code title}. Bộ phim đã có điểm cũ thì thay điểm cũ.
     * Trả {@link #UNKNOWN_SERIES} nếu tiêu đề quá ít từ khóa để nhận ra bộ phim ở các tập khác,
     * {@link #TOO_EARLY} nếu điểm đặt ngay đầu video (không có gì để bỏ qua).
     */
    synchronized int set(String title, int ms) {
        if (SeriesMatch.keywords(title).size() < SeriesMatch.MIN_SHARED) return UNKNOWN_SERIES;
        if (ms < MIN_MS) return TOO_EARLY;
        int i = indexOf(title);
        if (i >= 0) items.remove(i);
        items.add(0, new Entry(title, ms));
        while (items.size() > MAX) items.remove(items.size() - 1);
        save();
        return SAVED;
    }

    /** Xóa điểm bắt đầu của bộ phim này. Trả true nếu có xóa. */
    synchronized boolean clear(String title) {
        boolean removed = false;
        int i;
        while ((i = indexOf(title)) >= 0) {
            items.remove(i);
            removed = true;
        }
        if (removed) save();
        return removed;
    }

    synchronized int size() {
        return items.size();
    }

    /**
     * Mili giây cần tua tới khi mở một tập, hoặc 0 nếu không nên tua: tập đã xem dở (đang ở quá {@link #RESUME_MS}
     * thì cứ tiếp tục chỗ cũ), hoặc điểm bắt đầu quá gần cuối video đã biết thời lượng.
     */
    static int skipTarget(int startMs, int resumeMs, int durationMs) {
        if (startMs < MIN_MS) return 0;
        if (resumeMs > RESUME_MS) return 0;
        if (durationMs > 0 && startMs >= durationMs - 10000) return 0;
        return startMs;
    }
}
