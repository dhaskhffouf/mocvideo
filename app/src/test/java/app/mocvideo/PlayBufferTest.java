package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Thông số bộ đệm phải đúng quy tắc của DefaultLoadControl (sai là app sập lúc mở trình phát) và nằm trong giới hạn
 * hợp lý về bộ nhớ.
 */
public class PlayBufferTest {

    @Test
    public void durationsFollowExoPlayerRules() {
        assertTrue("bufferForPlayback không âm", PlayBuffer.FOR_PLAYBACK_MS >= 0);
        assertTrue("bufferForPlaybackAfterRebuffer không âm", PlayBuffer.AFTER_REBUFFER_MS >= 0);
        assertTrue("min >= bufferForPlayback", PlayBuffer.MIN_MS >= PlayBuffer.FOR_PLAYBACK_MS);
        assertTrue("min >= bufferForPlaybackAfterRebuffer", PlayBuffer.MIN_MS >= PlayBuffer.AFTER_REBUFFER_MS);
        assertTrue("max >= min", PlayBuffer.MAX_MS >= PlayBuffer.MIN_MS);
    }

    @Test
    public void bufferIsFiveMinutesAndReloadsNearTheTop() {
        assertEquals(300000, PlayBuffer.MAX_MS);
        assertEquals(270000, PlayBuffer.MIN_MS);
        assertEquals(30000, PlayBuffer.MAX_MS - PlayBuffer.MIN_MS);
    }

    @Test
    public void startThresholdsAreUnchanged() {
        assertEquals(1500, PlayBuffer.FOR_PLAYBACK_MS);
        assertEquals(3000, PlayBuffer.AFTER_REBUFFER_MS);
    }

    @Test
    public void bufferIsMuchLargerThanTheOldFiftySeconds() {
        assertTrue(PlayBuffer.MIN_MS > 50000);
        assertTrue(PlayBuffer.MAX_MS >= 5 * 50000);
    }

    @Test
    public void memoryCapIsBetween32And128Megabytes() {
        long mb = PlayBuffer.MAX_BYTES / (1024L * 1024L);
        assertEquals(96, mb);
        assertTrue(mb >= 32 && mb <= 128);
    }

    @Test
    public void memoryCapFitsTheDefaultExoPlayerLimitAndAnInt() {
        // mặc định của ExoPlayer cho video 2000 đoạn 64 KiB = 125 MiB; trần của mình phải thấp hơn
        assertTrue(PlayBuffer.MAX_BYTES < 2000L * 64 * 1024);
        assertTrue(PlayBuffer.MAX_BYTES > 0);
    }

    @Test
    public void capStillHoldsAboutThreeMinutesOf1080p() {
        // 1080p khoảng 4 Mbps: trần RAM vẫn đủ chừng 3 phút (nhưng ít hơn 5 phút đã chọn)
        long seconds = PlayBuffer.MAX_BYTES * 8L / 4000000L;
        assertTrue("giây: " + seconds, seconds >= 180);
        assertTrue(seconds < PlayBuffer.MAX_MS / 1000);
    }

    @Test
    public void capHoldsTheFullFiveMinutesAt720pOrLower() {
        // 720p khoảng 2 Mbps hoặc thấp hơn: đủ 5 phút trong trần RAM
        long seconds = PlayBuffer.MAX_BYTES * 8L / 2000000L;
        assertTrue("giây: " + seconds, seconds >= PlayBuffer.MAX_MS / 1000);
    }
}
