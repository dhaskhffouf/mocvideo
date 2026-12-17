package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BufferedBarTest {

    private static final long MIN = 60_000L;

    @Test
    public void bufferedAheadOfPositionIsShownAsIs() {
        assertEquals(150_000, BufferedBar.secondary(150_000, 60_000, 600_000));
    }

    @Test
    public void bufferedBehindPositionNeverShorterThanPlayedPart() {
        // vừa tua tới chỗ chưa đệm: phần mờ chỉ dừng ngay sau phần đã chạy
        assertEquals(300_000, BufferedBar.secondary(120_000, 300_000, 600_000));
    }

    @Test
    public void bufferedEqualToPositionStaysThere() {
        assertEquals(60_000, BufferedBar.secondary(60_000, 60_000, 600_000));
    }

    @Test
    public void bufferedBeyondDurationIsCut() {
        assertEquals(600_000, BufferedBar.secondary(900_000, 60_000, 600_000));
    }

    @Test
    public void fullyBufferedFillsTheBar() {
        assertEquals(600_000, BufferedBar.secondary(600_000, 0, 600_000));
    }

    @Test
    public void unknownBufferedHidesIt() {
        assertEquals(0, BufferedBar.secondary(-1, 60_000, 600_000));
        assertEquals(0, BufferedBar.secondary(-5000, 60_000, 600_000));
    }

    @Test
    public void exoPlayerUnsetTimeHidesIt() {
        // C.TIME_UNSET của ExoPlayer là Long.MIN_VALUE + 1
        assertEquals(0, BufferedBar.secondary(Long.MIN_VALUE + 1, 60_000, 600_000));
        assertEquals(0, BufferedBar.secondary(150_000, 60_000, Long.MIN_VALUE + 1));
    }

    @Test
    public void unknownDurationHidesIt() {
        assertEquals(0, BufferedBar.secondary(150_000, 60_000, 0));
        assertEquals(0, BufferedBar.secondary(150_000, 60_000, -1));
    }

    @Test
    public void positionOutsideRangeIsCutToRange() {
        assertEquals(600_000, BufferedBar.secondary(100_000, 700_000, 600_000));
        assertEquals(100_000, BufferedBar.secondary(100_000, -300, 600_000));
    }

    @Test
    public void veryLongDurationDoesNotOverflowInt() {
        long huge = 10L * Integer.MAX_VALUE;
        assertEquals(Integer.MAX_VALUE, BufferedBar.secondary(huge, 0, huge));
        assertEquals(1_000, BufferedBar.secondary(1_000, 0, huge));
    }

    @Test
    public void resultAlwaysInsideTheBarForManyInputs() {
        long[] values = {-1, 0, 1, 999, 60_000, 599_999, 600_000, 600_001, 5 * MIN * 100};
        for (long buffered : values) {
            for (long position : values) {
                for (long duration : new long[]{-1, 0, 1, 600_000, 5 * MIN * 100}) {
                    int r = BufferedBar.secondary(buffered, position, duration);
                    assertTrue(r >= 0);
                    if (duration <= 0 || buffered < 0) {
                        assertEquals(0, r);
                    } else {
                        assertTrue(r <= duration);
                        assertTrue(r >= Math.min(Math.max(0, position), duration));
                    }
                }
            }
        }
    }

    @Test
    public void youtubeScriptIsOneLineWithoutQuotesThatBreakTheJavaString() {
        String js = BufferedBar.JS_BUFFERED_END;
        assertFalse(js.contains("\n"));
        assertFalse(js.contains("\""));
        assertTrue(js.startsWith("var be=-1;"));
        assertTrue(js.contains("v.buffered"));
        assertTrue(js.contains("catch(e){}"));
    }
}
