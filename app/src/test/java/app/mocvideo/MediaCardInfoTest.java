package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MediaCardInfoTest {

    @Test
    public void durationPrefersLiveThenSavedThenUnknown() {
        assertEquals(3_600_000L, MediaCardInfo.duration(3_600_000L, 100L));
        assertEquals(100L, MediaCardInfo.duration(0L, 100L));
        assertEquals(100L, MediaCardInfo.duration(-9_223_372_036_854_775_807L, 100L)); // C.TIME_UNSET của ExoPlayer
        assertEquals(-1L, MediaCardInfo.duration(0L, 0L));
        assertEquals(-1L, MediaCardInfo.duration(-1L, -5L));
        assertEquals(1L, MediaCardInfo.duration(1L, 500L));
        assertEquals(1L, MediaCardInfo.duration(0L, 1L));
    }

    @Test
    public void positionStaysInsideTheVideo() {
        assertEquals(0L, MediaCardInfo.clamp(-5L, 1000L));
        assertEquals(0L, MediaCardInfo.clamp(0L, 1000L));
        assertEquals(500L, MediaCardInfo.clamp(500L, 1000L));
        assertEquals(1000L, MediaCardInfo.clamp(1000L, 1000L));
        assertEquals(1000L, MediaCardInfo.clamp(1001L, 1000L));
        assertEquals(1000L, MediaCardInfo.clamp(99_999L, 1000L));
    }

    @Test
    public void unknownDurationOnlyBlocksNegativePositions() {
        assertEquals(99_999L, MediaCardInfo.clamp(99_999L, -1L));
        assertEquals(99_999L, MediaCardInfo.clamp(99_999L, 0L));
        assertEquals(0L, MediaCardInfo.clamp(-1L, -1L));
    }

    @Test
    public void speedMustBePositiveAndFinite() {
        assertEquals(1.5f, MediaCardInfo.speed(1.5f), 0f);
        assertEquals(0.25f, MediaCardInfo.speed(0.25f), 0f);
        assertEquals(1f, MediaCardInfo.speed(0f), 0f);
        assertEquals(1f, MediaCardInfo.speed(-2f), 0f);
        assertEquals(1f, MediaCardInfo.speed(Float.NaN), 0f);
        assertEquals(1f, MediaCardInfo.speed(Float.POSITIVE_INFINITY), 0f);
        assertEquals(1f, MediaCardInfo.speed(Float.NEGATIVE_INFINITY), 0f);
    }

    @Test
    public void sourceNames() {
        assertEquals("YouTube", MediaCardInfo.source(true));
        assertEquals("Facebook", MediaCardInfo.source(false));
    }

    @Test
    public void refreshDueRules() {
        assertTrue(MediaCardInfo.refreshDue(10_000L, -1L, 5000L));
        assertTrue(MediaCardInfo.refreshDue(0L, -1L, 5000L));
        assertFalse(MediaCardInfo.refreshDue(10_000L, 9_000L, 5000L));
        assertFalse(MediaCardInfo.refreshDue(14_999L, 10_000L, 5000L));
        assertTrue(MediaCardInfo.refreshDue(15_000L, 10_000L, 5000L));
        assertTrue(MediaCardInfo.refreshDue(20_000L, 10_000L, 5000L));
        assertTrue(MediaCardInfo.refreshDue(5_000L, 10_000L, 5000L)); // đồng hồ chạy lùi
        assertFalse(MediaCardInfo.refreshDue(10_000L, 10_000L, 5000L));
        assertTrue(MediaCardInfo.refreshDue(0L, 0L, 0L));
    }

    @Test
    public void lastZeroIsAValidTimeNotNeverRefreshed() {
        assertFalse(MediaCardInfo.refreshDue(100L, 0L, 5000L));
    }

    @Test
    public void sampleSizeKeepsEnoughPixels() {
        assertEquals(1, MediaCardInfo.sampleSize(480, 360, 512));
        assertEquals(1, MediaCardInfo.sampleSize(480, 360, 480));
        assertEquals(1, MediaCardInfo.sampleSize(480, 360, 300));
        assertEquals(2, MediaCardInfo.sampleSize(1280, 720, 640));
        assertEquals(2, MediaCardInfo.sampleSize(1280, 720, 512));
        assertEquals(1, MediaCardInfo.sampleSize(1280, 720, 700));
        assertEquals(4, MediaCardInfo.sampleSize(2560, 1440, 640));
        assertEquals(2, MediaCardInfo.sampleSize(720, 1280, 640)); // cạnh dài là chiều cao
        assertEquals(1, MediaCardInfo.sampleSize(0, 0, 512));
        assertEquals(1, MediaCardInfo.sampleSize(4000, 3000, 0));
        assertEquals(1, MediaCardInfo.sampleSize(4000, 3000, -3));
    }

    @Test
    public void ofCombinesEverything() {
        MediaCardInfo c = MediaCardInfo.of(true, 15_000L, 0L, 3_751_000L, 1f, true);
        assertTrue(c.playing);
        assertEquals(15_000L, c.positionMs);
        assertEquals(3_751_000L, c.durationMs);
        assertEquals(1f, c.speed, 0f);
        assertEquals("YouTube", c.source);
    }

    @Test
    public void ofClampsPositionAndFixesSpeed() {
        MediaCardInfo c = MediaCardInfo.of(false, 9_000_000L, 60_000L, 0L, 0f, false);
        assertFalse(c.playing);
        assertEquals(60_000L, c.positionMs);
        assertEquals(60_000L, c.durationMs);
        assertEquals("Facebook", c.source);
        // đang phát mà tốc độ hỏng thì coi là 1x
        assertEquals(1f, MediaCardInfo.of(true, 0L, 1000L, 0L, 0f, false).speed, 0f);
    }

    @Test
    public void pausedCardHasZeroSpeedPlayingCardKeepsSpeed() {
        assertEquals(0f, MediaCardInfo.of(false, 0L, 1000L, 0L, 1.5f, true).speed, 0f);
        assertEquals(1.5f, MediaCardInfo.of(true, 0L, 1000L, 0L, 1.5f, true).speed, 0f);
    }

    @Test
    public void ofUsesLiveDurationWhenBothAreKnown() {
        MediaCardInfo c = MediaCardInfo.of(true, 80_000L, 60_000L, 90_000L, 1f, true);
        assertEquals(60_000L, c.durationMs);
        assertEquals(60_000L, c.positionMs); // vị trí bị chặn theo thời lượng đang đọc, không theo số đã lưu
    }

    @Test
    public void ofWithoutAnyDurationKeepsPosition() {
        MediaCardInfo c = MediaCardInfo.of(true, 42_000L, -1L, 0L, 2f, true);
        assertEquals(-1L, c.durationMs);
        assertEquals(42_000L, c.positionMs);
        assertEquals(2f, c.speed, 0f);
    }

    @Test
    public void ofNegativePositionBecomesZero() {
        assertEquals(0L, MediaCardInfo.of(true, -50L, 1000L, 0L, 1f, true).positionMs);
    }
}
