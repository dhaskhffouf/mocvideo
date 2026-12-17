package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Bộ đệm chọn theo RAM máy: máy mạnh đệm nhiều, máy yếu đệm ít; mọi mức phải đúng quy tắc của DefaultLoadControl (sai
 * là app sập lúc mở trình phát) và không chiếm quá phần bộ nhớ app được cấp.
 */
public class PlayBufferTest {

    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;
    private static final long NO_HEAP_LIMIT = 0;

    private static PlayBuffer.Config at(double gib) {
        return PlayBuffer.forDevice((long) (gib * GIB), NO_HEAP_LIMIT, false);
    }

    // ---- bảng chọn theo RAM ----

    @Test
    public void twelveGigabytePhoneGetsTheBiggestBuffer() {
        PlayBuffer.Config c = at(11.2); // máy 12 GB thường báo khoảng 11 GB
        assertEquals(300000, c.maxMs);
        assertEquals(270000, c.minMs);
        assertEquals(96 * MIB, c.maxBytes);
    }

    @Test
    public void eightGigabytePhoneStillCountsAsTop() {
        PlayBuffer.Config c = at(7.4); // máy 8 GB thường báo khoảng 7,4 GB
        assertEquals(300000, c.maxMs);
        assertEquals(96 * MIB, c.maxBytes);
    }

    @Test
    public void sixGigabytePhoneGetsThreeMinutes() {
        PlayBuffer.Config c = at(5.6);
        assertEquals(180000, c.maxMs);
        assertEquals(150000, c.minMs);
        assertEquals(72 * MIB, c.maxBytes);
    }

    @Test
    public void fourGigabytePhoneGetsTwoMinutes() {
        PlayBuffer.Config c = at(3.7);
        assertEquals(120000, c.maxMs);
        assertEquals(90000, c.minMs);
        assertEquals(48 * MIB, c.maxBytes);
    }

    @Test
    public void smallPhonesKeepTheOldBuffer() {
        for (double gib : new double[]{3.0, 2.0, 1.0}) {
            PlayBuffer.Config c = at(gib);
            assertEquals("RAM " + gib, 50000, c.maxMs);
            assertEquals("RAM " + gib, 15000, c.minMs);
            assertEquals("RAM " + gib, 24 * MIB, c.maxBytes);
        }
    }

    // ---- sát các ngưỡng ----

