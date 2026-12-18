package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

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
                "fonts.googleapis.com", "fonts.gstatic.com", "scontent.fbcdn.net", "example.com",
                "zalo.me", "shopee.vn", "tiktok.com", "reddit.com", "imgur.com", "unpkg.com", "cdnjs.cloudflare.com",
                "bilutv.org", "ophim.cc", "phimmoichill.net", "animehay17.site", "amazonaws.com", "blogspot.com",
                "github.io", "cloudfront.net", "googleusercontent.com", "akamaihd.net", "workers.dev"};
        for (String h : fine) assertFalse(h, b.isBlockedHost(h));
    }

    @Test
    public void bundledListCoversAllFourSources() throws Exception {
        AdBlocker b = with(AdBlocker.parse(new FileInputStream(new File("src/main/assets/adhosts.txt"))));
        assertTrue("danh sách gộp 4 nguồn phải có trên 100.000 tên miền, hiện " + b.size(), b.size() > 100000);
        // StevenBlack, hostsVN: lấy mẫu từ các nguồn cũ
        assertTrue(b.isBlockedHost("eclick.vn"));
        assertTrue(b.isBlockedHost("adtima.vn"));
        // 1Hosts Lite và anudeepND: tên miền chỉ có trong hai nguồn mới
        assertTrue(b.isBlockedHost("0-105.com"));
        assertTrue(b.isBlockedHost("free-counters.co.uk"));
        assertTrue(b.isBlockedHost("005.free-counters.co.uk"));
    }

    @Test
    public void bundledListHasNoRedundantEntries() throws Exception {
        // Mỗi dòng một tên miền, không lặp, và không có tên miền con khi đã có tên miền mẹ (chặn mẹ là chặn cả con)
        Set<String> all = new HashSet<String>();
        int lines = 0;
        BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(new File("src/main/assets/adhosts.txt")), "UTF-8"));
        try {
            String line;
            while ((line = r.readLine()) != null) {
                String d = AdBlocker.domainOf(line);
                if (d == null) continue;
                lines++;
                all.add(d);
            }
        } finally {
            r.close();
        }
        assertEquals("có tên miền bị lặp", lines, all.size());
        for (String d : all) {
            String parent = d;
            while (true) {
                int dot = parent.indexOf('.');
                if (dot < 0 || parent.indexOf('.', dot + 1) < 0) break;
                parent = parent.substring(dot + 1);
                assertFalse(d + " thừa vì đã có " + parent, all.contains(parent));
            }
        }
    }

    @Test
    public void bundledListHeaderNamesEverySourceAndLicence() throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(new File("src/main/assets/adhosts.txt")), "UTF-8"));
        StringBuilder head = new StringBuilder();
        try {
            String line;
            while ((line = r.readLine()) != null && line.startsWith("#")) head.append(line).append('\n');
        } finally {
            r.close();
        }
        String h = head.toString();
        assertTrue(h.contains("StevenBlack/hosts"));
        assertTrue(h.contains("bigdargon/hostsVN"));
        assertTrue(h.contains("badmojr/1Hosts"));
        assertTrue(h.contains("MPL-2.0"));
        assertTrue(h.contains("anudeepND/blacklist"));
    }

    @Test
    public void parseDropsDuplicateEntries() throws Exception {
        long[] list = AdBlocker.parse(new ByteArrayInputStream(
                "a.example.com\n0.0.0.0 a.example.com\nA.EXAMPLE.COM\nb.example.com\n127.0.0.1 b.example.com\n"
                        .getBytes("UTF-8")));
        assertEquals(2, list.length);
        assertTrue(list[0] < list[1]);
    }

    @Test
    public void headerOfHostsFilesIsIgnored() throws Exception {
        // Đầu file của 1Hosts và anudeepND toàn dòng ghi chú
        String text = "# Title: 1Hosts (Lite)\n# Last modified: 2026-09-03T12:23:55.371Z\n#  |Count: 202,954 rules!\n"
                + "#  \\......................................\n# Domain count: 42,531\n"
                + "# ===================================================================\n"
                + "0.0.0.0 0001-cab8-4c8c-43de.reporo.net\n0.0.0.0 002-slq-470.mktoresp.com\n";
        long[] list = AdBlocker.parse(new ByteArrayInputStream(text.getBytes("UTF-8")));
        assertEquals(2, list.length);
    }

    @Test
    public void updateSourcesAreGithubRawHostsFiles() {
        String[] urls = AdBlocker.UPDATE_URLS;
        assertEquals(4, urls.length);
        Set<String> seen = new HashSet<String>();
        for (String u : urls) {
            assertTrue(u, u.startsWith("https://raw.githubusercontent.com/"));
            assertFalse(u, u.contains(" "));
            assertTrue("nguồn lặp: " + u, seen.add(u));
        }
        assertTrue(Arrays.asList(urls).contains("https://raw.githubusercontent.com/badmojr/1Hosts/master/Lite/hosts.txt"));
        assertTrue(Arrays.asList(urls).contains("https://raw.githubusercontent.com/anudeepND/blacklist/master/adservers.txt"));
    }

    @Test
    public void abpRefreshDueRules() {
        long day = AdBlocker.ABP_REFRESH_MS;
        long now = 1_000_000_000_000L;
        assertEquals(24L * 60 * 60 * 1000, day);
        assertTrue("chưa có bản nào", AdBlocker.abpRefreshDue(0, now));
        assertTrue(AdBlocker.abpRefreshDue(-5, now));
        assertFalse("vừa tải", AdBlocker.abpRefreshDue(now - 1000, now));
        assertFalse("gần đủ một ngày", AdBlocker.abpRefreshDue(now - day + 1, now));
        assertTrue("đủ một ngày", AdBlocker.abpRefreshDue(now - day, now));
        assertTrue("quá một ngày", AdBlocker.abpRefreshDue(now - 3 * day, now));
        assertFalse("đồng hồ lệch nhẹ", AdBlocker.abpRefreshDue(now + 1000, now));
        assertTrue("đồng hồ lùi quá xa", AdBlocker.abpRefreshDue(now + 2 * day, now));
        assertFalse("đồng hồ lệch đúng một ngày thì chưa tính là lùi quá xa", AdBlocker.abpRefreshDue(now + day, now));
        assertTrue("chưa có bản nào dù đồng hồ mới chạy được ít", AdBlocker.abpRefreshDue(0, 1000));
    }

    @Test
    public void readTextDecodesUtf8AndEnforcesLimit() throws Exception {
        String vi = "Quảng cáo ví dụ";
        assertEquals(vi, AdBlocker.readText(new ByteArrayInputStream(vi.getBytes("UTF-8")), 1000));
        assertEquals("", AdBlocker.readText(new ByteArrayInputStream(new byte[0]), 10));
        byte[] ten = new byte[10];
        Arrays.fill(ten, (byte) 'a');
        assertEquals(10, AdBlocker.readText(new ByteArrayInputStream(ten), 10).length());
        try {
            AdBlocker.readText(new ByteArrayInputStream(ten), 9);
            org.junit.Assert.fail("phải báo quá lớn");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("quá lớn"));
        }
    }

    @Test
    public void abpStartsEmptyAndNeverBlocks() {
        AdBlocker b = new AdBlocker();
        assertEquals(0, b.abp().totalRuleCount());
        assertEquals(0L, b.abpTime());
        assertFalse(b.abp().blocks("https://ads.example.com/a.js", "ads.example.com", "x.com", AbpFilter.T_SCRIPT));
        assertEquals("", b.abp().cosmeticCss("x.com"));
    }
}
