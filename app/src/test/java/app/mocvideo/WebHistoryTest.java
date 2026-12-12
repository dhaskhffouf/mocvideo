package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public class WebHistoryTest {

    static final class Mem implements WebHistory.Storage {
        String json;

        public String load() {
            return json;
        }

        public void save(String j) {
            json = j;
        }
    }

    private static long at(int y, int mo, int d, int h) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Bangkok"));
        c.clear();
        c.set(y, mo - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void recordsNewestFirst() {
        WebHistory h = new WebHistory(new Mem());
        assertTrue(h.record("https://a.com/x", "Trang A", 1000));
        assertTrue(h.record("https://b.com/", "Trang B", 2000));
        List<WebHistory.Entry> l = h.list("");
        assertEquals(2, l.size());
        assertEquals("https://b.com/", l.get(0).url);
        assertEquals("Trang A", l.get(1).title);
    }

    @Test
    public void onlyHttpAndHttpsAreKept() {
        WebHistory h = new WebHistory(new Mem());
        assertFalse(h.record("about:blank", "x", 1));
        assertFalse(h.record("data:text/html,hi", "x", 1));
        assertFalse(h.record("javascript:alert(1)", "x", 1));
        assertFalse(h.record("file:///sdcard/a.html", "x", 1));
        assertFalse(h.record("https://", "x", 1));
        assertFalse(h.record(null, "x", 1));
        assertEquals(0, h.size());
        assertTrue(h.record("http://a.com", "x", 1));
    }

    @Test
    public void fragmentIsIgnoredForSamePage() {
        assertEquals("https://a.com/p?q=1", WebHistory.normalize("https://a.com/p?q=1#top"));
        assertNull(WebHistory.normalize("ftp://a.com"));
        WebHistory h = new WebHistory(new Mem());
        h.record("https://a.com/p#a", "P", 1000);
        h.record("https://a.com/p#b", "P", 500000);
        assertEquals(1, h.size());
        assertEquals(2, h.list("").get(0).visits);
    }

    @Test
    public void revisitMovesToTopAndCountsVisits() {
        WebHistory h = new WebHistory(new Mem());
        h.record("https://a.com", "A", 0);
        h.record("https://b.com", "B", 100000);
        h.record("https://a.com", "A", 200000);
        List<WebHistory.Entry> l = h.list("");
        assertEquals(2, l.size());
        assertEquals("https://a.com", l.get(0).url);
        assertEquals(2, l.get(0).visits);
        assertEquals(200000, l.get(0).time);
    }

    @Test
    public void quickReloadDoesNotInflateVisits() {
        WebHistory h = new WebHistory(new Mem());
        h.record("https://a.com", "A", 0);
        h.record("https://a.com", "A", 5000);
        assertEquals(1, h.list("").get(0).visits);
    }

    @Test
    public void emptyTitleFallsBackToHostOrKnownTitle() {
        WebHistory h = new WebHistory(new Mem());
        h.record("https://news.example.com/a?b=1", "", 0);
        assertEquals("news.example.com", h.list("").get(0).title);
        h.record("https://c.com/x", "Tên trang", 100000);
        h.record("https://c.com/x", null, 200000);
        assertEquals("Tên trang", h.list("").get(0).title);
    }

    @Test
    public void lateTitleUpdatesNewestEntryOnly() {
        WebHistory h = new WebHistory(new Mem());
        h.record("https://a.com", "", 0);
        h.record("https://b.com", "", 10);
        h.updateTitle("https://a.com", "Không đổi vì không phải mục mới nhất");
        assertEquals("a.com", h.list("").get(1).title);
        h.updateTitle("https://b.com#x", "Tên B");
        assertEquals("Tên B", h.list("").get(0).title);
        assertEquals(1, h.list("").get(0).visits);
        assertEquals(2, h.size());
    }

    @Test
    public void filterIgnoresCaseAndAccents() {
        WebHistory h = new WebHistory(new Mem());
        h.record("https://vnexpress.net/tin", "Tin Tức Mới Nhất", 0);
        h.record("https://example.com/shop", "Cửa hàng", 10);
        assertEquals(1, h.list("tin tuc").size());
        assertEquals(1, h.list("VNEXPRESS").size());
        assertEquals(1, h.list("cua hang").size());
        assertEquals(0, h.list("không có").size());
        assertEquals(2, h.list("   ").size());
    }

    @Test
    public void removeAndClear() {
        Mem mem = new Mem();
        WebHistory h = new WebHistory(mem);
        h.record("https://a.com", "A", 0);
        h.record("https://b.com", "B", 10);
        h.remove("https://a.com");
        assertEquals(1, h.size());
        h.remove("https://khong-co.com");
        assertEquals(1, h.size());
        h.clear();
        assertEquals(0, h.size());
        assertEquals(0, new WebHistory(mem).size());
    }

    @Test
    public void cappedAtMax() {
        WebHistory h = new WebHistory(new Mem());
        for (int i = 0; i < WebHistory.MAX + 25; i++) h.record("https://a.com/" + i, "T" + i, i * 100000L);
        assertEquals(WebHistory.MAX, h.size());
        assertEquals("https://a.com/" + (WebHistory.MAX + 24), h.list("").get(0).url);
    }

    @Test
    public void survivesReloadAndBrokenStorage() {
        Mem mem = new Mem();
        new WebHistory(mem).record("https://a.com", "A", 5);
        List<WebHistory.Entry> l = new WebHistory(mem).list("");
        assertEquals(1, l.size());
        assertEquals("A", l.get(0).title);

        mem.json = "{hỏng";
        WebHistory bad = new WebHistory(mem);
        assertEquals(0, bad.size());
        assertTrue(bad.record("https://b.com", "B", 1));
        assertEquals(1, new WebHistory(mem).size());
    }

    @Test
    public void ignoresBadRowsWhenLoading() {
        Mem mem = new Mem();
        mem.json = "[{\"u\":\"javascript:x\",\"t\":\"bad\"},{\"t\":\"khong url\"},{\"u\":\"https://ok.com\",\"t\":\"OK\",\"w\":7,\"n\":0},5]";
        List<WebHistory.Entry> l = new WebHistory(mem).list("");
        assertEquals(1, l.size());
        assertEquals("OK", l.get(0).title);
        assertEquals(1, l.get(0).visits);
    }

    @Test
    public void dayLabels() {
        TimeZone z = TimeZone.getTimeZone("Asia/Bangkok");
        long now = at(2026, 12, 13, 10);
        assertEquals("Hôm nay", WebHistory.dayLabel(at(2026, 12, 13, 0), now, z));
        assertEquals("Hôm qua", WebHistory.dayLabel(at(2026, 12, 12, 23), now, z));
        assertEquals("30/11/2026", WebHistory.dayLabel(at(2026, 11, 30, 9), now, z));
        assertEquals("Hôm qua", WebHistory.dayLabel(at(2026, 12, 31, 20), at(2027, 1, 1, 1), z));
    }
}
