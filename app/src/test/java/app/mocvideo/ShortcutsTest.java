package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class ShortcutsTest {

    static final class Mem implements WebHistory.Storage {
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

    @Test
    public void startsWithDefaultsWithoutSavingThem() {
        Mem m = new Mem();
        Shortcuts s = new Shortcuts(m);
        List<Shortcuts.Item> l = s.list();
        assertEquals(Shortcuts.defaults().size(), l.size());
        assertEquals("Google", l.get(0).title);
        assertEquals("https://www.google.com", l.get(0).url);
        assertEquals(0, m.saves);
    }

    @Test
    public void defaultsAreValidAndDistinct() {
        List<Shortcuts.Item> d = Shortcuts.defaults();
        assertTrue(d.size() >= 4 && d.size() <= Shortcuts.MAX);
        for (int i = 0; i < d.size(); i++) {
            assertEquals(d.get(i).url, Shortcuts.fixUrl(d.get(i).url));
            for (int j = i + 1; j < d.size(); j++) assertFalse(d.get(i).url.equals(d.get(j).url));
        }
    }

    @Test
    public void fixUrlAddsHttpsOnlyToDomainLikeText() {
        assertEquals("https://vnexpress.net", Shortcuts.fixUrl("vnexpress.net"));
        assertEquals("https://a.com/x?y=1", Shortcuts.fixUrl("  a.com/x?y=1 "));
        assertEquals("http://a.com", Shortcuts.fixUrl("http://a.com"));
        assertEquals("https://a.com", Shortcuts.fixUrl("https://a.com#top"));
        assertNull(Shortcuts.fixUrl("hello"));
        assertNull(Shortcuts.fixUrl("hai từ khóa.com"));
        assertNull(Shortcuts.fixUrl(""));
        assertNull(Shortcuts.fixUrl(null));
        assertNull(Shortcuts.fixUrl(".com"));
        assertNull(Shortcuts.fixUrl("javascript:alert(1)"));
        assertNull(Shortcuts.fixUrl("ftp://a.com"));
        assertNull(Shortcuts.fixUrl("file:///a.html"));
        assertNull(Shortcuts.fixUrl("https://"));
    }

    @Test
    public void hostLabelDropsWwwPathAndQuery() {
        assertEquals("tuoitre.vn", Shortcuts.hostLabel("https://www.tuoitre.vn/tin/1"));
        assertEquals("a.com", Shortcuts.hostLabel("https://a.com?x=1"));
        assertEquals("m.youtube.com", Shortcuts.hostLabel("https://m.youtube.com"));
        assertEquals("a.com:8080", Shortcuts.hostLabel("http://a.com:8080/x"));
        assertEquals("khong-phai-url", Shortcuts.hostLabel("khong-phai-url"));
        assertEquals("", Shortcuts.hostLabel(null));
    }

    @Test
    public void letterIsFirstCharOfTitleUppercased() {
        assertEquals("Z", Shortcuts.letterOf(new Shortcuts.Item("zing mp3", "https://zingmp3.vn")));
        assertEquals("Đ", Shortcuts.letterOf(new Shortcuts.Item("đài", "https://a.com")));
        assertEquals("V", Shortcuts.letterOf(new Shortcuts.Item("  ", "https://www.vnexpress.net")));
        assertEquals("?", Shortcuts.letterOf(new Shortcuts.Item("", "")));
    }

    @Test
    public void addAppendsAndSaves() {
        Mem m = new Mem();
        Shortcuts s = new Shortcuts(m);
        int n = s.size();
        assertTrue(s.add("Báo mới", "baomoi.com"));
        assertEquals(n + 1, s.size());
        Shortcuts.Item last = s.list().get(n);
        assertEquals("Báo mới", last.title);
        assertEquals("https://baomoi.com", last.url);
        assertEquals(1, m.saves);
        assertEquals(n + 1, new Shortcuts(m).size());
    }

    @Test
    public void addRejectsBadDuplicateAndOverflow() {
        Shortcuts s = new Shortcuts(new Mem());
        int n = s.size();
        assertFalse(s.add("x", "không phải địa chỉ"));
        assertFalse(s.add("Google khác", "https://WWW.google.com/"));
        assertFalse(s.add("Google khác nữa", "www.google.com"));
        assertEquals(n, s.size());
        for (int i = n; i < Shortcuts.MAX; i++) assertTrue(s.add("S" + i, "site" + i + ".com"));
        assertTrue(s.isFull());
        assertFalse(s.add("Thừa", "thua.com"));
        assertEquals(Shortcuts.MAX, s.size());
    }

    @Test
    public void emptyTitleUsesHost() {
        Shortcuts s = new Shortcuts(new Mem());
        s.add("   ", "https://www.baomoi.com/a");
        assertEquals("baomoi.com", s.list().get(s.size() - 1).title);
    }

    @Test
    public void longTitleIsCut() {
        Shortcuts s = new Shortcuts(new Mem());
        s.add("Một cái tên rất rất rất rất dài vượt quá giới hạn", "baomoi.com");
        assertTrue(s.list().get(s.size() - 1).title.length() <= 24);
    }

    @Test
    public void updateChangesOneItemOnly() {
        Mem m = new Mem();
        Shortcuts s = new Shortcuts(m);
        int n = s.size();
        assertTrue(s.update(1, "Video", "https://www.youtube.com"));
        assertEquals(n, s.size());
        assertEquals("Video", s.list().get(1).title);
        assertEquals("https://www.youtube.com", s.list().get(1).url);
        assertEquals("Google", s.list().get(0).title);
        assertEquals("Video", new Shortcuts(m).list().get(1).title);
    }

    @Test
    public void updateKeepingOwnAddressIsAllowedButCollidingIsNot() {
        Shortcuts s = new Shortcuts(new Mem());
        assertTrue(s.update(0, "Gu gồ", "https://www.google.com"));
        assertEquals("Gu gồ", s.list().get(0).title);
        assertFalse(s.update(0, "Trùng", "https://m.youtube.com/"));
        assertEquals("Gu gồ", s.list().get(0).title);
        assertFalse(s.update(-1, "x", "a.com"));
        assertFalse(s.update(s.size(), "x", "a.com"));
        assertFalse(s.update(0, "x", "không phải địa chỉ"));
    }

    @Test
    public void removeAndRemoveAllAreRemembered() {
        Mem m = new Mem();
        Shortcuts s = new Shortcuts(m);
        int n = s.size();
        assertTrue(s.remove(0));
        assertEquals(n - 1, new Shortcuts(m).size());
        assertFalse(s.remove(-1));
        assertFalse(s.remove(s.size()));
        while (s.size() > 0) assertTrue(s.remove(0));
        // xóa hết khác với chưa lưu: không tự sinh lại danh sách mặc định
        assertEquals(0, new Shortcuts(m).size());
    }

    @Test
    public void resetRestoresDefaults() {
        Mem m = new Mem();
        Shortcuts s = new Shortcuts(m);
        while (s.size() > 0) s.remove(0);
        s.reset();
        assertEquals(Shortcuts.defaults().size(), s.size());
        assertEquals(Shortcuts.defaults().size(), new Shortcuts(m).size());
    }

    @Test
    public void brokenStorageFallsBackToDefaults() {
        Mem m = new Mem();
        m.json = "hỏng {{";
        assertEquals(Shortcuts.defaults().size(), new Shortcuts(m).size());
        m.json = "";
        assertEquals(Shortcuts.defaults().size(), new Shortcuts(m).size());
    }

    @Test
    public void savedListSkipsInvalidAndCapsAtMax() {
        Mem m = new Mem();
        StringBuilder sb = new StringBuilder("[ {\"t\":\"Hỏng\",\"u\":\"about:blank\"}, 5");
        for (int i = 0; i < Shortcuts.MAX + 6; i++) sb.append(",{\"t\":\"S").append(i).append("\",\"u\":\"https://s").append(i).append(".com\"}");
        sb.append("]");
        m.json = sb.toString();
        Shortcuts s = new Shortcuts(m);
        assertEquals(Shortcuts.MAX, s.size());
        assertEquals("S0", s.list().get(0).title);
    }

    @Test
    public void listReturnsACopy() {
        Shortcuts s = new Shortcuts(new Mem());
        int n = s.size();
        s.list().clear();
        assertEquals(n, s.size());
    }
}