    @Test
    public void thresholdsAreInclusiveOnTheUpperSide() {
        assertEquals(300000, PlayBuffer.forDevice(PlayBuffer.TOP_RAM, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(180000, PlayBuffer.forDevice(PlayBuffer.TOP_RAM - 1, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(180000, PlayBuffer.forDevice(PlayBuffer.HIGH_RAM, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(120000, PlayBuffer.forDevice(PlayBuffer.HIGH_RAM - 1, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(120000, PlayBuffer.forDevice(PlayBuffer.MID_RAM, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(50000, PlayBuffer.forDevice(PlayBuffer.MID_RAM - 1, NO_HEAP_LIMIT, false).maxMs);
    }

    @Test
    public void thresholdsAreWhatWasAgreed() {
        assertEquals(7 * GIB, PlayBuffer.TOP_RAM);
        assertEquals(5L * GIB + GIB / 2, PlayBuffer.HIGH_RAM);
        assertEquals(3L * GIB + GIB / 2, PlayBuffer.MID_RAM);
    }

    // ---- máy RAM thấp, RAM không rõ ----

    @Test
    public void lowRamFlagWinsEvenOnABigPhone() {
        PlayBuffer.Config c = PlayBuffer.forDevice(12 * GIB, NO_HEAP_LIMIT, true);
        assertEquals(50000, c.maxMs);
        assertEquals(24 * MIB, c.maxBytes);
    }

    @Test
    public void unknownRamIsTreatedAsWeak() {
        assertEquals(50000, PlayBuffer.forDevice(0, NO_HEAP_LIMIT, false).maxMs);
        assertEquals(50000, PlayBuffer.forDevice(-1, NO_HEAP_LIMIT, false).maxMs);
    }

    // ---- trần theo bộ nhớ app được cấp ----

    @Test
    public void capIsAtMostAThirdOfTheAppHeap() {
        PlayBuffer.Config c = PlayBuffer.forDevice(12 * GIB, 192 * MIB, false);
        assertEquals(64 * MIB, c.maxBytes);
        c = PlayBuffer.forDevice(12 * GIB, 96 * MIB, false);
        assertEquals(32 * MIB, c.maxBytes);
    }

    @Test
    public void bigHeapDoesNotRaiseTheCapAboveTheTier() {
        assertEquals(96 * MIB, PlayBuffer.forDevice(12 * GIB, 512 * MIB, false).maxBytes);
        assertEquals(96 * MIB, PlayBuffer.forDevice(12 * GIB, 8L * GIB, false).maxBytes);
        assertEquals(24 * MIB, PlayBuffer.forDevice(1 * GIB, 8L * GIB, false).maxBytes);
    }

    @Test
    public void capNeverDropsBelowTheFloor() {
        assertEquals(PlayBuffer.MIN_CAP_BYTES, PlayBuffer.forDevice(12 * GIB, 12 * MIB, false).maxBytes);
        assertEquals(PlayBuffer.MIN_CAP_BYTES, PlayBuffer.forDevice(1 * GIB, 1, false).maxBytes);
    }

    @Test
    public void heapLimitDoesNotChangeTheDurations() {
        PlayBuffer.Config free = PlayBuffer.forDevice(12 * GIB, NO_HEAP_LIMIT, false);
        PlayBuffer.Config tight = PlayBuffer.forDevice(12 * GIB, 100 * MIB, false);
        assertEquals(free.maxMs, tight.maxMs);
        assertEquals(free.minMs, tight.minMs);
    }

    @Test
    public void unlimitedHeapIsHandled() {
        assertEquals(96 * MIB, PlayBuffer.forDevice(12 * GIB, Long.MAX_VALUE, false).maxBytes);
    }

    // ---- đúng quy tắc của ExoPlayer, hợp lý ----

    private static void assertValid(String label, PlayBuffer.Config c) {
        assertTrue(label + ": bufferForPlayback không âm", PlayBuffer.FOR_PLAYBACK_MS >= 0);
        assertTrue(label + ": bufferForPlaybackAfterRebuffer không âm", PlayBuffer.AFTER_REBUFFER_MS >= 0);
        assertTrue(label + ": min >= bufferForPlayback", c.minMs >= PlayBuffer.FOR_PLAYBACK_MS);
        assertTrue(label + ": min >= bufferForPlaybackAfterRebuffer", c.minMs >= PlayBuffer.AFTER_REBUFFER_MS);
        assertTrue(label + ": max >= min", c.maxMs >= c.minMs);
        assertTrue(label + ": trần dung lượng dương", c.maxBytes > 0);
    }

    @Test
    public void everyConfigFollowsExoPlayerRules() {
        double[] rams = {0, 0.5, 1, 2, 3, 3.4, 3.5, 3.6, 4, 5, 5.4, 5.5, 5.6, 6, 7, 7.1, 8, 12, 16, 24};
        long[] heaps = {-1, 0, 1, 12 * MIB, 64 * MIB, 192 * MIB, 256 * MIB, 512 * MIB, Long.MAX_VALUE};
        for (double r : rams) {
            for (long h : heaps) {
                for (boolean low : new boolean[]{false, true}) {
                    assertValid("RAM " + r + " heap " + h + " low " + low,
                            PlayBuffer.forDevice((long) (r * GIB), h, low));
                }
            }
        }
    }

    @Test
    public void moreRamNeverMeansASmallerBuffer() {
        PlayBuffer.Config previous = null;
        for (double gib : new double[]{1, 2, 3, 3.5, 4, 5, 5.5, 6, 7, 8, 12, 16}) {
            PlayBuffer.Config c = at(gib);
            if (previous != null) {
                assertTrue("RAM " + gib, c.maxMs >= previous.maxMs);
                assertTrue("RAM " + gib, c.minMs >= previous.minMs);
                assertTrue("RAM " + gib, c.maxBytes >= previous.maxBytes);
            }
            previous = c;
        }
    }

    @Test
    public void startThresholdsAreUnchanged() {
        assertEquals(1500, PlayBuffer.FOR_PLAYBACK_MS);
        assertEquals(3000, PlayBuffer.AFTER_REBUFFER_MS);
    }

    @Test
    public void nonLowTiersReloadWithin30SecondsOfTheTop() {
        for (double gib : new double[]{3.6, 5.6, 8}) {
            PlayBuffer.Config c = at(gib);
            assertEquals("RAM " + gib, 30000, c.maxMs - c.minMs);
        }
    }

    @Test
    public void everyCapFitsInsideTheExoPlayerDefaultAndAnInt() {
        // mặc định của ExoPlayer cho video là 2000 đoạn 64 KiB = 125 MiB; mọi trần của mình thấp hơn
        for (double gib : new double[]{1, 4, 6, 12}) {
            long bytes = at(gib).maxBytes;
            assertTrue(bytes > 0 && bytes < 2000L * 64 * 1024);
        }
    }

    @Test
    public void topTierHoldsFullFiveMinutesAt720pAndAboutThreeAt1080p() {
        long bytes = at(12).maxBytes;
        assertTrue(bytes * 8L / 2000000L >= 300);  // 720p, khoảng 2 Mbps
        long at1080 = bytes * 8L / 4000000L;       // 1080p, khoảng 4 Mbps
        assertTrue("giây: " + at1080, at1080 >= 180 && at1080 < 300);
    }
}
