package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class WatchQueueTest {

    static final class Mem implements WatchQueue.Storage {
        String json;
        int saves;

        public String load() {
            return json;
        }

        public void save(String j) {
            json = j;
            saves++;
        }
    }

    private static WatchQueue.Entry e(String id) {
        return new WatchQueue.Entry(id, "https://www.youtube.com/watch?v=" + id, "Tập " + id, null, 60000);
    }

    @Test
    public void addKeepsOrderAndRejectsDuplicates() {
        WatchQueue q = new WatchQueue(new Mem());
        assertEquals(WatchQueue.ADDED, q.add(e("a")));
        assertEquals(WatchQueue.ADDED, q.add(e("b")));
        assertEquals(WatchQueue.EXISTS, q.add(e("a")));
        assertEquals(2, q.size());
        List<WatchQueue.Entry> list = q.list();
        assertEquals("a", list.get(0).id);
        assertEquals("b", list.get(1).id);
        assertTrue(q.contains("a"));
        assertFalse(q.contains("z"));
    }

    @Test
    public void invalidEntriesAreRefused() {
        WatchQueue q = new WatchQueue(new Mem());
        assertEquals(WatchQueue.INVALID, q.add(null));
        assertEquals(WatchQueue.INVALID, q.add(new WatchQueue.Entry("", "https://x", "t", null, 0)));
        assertEquals(WatchQueue.INVALID, q.add(new WatchQueue.Entry("a", "", "t", null, 0)));
        assertEquals(WatchQueue.INVALID, q.add(new WatchQueue.Entry(null, "https://x", "t", null, 0)));
        assertTrue(q.isEmpty());
    }

    @Test
    public void queueIsCappedAtMax() {
        WatchQueue q = new WatchQueue(new Mem());
        for (int i = 0; i < WatchQueue.MAX; i++) assertEquals(WatchQueue.ADDED, q.add(e("v" + i)));
        assertEquals(WatchQueue.FULL, q.add(e("extra")));
        assertEquals(WatchQueue.MAX, q.size());
        assertTrue(q.remove("v0"));
        assertEquals(WatchQueue.ADDED, q.add(e("extra")));
    }

    @Test
    public void firstSkipsTheVideoBeingWatched() {
        WatchQueue q = new WatchQueue(new Mem());
        assertNull(q.first(null));
        q.add(e("a"));
        q.add(e("b"));
        assertEquals("a", q.first(null).id);
        assertEquals("a", q.first("zzz").id);
        assertEquals("b", q.first("a").id);
        q.remove("b");
        assertNull(q.first("a")); // chỉ còn đúng video đang xem
    }

    @Test
    public void removeAndClear() {
        Mem mem = new Mem();
        WatchQueue q = new WatchQueue(mem);
        q.add(e("a"));
        q.add(e("b"));
        assertTrue(q.remove("a"));
        assertFalse(q.remove("a"));
        assertFalse(q.remove(null));
        assertEquals(1, q.size());
        q.clear();
        assertTrue(q.isEmpty());
        assertEquals("[]", mem.json);
    }

    @Test
    public void changesAreSavedAndReloaded() {
        Mem mem = new Mem();
        WatchQueue q = new WatchQueue(mem);
        q.add(new WatchQueue.Entry("fb1", "https://www.facebook.com/watch/?v=fb1", "Phần 1 \"đặc biệt\"",
                "https://cdn/x.jpg", 125000));
        q.add(e("b"));
        WatchQueue again = new WatchQueue(mem);
        assertEquals(2, again.size());
        WatchQueue.Entry first = again.list().get(0);
        assertEquals("fb1", first.id);
        assertEquals("Phần 1 \"đặc biệt\"", first.title);
        assertEquals("https://cdn/x.jpg", first.thumbnail);
        assertEquals(125000L, first.durationMs);
        assertNull(again.list().get(1).thumbnail);
    }

    @Test
    public void brokenOrOddStorageGivesEmptyOrCleanQueue() {
        Mem mem = new Mem();
        mem.json = "không phải json";
        assertTrue(new WatchQueue(mem).isEmpty());
        mem.json = "{\"a\":1}";
        assertTrue(new WatchQueue(mem).isEmpty());
        mem.json = "[1, null, {\"id\":\"a\"}, {\"id\":\"b\",\"url\":\"https://x/b\"}, {\"id\":\"b\",\"url\":\"https://x/b2\"}]";
        WatchQueue q = new WatchQueue(mem);
        assertEquals(1, q.size()); // thiếu url bị bỏ, trùng id chỉ giữ cái đầu
        assertEquals("https://x/b", q.first(null).url);
        assertEquals("", q.first(null).title);
    }
}
