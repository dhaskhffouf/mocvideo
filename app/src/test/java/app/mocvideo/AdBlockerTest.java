package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.util.Arrays;

public class AdBlockerTest {
    private static AdBlocker with(String... domains) throws Exception {
        StringBuilder text = new StringBuilder();
        for (String d : domains) text.append(d).append('\n');
        return with(AdBlocker.parse(new ByteArrayInputStream(text.toString().getBytes("UTF-8"))));
    }

    private static AdBlocker with(long[] list) throws Exception {
        AdBlocker b = new AdBlocker();
        Field f = AdBlocker.class.getDeclaredField("hashes");
        f.setAccessible(true);
        f.set(b, list);
        return b;
    }

    @Test
    public void domainOfReadsHostsAndPlainLines() {
        assertEquals("ads.example.com", AdBlocker.domainOf("0.0.0.0 ads.example.com"));
        assertEquals("ads.example.com", AdBlocker.domainOf("127.0.0.1\tads.example.com"));
        assertEquals("ads.example.com", AdBlocker.domainOf("ads.example.com"));
        assertEquals("ads.example.com", AdBlocker.domainOf("  ADS.Example.COM  # ghi chu"));
        assertEquals("ads.example.com", AdBlocker.domainOf("0.0.0.0 ads.example.com extra"));
    }

    @Test
    public void domainOfRejectsJunk() {
        assertNull(AdBlocker.domainOf(""));
        assertNull(AdBlocker.domainOf("   "));
        assertNull(AdBlocker.domainOf("# chi la ghi chu"));
        assertNull(AdBlocker.domainOf("127.0.0.1 localhost"));
        assertNull(AdBlocker.domainOf("0.0.0.0 0.0.0.0"));
        assertNull(AdBlocker.domainOf("0.0.0.0"));
        assertNull(AdBlocker.domainOf("1.2.3.4 example.com")); // địa chỉ khác 0.0.0.0 / 127.0.0.1
        assertNull(AdBlocker.domainOf("ten co dau cach.com"));
        assertNull(AdBlocker.domainOf("bad!domain.com"));
        assertNull(AdBlocker.domainOf("http://example.com/path"));
        assertNull(AdBlocker.domainOf("localhost"));
    }

    @Test
    public void parseSortsAndSkipsComments() throws Exception {
        long[] list = AdBlocker.parse(new ByteArrayInputStream(
                "# c\n0.0.0.0 b.example.com\n\n0.0.0.0 a.example.com\n127.0.0.1 localhost\n".getBytes("UTF-8")));
        assertEquals(2, list.length);
        long[] sorted = list.clone();
        Arrays.sort(sorted);
        assertTrue(Arrays.equals(sorted, list));
    }

    @Test
    public void blocksListedHostAndItsSubdomains() throws Exception {
        AdBlocker b = with("doubleclick.net", "ads.example.com");
        assertTrue(b.isBlockedHost("doubleclick.net"));
        assertTrue(b.isBlockedHost("stats.g.doubleclick.net"));
        assertTrue(b.isBlockedHost("DoubleClick.NET"));
        assertTrue(b.isBlockedHost("ads.example.com"));
        assertTrue(b.isBlockedHost("x.ads.example.com"));
    }

    @Test
    public void doesNotBlockParentOrSiblingOrLookAlikeHosts() throws Exception {
        AdBlocker b = with("ads.example.com", "doubleclick.net");
        assertFalse(b.isBlockedHost("example.com"));
        assertFalse(b.isBlockedHost("www.example.com"));
        assertFalse(b.isBlockedHost("notdoubleclick.net")); // chỉ khớp theo ranh giới tên miền
        assertFalse(b.isBlockedHost("doubleclick.net.evil.org"));
        assertFalse(b.isBlockedHost("net"));
        assertFalse(b.isBlockedHost(""));
        assertFalse(b.isBlockedHost(null));
    }

    @Test
    public void emptyListBlocksNothing() throws Exception {
        assertFalse(new AdBlocker().isBlockedHost("doubleclick.net"));
        assertEquals(0, new AdBlocker().size());
    }

    @Test
    public void bundledListIsUsable() throws Exception {
        long[] list = AdBlocker.parse(new FileInputStream(new File("src/main/assets/adhosts.txt")));
        assertTrue("danh sách đóng gói quá ít mục: " + list.length, list.length >= AdBlocker.MIN_ENTRIES);
        AdBlocker b = with(list);
        String[] ads = {"doubleclick.net", "pagead2.googlesyndication.com", "stats.g.doubleclick.net",
                "googleadservices.com", "adservice.google.com", "google-analytics.com", "taboola.com",
                "outbrain.com", "eclick.vn", "adtima.vn"};
        for (String h : ads) assertTrue(h, b.isBlockedHost(h));
        String[] fine = {"google.com", "www.google.com", "facebook.com", "m.youtube.com", "www.youtube.com",
                "i.ytimg.com", "rr1---sn-abc.googlevideo.com", "wikipedia.org", "vi.wikipedia.org", "github.com",
                "duckduckgo.com", "vnexpress.net", "tuoitre.vn", "dantri.com.vn", "cdn.jsdelivr.net",
                "fonts.googleapis.com", "fonts.gstatic.com", "scontent.fbcdn.net", "example.com"};
        for (String h : fine) assertFalse(h, b.isBlockedHost(h));
    }
}
