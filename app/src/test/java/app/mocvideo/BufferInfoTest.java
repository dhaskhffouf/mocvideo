package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Dòng số liệu khi đệm: tốc độ tính từ byte thật, viết kiểu Việt Nam (dấu phẩy), không hiện số vô lý. */
public class BufferInfoTest {

    @Test
    public void bitsPerSecondIsBytesTimesEightOverSeconds() {
        assertEquals(8000000, BufferInfo.bitsPerSecond(1000000, 1000));
        assertEquals(1600000, BufferInfo.bitsPerSecond(1000000, 5000));
        assertEquals(4000000, BufferInfo.bitsPerSecond(500000, 1000));
    }

    @Test
    public void bitsPerSecondIsZeroWithoutDataOrTime() {
        assertEquals(0, BufferInfo.bitsPerSecond(0, 5000));
        assertEquals(0, BufferInfo.bitsPerSecond(-10, 5000));
        assertEquals(0, BufferInfo.bitsPerSecond(1000, 0));
        assertEquals(0, BufferInfo.bitsPerSecond(1000, -5));
    }

    @Test
    public void bitsPerSecondDoesNotOverflowOnBigDownloads() {
        // 3 GB trong 10 giây vẫn ra số đúng (nhân bằng long)
        assertEquals(2400000000L, BufferInfo.bitsPerSecond(3000000000L, 10000));
    }

    @Test
    public void speedUsesCommaAndOneDecimal() {
        assertEquals("1,8 Mbps", BufferInfo.speed(1800000));
        assertEquals("12,5 Mbps", BufferInfo.speed(12500000));
        assertEquals("0,5 Mbps", BufferInfo.speed(500000));
        assertEquals("90,0 Mbps", BufferInfo.speed(90000000));
    }

    @Test
    public void speedBelowAFewKilobitsIsZero() {
        assertEquals("0 Mbps", BufferInfo.speed(0));
        assertEquals("0 Mbps", BufferInfo.speed(49999));
        assertEquals("0,1 Mbps", BufferInfo.speed(50000));
    }

    @Test
    public void formatShowsQualitySpeedAndSeconds() {
        // 1,25 MB trong 6 giây = 1,67 Mbps
        assertEquals("Đang đệm 1080p · tải 1,7 Mbps · đợi 6 giây", BufferInfo.format("1080p", 1250000, 6000));
    }

    @Test
    public void formatWithoutQualitySkipsIt() {
        assertEquals("Đang đệm · tải 0 Mbps · đợi 3 giây", BufferInfo.format(null, 0, 3000));
        assertEquals("Đang đệm · tải 0 Mbps · đợi 3 giây", BufferInfo.format("", 0, 3999));
    }

    @Test
    public void formatShowsZeroWhenNothingWasDownloaded() {
        String s = BufferInfo.format("HD", 0, 9000);
        assertTrue(s, s.contains("tải 0 Mbps"));
        assertTrue(s, s.contains("đợi 9 giây"));
    }

    @Test
    public void formatNeverShowsNegativeSeconds() {
        assertEquals("Đang đệm SD · tải 0 Mbps · đợi 0 giây", BufferInfo.format("SD", 100, -5));
        assertEquals("Đang đệm SD · tải 0 Mbps · đợi 0 giây", BufferInfo.format("SD", 100, -5000));
    }

    @Test
    public void secondsAreRoundedDown() {
        assertTrue(BufferInfo.format("SD", 1000, 2999).endsWith("đợi 2 giây"));
        assertTrue(BufferInfo.format("SD", 1000, 3000).endsWith("đợi 3 giây"));
    }

    @Test
    public void showThresholdIsTwoSeconds() {
        assertEquals(2000, BufferInfo.SHOW_AFTER_MS);
    }
}
