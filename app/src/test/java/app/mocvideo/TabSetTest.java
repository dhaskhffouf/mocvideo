package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TabSetTest {
    private static TabSet withTabs(int n) {
        TabSet t = new TabSet();
        for (int i = 0; i < n; i++) t.add(TabSet.NO_TAB);
        return t;
    }

    @Test
    public void newTabBecomesActiveAndKeepsOrder() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        assertEquals(a, t.activeId());
        int b = t.add(a);
        assertEquals(b, t.activeId());
        assertEquals(2, t.size());
        assertEquals(a, t.idAt(0));
        assertEquals(b, t.idAt(1));
        assertEquals(TabSet.NO_TAB, t.idAt(2));
        assertEquals(TabSet.NO_TAB, t.idAt(-1));
    }

    @Test
    public void stopsAtMaxTabs() {
        TabSet t = withTabs(TabSet.MAX_TABS);
        assertTrue(t.isFull());
        int before = t.activeId();
        assertEquals(TabSet.NO_TAB, t.add(before));
        assertEquals(TabSet.MAX_TABS, t.size());
        assertEquals(before, t.activeId());
    }

    @Test
    public void idsAreNeverReused() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        int b = t.add(TabSet.NO_TAB);
        t.close(b);
        int c = t.add(TabSet.NO_TAB);
        assertTrue(c != a && c != b);
        assertFalse(t.contains(b));
    }

    @Test
    public void lastTabCannotBeClosed() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        assertEquals(TabSet.NO_TAB, t.close(a));
        assertEquals(1, t.size());
        assertEquals(a, t.activeId());
    }

    @Test
    public void unknownTabCannotBeClosed() {
        TabSet t = withTabs(2);
        assertEquals(TabSet.NO_TAB, t.close(999));
        assertEquals(2, t.size());
    }

    @Test
    public void closingActiveTabWithoutOpenerGoesToNextThenPrevious() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        int b = t.add(TabSet.NO_TAB);
        int c = t.add(TabSet.NO_TAB);
        t.select(b);
        assertEquals(c, t.close(b)); // có tab sau thì sang tab sau
        assertEquals(c, t.activeId());
        assertEquals(a, t.close(c)); // tab cuối thì lùi về tab trước
        assertEquals(a, t.activeId());
    }

    @Test
    public void closingActiveTabReturnsToItsOpener() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        int b = t.add(TabSet.NO_TAB);
        int c = t.add(a); // c mở ra từ a
        assertEquals(c, t.activeId());
        assertEquals(a, t.close(c));
        assertEquals(a, t.activeId());
        assertTrue(t.contains(b));
    }

    @Test
    public void openerThatWasClosedIsIgnored() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        int b = t.add(a);
        int c = t.add(b); // c mở từ b, b mở từ a
        t.close(b); // đóng b khi c đang chọn: tab đang chọn không đổi
        assertEquals(c, t.activeId());
        assertEquals(a, t.close(c)); // opener của c là b đã đóng nên lùi về tab kế bên
    }

    @Test
    public void closingBackgroundTabKeepsActive() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        int b = t.add(TabSet.NO_TAB);
        assertEquals(b, t.close(a));
        assertEquals(b, t.activeId());
        assertEquals(1, t.size());
    }

    @Test
    public void selectIgnoresUnknownTab() {
        TabSet t = withTabs(2);
        int active = t.activeId();
        assertFalse(t.select(999));
        assertEquals(active, t.activeId());
    }

    @Test
    public void labelUsesTitleThenHostThenPlaceholder() {
        TabSet t = new TabSet();
        int a = t.add(TabSet.NO_TAB);
        assertEquals("Tab mới", t.label(a));
        t.setUrl(a, "https://www.example.com/path?q=1");
        assertEquals("example.com", t.label(a));
        t.setTitle(a, "  Trang chủ  ");
        assertEquals("Trang chủ", t.label(a));
        t.setTitle(a, "");
        assertEquals("example.com", t.label(a));
    }

    @Test
    public void longLabelIsCut() {
        String label = TabSet.shortLabel("Một tiêu đề trang rất là dài dòng", "");
        assertEquals(TabSet.LABEL_MAX, label.length());
        assertTrue(label.endsWith("…"));
        assertEquals("Vừa đủ", TabSet.shortLabel("Vừa đủ", ""));
    }

    @Test
    public void badUrlsGiveSafeLabels() {
        assertEquals("Tab mới", TabSet.shortLabel(null, null));
        assertEquals("Tab mới", TabSet.shortLabel("", "about:blank"));
        assertEquals("Tab mới", TabSet.shortLabel("", "https://exa mple.com"));
        assertEquals("Tab mới", TabSet.shortLabel("   ", "   "));
    }

    @Test
    public void settersIgnoreUnknownTab() {
        TabSet t = withTabs(1);
        t.setTitle(999, "x");
        t.setUrl(999, "https://a.com");
        assertEquals("", t.title(999));
        assertEquals("", t.url(999));
    }
}
