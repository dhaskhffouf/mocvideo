package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CueTrackerTest {
    private static String wrap(String json) {
        return "\"" + json.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    @Test
    public void noCuesNoLines() {
        CueTracker c = new CueTracker();
        assertNull(c.observe(1000));
        assertNull(c.observe(500_000));
    }

    @Test
    public void normalPlayAcrossACueIsLoggedOnce() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{1_252_800, 1_471_000});
        assertNull(c.observe(1_250_000));
        assertEquals("Vị trí vừa qua mốc quảng cáo 20:52 (đã cắt, chưa thấy quảng cáo)", c.observe(1_253_000));
        assertNull(c.observe(1_254_000));
    }

    @Test
    public void cueIsHitWhenPositionEqualsIt() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{60_000});
        c.observe(59_000);
        assertEquals("Vị trí vừa qua mốc quảng cáo 1:00 (đã cắt, chưa thấy quảng cáo)", c.observe(60_000));
    }

    @Test
    public void firstSampleOnlyRemembersThePosition() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{60_000});
        assertNull(c.observe(900_000)); // mở video giữa chừng: không có "mốc vừa qua"
        assertNull(c.observe(901_000));
    }

    @Test
    public void seekingOverSeveralCuesIsDescribed() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{332_100, 568_100, 652_000, 818_500, 1_252_800, 1_471_000, 1_848_400});
        c.observe(100_000);
        String line = c.observe(1_300_000);
        assertEquals("Vị trí đi từ 1:40 tới 21:40, đi qua 5 mốc quảng cáo (5:32, 9:28, 10:52, 13:38, 20:52; đã cắt, chưa thấy quảng cáo)", line);
    }

    @Test
    public void listIsCutAfterFiveCues() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{10_000, 20_000, 30_000, 40_000, 50_000, 60_000});
        c.observe(1000);
        String line = c.observe(100_000);
        assertTrue(line, line.contains("đi qua 6 mốc quảng cáo (0:10, 0:20, 0:30, 0:40, 0:50, …;"));
    }

    @Test
    public void jumpOverOneCueIsATeuNotANormalStep() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{60_000});
        c.observe(50_000);
        String line = c.observe(70_000); // 20 s trong một lần hỏi: tua
        assertTrue(line, line.startsWith("Vị trí đi từ 0:50 tới 1:10, đi qua 1 mốc quảng cáo (1:00;"));
    }

    @Test
    public void goingBackwardsNeverReportsButCrossingAgainDoes() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{60_000});
        c.observe(59_000);
        assertTrue(c.observe(61_000) != null);
        assertNull(c.observe(10_000)); // tua lùi
        c.observe(58_500);
        assertTrue(c.observe(60_500) != null);
    }

    @Test
    public void resetForgetsEverything() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{60_000});
        c.observe(59_000);
        c.reset();
        assertEquals(0, c.count());
        assertNull(c.observe(61_000));
    }

    @Test
    public void setCuesDropsNonPositiveAndDuplicates() {
        CueTracker c = new CueTracker();
        c.setCues(new long[]{0, -1, 5000, 5000, 3000});
        assertEquals(2, c.count());
        c.setCues(null);
        assertEquals(0, c.count());
    }

    @Test
    public void parseProbeReadsCuesFromWebViewResult() {
        long[] a = CueTracker.parseProbe(wrap("{\"ok\":1,\"cues\":[332100,568100,0]}"));
        assertEquals(3, a.length);
        assertEquals(332_100L, a[0]);
        assertEquals(568_100L, a[1]);
    }

    @Test
    public void parseProbeToleratesJunk() {
        assertEquals(0, CueTracker.parseProbe(null).length);
        assertEquals(0, CueTracker.parseProbe("null").length);
        assertEquals(0, CueTracker.parseProbe("\"không phải json\"").length);
        assertEquals(0, CueTracker.parseProbe(wrap("{\"ok\":0}")).length);
    }
}
