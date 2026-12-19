package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AdRequestCountTest {
    private static final String[] ADS = {
            "https://securepubads.g.doubleclick.net/pagead/id",
            "https://pagead2.googlesyndication.com/pagead/js/x.js",
            "https://www.googleadservices.com/pagead/conversion/1/",
            "https://m.youtube.com/api/stats/ads?ver=2",
            "https://m.youtube.com/ptracking?pltype=adhost",
            "https://rr1---sn-abc.googlevideo.com/videoplayback?id=1&oad=1&expire=1",
            "https://rr1---sn-abc.googlevideo.com/videoplayback?oad=1",
            "https://rr1---sn-abc.googlevideo.com/videoplayback?id=1&ctier=L&itag=18",
    };
    private static final String[] NOT_ADS = {
            "https://m.youtube.com/watch?v=abcdefghijk&hl=vi",
            "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
            "https://rr1---sn-abc.googlevideo.com/videoplayback?id=1&ctier=A&itag=18",
            "https://m.youtube.com/youtubei/v1/player",
            "",
    };

    @Test
    public void categoriesAgreeWithIsAdRequestForEverySample() {
        for (String u : ADS) {
            assertTrue(u, YtExtractor.isAdRequest(u));
            assertTrue(u, any(AdRequestCount.categories(u)));
        }
        for (String u : NOT_ADS) {
            assertFalse(u, YtExtractor.isAdRequest(u));
            assertFalse(u, any(AdRequestCount.categories(u)));
        }
        assertFalse(any(AdRequestCount.categories(null)));
    }

    private static boolean any(boolean[] c) {
        for (boolean b : c) if (b) return true;
        return false;
    }

    @Test
    public void countsPerCategoryAndOneUrlCanBelongToSeveral() {
        AdRequestCount c = new AdRequestCount();
        assertEquals("chưa chặn yêu cầu quảng cáo nào", c.peek());
        c.add(ADS[0]);
        c.add(ADS[1]);
        c.add(ADS[3]);
        c.add(ADS[4]);
        c.add("https://x.googlevideo.com/videoplayback?oad=1&ctier=L"); // vừa oad vừa ctier, chỉ tính 1 yêu cầu
        c.add(NOT_ADS[0]);
        assertEquals(5, c.total());
        assertEquals("đã chặn 5 yêu cầu quảng cáo (doubleclick 1, pagead 2, stats/ads 1, ptracking 1, oad 1, ctier 1)", c.peek());
        // peek không xóa
        assertEquals(5, c.total());
    }

    @Test
    public void takeAndResetStartsOver() {
        AdRequestCount c = new AdRequestCount();
        c.add(ADS[7]);
        c.add(ADS[7]);
        assertEquals("đã chặn 2 yêu cầu quảng cáo (ctier 2)", c.takeAndReset());
        assertEquals(0, c.total());
        assertEquals("chưa chặn yêu cầu quảng cáo nào", c.peek());
        c.add(ADS[5]);
        assertEquals("đã chặn 1 yêu cầu quảng cáo (oad 1)", c.takeAndReset());
        c.add(ADS[5]);
        c.reset();
        assertEquals("chưa chặn yêu cầu quảng cáo nào", c.peek());
    }

    @Test
    public void neverStoresUrls() {
        AdRequestCount c = new AdRequestCount();
        c.add("https://secret.example.doubleclick.net/pagead/token=SECRET123");
        String text = c.peek();
        assertFalse(text, text.contains("SECRET123"));
        assertFalse(text, text.contains("secret"));
        assertFalse(text, text.contains("http"));
    }

    @Test
    public void addIsSafeFromManyThreads() throws Exception {
        final AdRequestCount c = new AdRequestCount();
        Thread[] ts = new Thread[4];
        for (int i = 0; i < ts.length; i++) {
            ts[i] = new Thread(new Runnable() {
                @Override
                public void run() {
                    for (int j = 0; j < 500; j++) c.add(ADS[3]);
                }
            });
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        assertEquals(2000, c.total());
    }
}
