package app.mocvideo;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Danh sách video, vị trí đang xem và các mốc đã đánh dấu. */
final class Store extends SQLiteOpenHelper {
    static final class Item {
        String id, url, title, file;
        int duration, position;
        long updated;
    }

    static final class Mark {
        long id;
        int at;
        String note;
    }

    private static Store instance;

    static synchronized Store get(Context context) {
        if (instance == null) instance = new Store(context.getApplicationContext());
        return instance;
    }

    private Store(Context context) {
        super(context, "library.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE videos(id TEXT PRIMARY KEY, url TEXT NOT NULL, title TEXT,"
                + " duration INTEGER DEFAULT 0, position INTEGER DEFAULT 0, file TEXT, updated INTEGER)");
        db.execSQL("CREATE TABLE marks(id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " video_id TEXT NOT NULL, at INTEGER NOT NULL, note TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    void upsert(String id, String url, String title, long duration) {
        ContentValues v = new ContentValues();
        v.put("url", url);
        v.put("updated", System.currentTimeMillis());
        if (getWritableDatabase().update("videos", v, "id=?", new String[]{id}) == 0) {
            v.put("id", id);
            v.put("title", title);
            v.put("duration", duration);
            getWritableDatabase().insert("videos", null, v);
        }
    }

    /** Cập nhật tiêu đề, thời lượng khi lấy được sau (upsert không đổi hai cột này). */
    void setInfo(String id, String title, long duration) {
        ContentValues v = new ContentValues();
        if (title != null && !title.isEmpty()) v.put("title", title);
        if (duration > 0) v.put("duration", duration);
        if (v.size() > 0) getWritableDatabase().update("videos", v, "id=?", new String[]{id});
    }

    Item item(String id) {
        List<Item> list = query("WHERE id=?", new String[]{id});
        return list.isEmpty() ? null : list.get(0);
    }

    List<Item> list() {
        return query("ORDER BY updated DESC", null);
    }

    private List<Item> query(String tail, String[] args) {
        List<Item> out = new ArrayList<Item>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, url, title, file, duration, position, updated FROM videos " + tail, args);
        try {
            while (c.moveToNext()) {
                Item i = new Item();
                i.id = c.getString(0);
                i.url = c.getString(1);
                i.title = c.getString(2);
                i.file = c.getString(3);
                i.duration = c.getInt(4);
                i.position = c.getInt(5);
                i.updated = c.getLong(6);
                out.add(i);
            }
        } finally {
            c.close();
        }
        return out;
    }

    void savePosition(String id, int position, int duration) {
        ContentValues v = new ContentValues();
        v.put("position", position);
        if (duration > 0) v.put("duration", duration);
        v.put("updated", System.currentTimeMillis());
        getWritableDatabase().update("videos", v, "id=?", new String[]{id});
    }

    void setFile(String id, String file) {
        ContentValues v = new ContentValues();
        v.put("file", file);
        getWritableDatabase().update("videos", v, "id=?", new String[]{id});
    }

    void delete(String id) {
        getWritableDatabase().delete("marks", "video_id=?", new String[]{id});
        getWritableDatabase().delete("videos", "id=?", new String[]{id});
    }

    void addMark(String videoId, int at, String note) {
        ContentValues v = new ContentValues();
        v.put("video_id", videoId);
        v.put("at", at);
        v.put("note", note);
        getWritableDatabase().insert("marks", null, v);
    }

    List<Mark> marks(String videoId) {
        List<Mark> out = new ArrayList<Mark>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, at, note FROM marks WHERE video_id=? ORDER BY at", new String[]{videoId});
        try {
            while (c.moveToNext()) {
                Mark m = new Mark();
                m.id = c.getLong(0);
                m.at = c.getInt(1);
                m.note = c.getString(2);
                out.add(m);
            }
        } finally {
            c.close();
        }
        return out;
    }

    void deleteMark(long id) {
        getWritableDatabase().delete("marks", "id=?", new String[]{String.valueOf(id)});
    }

    // ---------------------------------------------------------------- sao lưu / khôi phục

    /** Số video và mốc đã thêm hoặc cập nhật khi nhập sao lưu. */
    static final class ImportResult {
        int videos, marks;
    }

    /**
     * Toàn bộ video và mốc dưới dạng JSON. Không gồm file đã tải về vì đường dẫn chỉ đúng trên máy này.
     */
    String exportJson() throws JSONException {
        JSONArray videos = new JSONArray();
        for (Item i : list()) {
            JSONObject v = new JSONObject();
            v.put("id", i.id);
            v.put("url", i.url);
            v.put("title", i.title == null ? "" : i.title);
            v.put("duration", i.duration);
            v.put("position", i.position);
            v.put("updated", i.updated);
            JSONArray marks = new JSONArray();
            for (Mark m : marks(i.id)) {
                JSONObject o = new JSONObject();
                o.put("at", m.at);
                o.put("note", m.note == null ? "" : m.note);
                marks.put(o);
            }
            v.put("marks", marks);
            videos.put(v);
        }
        JSONObject root = new JSONObject();
        root.put("app", "mocvideo");
        root.put("version", 1);
        root.put("exported", System.currentTimeMillis());
        root.put("videos", videos);
        return root.toString(1);
    }

    /**
     * Gộp bản sao lưu vào dữ liệu hiện có, không xóa gì. Video chưa có thì thêm; đã có thì chỉ lấy vị trí xem
     * khi bản sao lưu mới hơn. Mốc giống hệt (cùng giây, cùng ghi chú) không thêm hai lần.
     */
    ImportResult importJson(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (!"mocvideo".equals(root.optString("app"))) throw new JSONException("Đây không phải file sao lưu của Mốc Video");
        JSONArray videos = root.getJSONArray("videos");
        ImportResult result = new ImportResult();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int n = 0; n < videos.length(); n++) {
                JSONObject v = videos.getJSONObject(n);
                String id = v.optString("id", "");
                String url = v.optString("url", "");
                if (id.isEmpty() || url.isEmpty()) continue;
                String title = v.optString("title", "");
                int duration = Math.max(0, v.optInt("duration", 0));
                int position = Math.max(0, v.optInt("position", 0));
                long updated = v.optLong("updated", 0);

                Item old = item(id);
                if (old == null) {
                    ContentValues cv = new ContentValues();
                    cv.put("id", id);
                    cv.put("url", url);
                    cv.put("title", title);
                    cv.put("duration", duration);
                    cv.put("position", position);
                    cv.put("updated", updated > 0 ? updated : System.currentTimeMillis());
                    db.insert("videos", null, cv);
                    result.videos++;
                } else if (updated > old.updated) {
                    ContentValues cv = new ContentValues();
                    cv.put("position", position);
                    if (duration > 0) cv.put("duration", duration);
                    if (!title.isEmpty() && (old.title == null || old.title.isEmpty())) cv.put("title", title);
                    cv.put("updated", updated);
                    db.update("videos", cv, "id=?", new String[]{id});
                    result.videos++;
                }

                JSONArray marks = v.optJSONArray("marks");
                if (marks == null) continue;
                Set<String> have = new HashSet<String>();
                for (Mark m : marks(id)) have.add(m.at + "|" + (m.note == null ? "" : m.note));
                for (int k = 0; k < marks.length(); k++) {
                    JSONObject o = marks.getJSONObject(k);
                    int at = Math.max(0, o.optInt("at", 0));
                    String note = o.optString("note", "");
                    if (have.add(at + "|" + note)) {
                        addMark(id, at, note);
                        result.marks++;
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return result;
    }
}
