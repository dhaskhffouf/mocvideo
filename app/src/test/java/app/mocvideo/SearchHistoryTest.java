package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SearchHistoryTest {

    static final class Mem implements WebHistory.Storage {
        String json;

        public String load() {
            return json;
        }

        public void save(String j) {
            json = j;
        }
    }

    private static List<String> list(String... s) {
        return new ArrayList<String>(Arrays.asList(s));
    }

    @Test
    public void recordsNewestFirst() {
        SearchHistory h = new SearchHistory(new Mem());
        assertTrue(h.record("nhạc lofi"));
        assertTrue(h.record("tin tức"));
        assertEquals(list("tin tức", "nhạc lofi"), h.recent(10));
    }

    @Test
    public void repeatMovesToTopIgnoringCaseAndExtraSpaces() {
        SearchHistory h = new SearchHistory(new Mem());
        h.record("Nhạc   Lofi");
        h.record("tin tức");
        h.record("  nhạc lofi ");
        assertEquals(list("nhạc lofi", "tin tức"), h.recent(10));
    }

    @Test
    public void ignoresBlankAndLinks() {
        SearchHistory h = new SearchHistory(new Mem());
        assertFalse(h.record(null));
        assertFalse(h.record(""));
        assertFalse(h.record("   \u00A0 "));
        assertFalse(h.record("https://www.youtube.com/watch?v=abc"));
        assertFalse(h.record("xem http://a.b/c"));
        assertTrue(h.recent(10).isEmpty());
    }

    @Test
    public void cleanTruncatesAndNeverSplitsSurrogatePair() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 150; i++) sb.append('a');
        assertEquals(SearchHistory.MAX_CHARS, SearchHistory.clean(sb.toString()).length());
        StringBuilder emoji = new StringBuilder();
        for (int i = 0; i < 99; i++) emoji.append('a');
        emoji.append("\uD83D\uDE00\uD83D\uDE00"); // hai ký tự hai nửa, nửa đầu rơi đúng ký tự thứ 100
        String c = SearchHistory.clean(emoji.toString());
        assertEquals(99, c.length());
        assertFalse(Character.isHighSurrogate(c.charAt(c.length() - 1)));
        assertNull(SearchHistory.clean("   "));
        assertEquals("a b", SearchHistory.clean("  a \n\t b  "));
    }

    @Test
    public void keepsAtMostMaxDroppingOldest() {
        SearchHistory h = new SearchHistory(new Mem());
        for (int i = 0; i < SearchHistory.MAX + 5; i++) h.record("từ khóa " + i);
        List<String> all = h.recent(1000);
        assertEquals(SearchHistory.MAX, all.size());
        assertEquals("từ khóa " + (SearchHistory.MAX + 4), all.get(0));
        assertEquals("từ khóa 5", all.get(all.size() - 1));
    }

    @Test
    public void removeDeletesOnlyThatEntryIgnoringCase() {
        Mem m = new Mem();
        SearchHistory h = new SearchHistory(m);
        h.record("một");
        h.record("Hai");
        h.record("ba");
        assertTrue(h.remove(" HAI "));
        assertFalse(h.remove("không có"));
        assertFalse(h.remove(null));
        assertEquals(list("ba", "một"), h.recent(10));
        assertEquals(list("ba", "một"), new SearchHistory(m).recent(10)); // đã lưu thật
    }

    @Test
    public void survivesReload() {
        Mem m = new Mem();
        SearchHistory a = new SearchHistory(m);
        a.record("một");
        a.record("hai");
        assertEquals(list("hai", "một"), new SearchHistory(m).recent(10));
    }

    @Test
    public void corruptStorageIsEmptyAndRecoverable() {
        Mem m = new Mem();
        m.json = "không phải json {{";
        SearchHistory h = new SearchHistory(m);
        assertTrue(h.recent(10).isEmpty());
        assertTrue(h.record("mới"));
        assertEquals(list("mới"), new SearchHistory(m).recent(10));
    }

    @Test
    public void loadCleansDuplicatesAndBadItems() {
        Mem m = new Mem();
        m.json = "[\"A b\",\"a  B\",\"\",\"https://x.y/z\",3,\"c\"]";
        SearchHistory h = new SearchHistory(m);
        assertEquals(list("A b", "3", "c"), h.recent(10));
    }

    @Test
    public void storageFailureDoesNotThrow() {
        SearchHistory h = new SearchHistory(new WebHistory.Storage() {
            public String load() {
                throw new RuntimeException("hỏng");
            }

            public void save(String json) {
                throw new RuntimeException("hỏng");
            }
        });
        assertTrue(h.record("vẫn ghi trong bộ nhớ"));
        assertEquals(list("vẫn ghi trong bộ nhớ"), h.recent(10));
    }

    @Test
    public void recentRespectsLimit() {
        SearchHistory h = new SearchHistory(new Mem());
        for (int i = 0; i < 12; i++) h.record("k" + i);
        assertEquals(8, h.recent(8).size());
        assertEquals("k11", h.recent(8).get(0));
        assertTrue(h.recent(0).isEmpty());
        assertTrue(h.recent(-3).isEmpty());
    }

    @Test
    public void matchIgnoresCaseAndDiacritics() {
        SearchHistory h = new SearchHistory(new Mem());
        h.record("hướng dẫn nấu phở");
        h.record("Nhạc lofi chill");
        h.record("tin tức");
        assertEquals(list("Nhạc lofi chill"), h.match("nhac", 8));
        assertEquals(list("Nhạc lofi chill"), h.match("NHẠC LO", 8));
        assertEquals(list("hướng dẫn nấu phở"), h.match("pho", 8));
        assertEquals(list("hướng dẫn nấu phở"), h.match("nấu phở ", 8));
    }

    @Test
    public void matchEmptyOrSymbolOnlyGivesNothing() {
        SearchHistory h = new SearchHistory(new Mem());
        h.record("nhạc");
        assertTrue(h.match("", 8).isEmpty());
        assertTrue(h.match("   ", 8).isEmpty());
        assertTrue(h.match(null, 8).isEmpty());
        assertTrue(h.match("?!", 8).isEmpty());
        assertTrue(h.match("zzz", 8).isEmpty());
    }

    @Test
    public void matchNewestFirstAndLimited() {
        SearchHistory h = new SearchHistory(new Mem());
        h.record("nhạc 1");
        h.record("nhạc 2");
        h.record("nhạc 3");
        assertEquals(list("nhạc 3", "nhạc 2"), h.match("nhac", 2));
    }

    @Test
    public void mixPutsHistoryFirstAndDropsDuplicates() {
        List<SearchHistory.Row> rows = SearchHistory.mix(list("nhạc lofi"),
                list("Nhạc Lofi", "nhạc thiền", "nhạc chill"), 8);
        assertEquals(3, rows.size());
        assertEquals("nhạc lofi", rows.get(0).text);
        assertTrue(rows.get(0).fromHistory);
        assertEquals("nhạc thiền", rows.get(1).text);
        assertFalse(rows.get(1).fromHistory);
        assertEquals("nhạc chill", rows.get(2).text);
    }

    @Test
    public void mixRespectsTotalLimitAndNulls() {
        List<SearchHistory.Row> rows = SearchHistory.mix(list("a", "b"), list("c", "d", "e"), 3);
        assertEquals(3, rows.size());
        assertEquals("c", rows.get(2).text);
        assertTrue(SearchHistory.mix(null, null, 8).isEmpty());
        assertEquals(1, SearchHistory.mix(null, list("x", "", "  "), 8).size());
    }
}
