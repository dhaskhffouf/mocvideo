package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public class PageImageCacheTest {

    private static final class Counting implements PageImageCache.Fetcher {
        final AtomicInteger calls = new AtomicInteger();
        String result;
        boolean fail;

        Counting(String result) {
            this.result = result;
        }

        @Override
        public String fetch(String pageUrl) throws IOException {
            calls.incrementAndGet();
            if (fail) throw new IOException("mất mạng");
            return result;
        }
    }

    @Test
    public void asksEachPageOnlyOnce() throws IOException {
        PageImageCache cache = new PageImageCache();
        Counting f = new Counting("https://cdn.example/a.jpg");
        assertEquals("https://cdn.example/a.jpg", cache.get("p1", f));
        assertEquals("https://cdn.example/a.jpg", cache.get("p1", f));
        assertEquals(1, f.calls.get());
        cache.get("p2", f);
        assertEquals(2, f.calls.get());
    }

    @Test
    public void remembersThatAPageHasNoImage() throws IOException {
        PageImageCache cache = new PageImageCache();
        Counting f = new Counting(null);
        assertNull(cache.get("p1", f));
        assertNull(cache.get("p1", f));
        assertEquals(1, f.calls.get());
    }

    @Test
    public void networkFailureIsNotRememberedSoItIsRetried() throws IOException {
        PageImageCache cache = new PageImageCache();
        Counting f = new Counting("https://cdn.example/a.jpg");
        f.fail = true;
        try {
            cache.get("p1", f);
            fail();
        } catch (IOException e) {
            assertEquals("mất mạng", e.getMessage());
        }
        f.fail = false;
        assertEquals("https://cdn.example/a.jpg", cache.get("p1", f));
        assertEquals(2, f.calls.get());
    }

    @Test
    public void concurrentAskersShareOneFetch() throws Exception {
        final PageImageCache cache = new PageImageCache();
        final CountDownLatch gate = new CountDownLatch(1);
        final AtomicInteger calls = new AtomicInteger();
        final PageImageCache.Fetcher slow = new PageImageCache.Fetcher() {
            @Override
            public String fetch(String pageUrl) throws IOException {
                calls.incrementAndGet();
                try {
                    gate.await();
                } catch (InterruptedException e) {
                    throw new IOException("ngắt");
                }
                return "https://cdn.example/s.jpg";
            }
        };
        final List<String> got = new ArrayList<String>();
        List<Thread> threads = new ArrayList<Thread>();
        for (int i = 0; i < 4; i++) {
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String r = cache.get("p1", slow);
                        synchronized (got) {
                            got.add(r);
                        }
                    } catch (IOException ignored) {
                    }
                }
            });
            threads.add(t);
            t.start();
        }
        Thread.sleep(150);
        gate.countDown();
        for (Thread t : threads) t.join(5000);
        assertEquals(1, calls.get());
        assertEquals(4, got.size());
        for (String r : got) assertEquals("https://cdn.example/s.jpg", r);
    }

    @Test
    public void staysBounded() throws IOException {
        PageImageCache cache = new PageImageCache();
        Counting f = new Counting("https://cdn.example/a.jpg");
        for (int i = 0; i < PageImageCache.MAX * 2; i++) cache.get("p" + i, f);
        assertTrue("còn " + cache.size(), cache.size() <= PageImageCache.MAX);
    }
}
