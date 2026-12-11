package app.mocvideo;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Danh sách video, vị trí đang xem và các mốc đã đánh dấu. */
final class Store extends SQLiteOpenHelper {
    static final class Item {
        String id, url, title, file;
        int duration, position;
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
                "SELECT id, url, title, file, duration, position FROM videos " + tail, args);
        try {
            while (c.moveToNext()) {
                Item i = new Item();
                i.id = c.getString(0);
                i.url = c.getString(1);
                i.title = c.getString(2);
                i.file = c.getString(3);
                i.duration = c.getInt(4);
                i.position = c.getInt(5);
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
}
