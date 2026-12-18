package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class BookmarksTest {

    static final class Mem implements WebHistory.Storage {
        String json;

        public String load() {
            return json;
        }

        public void save(String j) {
            json = j;
        }
    }

    @Test
    public void canonicalIgnoresCaseOfHostFragmentAndTrailingSlash() {
        assertEquals("https://vnexpress.net", Bookmarks.canonical("https://VnExpress.NET/"));
        assertEquals("https://vnexpress.net", Bookmarks.canonical("  https://vnexpress.net#top "));
        assertEquals("https://a.com/Path/Abc", Bookmarks.canonical("https://A.com/Path/Abc/"));
        assertEquals("https://a.com/?q=1", Bookmarks.canonical("https://a.com/?q=1"));
        assertEquals("http://a.com/x", Bookmarks.canonical("HTTP://a.com/x"));
    }

    @Test
    public void canonicalRejectsNonWebAddresses() {
        assertNull(Bookmarks.canonical(null));
        assertNull(Bookmarks.canonical(""));
        assertNull(Bookmarks.canonical("about:blank"));
        assertNull(Bookmarks.canonical("javascript:alert(1)"));
        assertNull(Bookmarks.canonical("file:///sdcard/a.html"));
        assertNull(Bookmarks.canonical("https://"));
        assertNull(Bookmarks.canonical("https:///x"));
    }

    @Test
    public void addPutsNewestFirstAndReportsDuplicates() {
        Bookmarks b = new Bookmarks(new Mem());
        assertTrue(b.add("https://a.com/", "A", 1000));
        assertTrue(b.add("https://b.com/x", "B", 2000));
        assertFalse(b.add("https://A.com", "A lại", 3000));
        assertEquals(2, b.size());
        List<Bookmarks.Entry> l = b.list("");
        assertEquals("https://b.com/x", l.get(0).url);
        assertEquals("https://a.com", l.get(1).url);
        assertEquals(1000, l.get(1).time);
    }

    @Test
    public void addingAgainRenamesButKeepsPositionAndTime() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://a.com", "Cũ", 1000);
        b.add("https://b.com", "B", 2000);
        assertFalse(b.add("https://a.com/", "Mới", 9000));
        List<Bookmarks.Entry> l = b.list("");
        assertEquals("Mới", l.get(1).title);
        assertEquals(1000, l.get(1).time);
        // tên rỗng thì giữ tên đã có
        assertFalse(b.add("https://a.com", "  ", 9500));
        assertEquals("Mới", b.list("").get(1).title);
    }

    @Test
    public void invalidAddressesAreNotAdded() {
        Bookmarks b = new Bookmarks(new Mem());
        assertFalse(b.add("about:blank", "x", 1));
        assertFalse(b.add(null, "x", 1));
        assertEquals(0, b.size());
    }

    @Test
    public void emptyTitleFallsBackToHostWithoutWww() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://www.tuoitre.vn/tin", null, 1);
        assertEquals("tuoitre.vn", b.list("").get(0).title);
        b.add("https://zingmp3.vn", "   ", 2);
        assertEquals("zingmp3.vn", b.list("").get(0).title);
    }

    @Test
    public void titleIsCollapsedAndCut() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://a.com", "  Hai   dòng\n chữ ", 1);
        assertEquals("Hai dòng chữ", b.list("").get(0).title);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++) sb.append('x');
        b.add("https://b.com", sb.toString(), 2);
        assertEquals(200, b.list("").get(0).title.length());
    }

    @Test
    public void containsAndRemoveUseCanonicalForm() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://a.com/x", "A", 1);
        assertTrue(b.contains("https://A.com/x/"));
        assertFalse(b.contains("https://a.com/y"));
        assertFalse(b.contains("about:blank"));
        assertFalse(b.remove("https://a.com/y"));
        assertTrue(b.remove("https://a.com/x#frag"));
        assertEquals(0, b.size());
        assertFalse(b.contains("https://a.com/x"));
    }

    @Test
    public void toggleAddsThenRemoves() {
        Bookmarks b = new Bookmarks(new Mem());
        assertTrue(b.toggle("https://a.com", "A", 1));
        assertTrue(b.contains("https://a.com"));
        assertFalse(b.toggle("https://a.com/", "A", 2));
        assertFalse(b.contains("https://a.com"));
        assertFalse(b.toggle("about:blank", "x", 3));
        assertEquals(0, b.size());
    }

    @Test
    public void filterIgnoresCaseAndDiacriticsAndSearchesTitleAndAddress() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://zingmp3.vn", "Nghe nhạc Zing", 1);
        b.add("https://tuoitre.vn", "Tuổi Trẻ", 2);
        assertEquals(1, b.list("NHAC").size());
        assertEquals("https://zingmp3.vn", b.list("nhac").get(0).url);
        assertEquals(1, b.list("tuoi tre").size());
        assertEquals(1, b.list("tuoitre.vn").size());
        assertEquals(2, b.list("  ").size());
        assertEquals(2, b.list(null).size());
        assertEquals(0, b.list("khong co").size());
    }

    @Test
    public void persistsAndReloadsInSameOrder() {
        Mem m = new Mem();
        Bookmarks b = new Bookmarks(m);
        b.add("https://a.com", "A", 1000);
        b.add("https://b.com", "B", 2000);
        Bookmarks again = new Bookmarks(m);
        List<Bookmarks.Entry> l = again.list("");
        assertEquals(2, l.size());
        assertEquals("https://b.com", l.get(0).url);
        assertEquals("B", l.get(0).title);
        assertEquals(2000, l.get(0).time);
        assertEquals("https://a.com", l.get(1).url);
    }

    @Test
    public void removalIsSaved() {
        Mem m = new Mem();
        Bookmarks b = new Bookmarks(m);
        b.add("https://a.com", "A", 1);
        b.add("https://b.com", "B", 2);
        b.remove("https://a.com");
        assertEquals(1, new Bookmarks(m).size());
    }

    @Test
    public void keepsAtMostMaxAndDropsOldest() {
        Bookmarks b = new Bookmarks(new Mem());
        for (int i = 0; i < Bookmarks.MAX + 5; i++) b.add("https://site" + i + ".com", "S" + i, i);
        assertEquals(Bookmarks.MAX, b.size());
        assertTrue(b.contains("https://site" + (Bookmarks.MAX + 4) + ".com"));
        assertFalse(b.contains("https://site0.com"));
    }

    @Test
    public void brokenOrForeignStorageIsIgnored() {
        Mem m = new Mem();
        m.json = "không phải json";
        assertEquals(0, new Bookmarks(m).size());
        m.json = "[1, {\"u\":\"about:blank\",\"t\":\"x\"}, {\"u\":\"https://ok.com/\",\"t\":\"Ok\",\"w\":5}, null]";
        Bookmarks b = new Bookmarks(m);
        assertEquals(1, b.size());
        assertEquals("https://ok.com", b.list("").get(0).url);
        m.json = "";
        assertEquals(0, new Bookmarks(m).size());
    }

    @Test
    public void canonicalKeepsSlashThatEndsTheQueryAndKeepsPathCase() {
        assertEquals("https://a.com/x?y=/", Bookmarks.canonical("https://a.com/x?y=/"));
        assertEquals("https://a.com/Abc", Bookmarks.canonical("https://a.com/Abc"));
    }

    @Test
    public void pathCaseMakesDifferentBookmarks() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://a.com/Abc", "A", 1);
        assertFalse(b.contains("https://a.com/abc"));
        assertTrue(b.add("https://a.com/abc", "a", 2));
        assertEquals(2, b.size());
    }

    @Test
    public void renamingTheTopItemWorks() {
        Bookmarks b = new Bookmarks(new Mem());
        b.add("https://a.com", "Cũ", 1);
        assertFalse(b.add("https://a.com", "Mới", 2));
        assertEquals("Mới", b.list("").get(0).title);
    }

    @Test
    public void savedListLongerThanMaxIsCut() {
        Mem m = new Mem();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < Bookmarks.MAX + 7; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"u\":\"https://s").append(i).append(".com\",\"t\":\"S").append(i).append("\"}");
        }
        m.json = sb.append(']').toString();
        assertEquals(Bookmarks.MAX, new Bookmarks(m).size());
    }
}
