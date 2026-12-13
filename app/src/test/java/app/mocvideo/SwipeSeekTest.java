package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SwipeSeekTest {
    @Test
    public void fullWidthSwipeIsTwoMinutes() {
        assertEquals(120000L + 60000L, SwipeSeek.targetMs(60000L, 1000f, 1000, 3600000L));
        assertEquals(0L, SwipeSeek.targetMs(60000L, -1000f, 1000, 3600000L)); // lùi quá đầu thì dừng ở 0
        assertEquals(600000L - 120000L, SwipeSeek.targetMs(600000L, -1000f, 1000, 3600000L));
    }

    @Test
    public void shortSwipeSeeksProportionally() {
        // 25% chiều ngang = 30 giây
        assertEquals(100000L + 30000L, SwipeSeek.targetMs(100000L, 250f, 1000, 3600000L));
        assertEquals(100000L - 30000L, SwipeSeek.targetMs(100000L, -250f, 1000, 3600000L));
    }

    @Test
    public void targetIsRoundedToWholeSeconds() {
        // 1 điểm ảnh trên 1000 = 0,12 giây: chưa tới nửa giây thì ở nguyên chỗ
        assertEquals(50000L, SwipeSeek.targetMs(50000L, 1f, 1000, 3600000L));
        // 5 điểm = 0,6 giây, làm tròn lên 1 giây
        assertEquals(51000L, SwipeSeek.targetMs(50000L, 5f, 1000, 3600000L));
    }

    @Test
    public void targetStaysInsideVideo() {
        assertEquals(0L, SwipeSeek.targetMs(10000L, -1000f, 1000, 3600000L));
        assertEquals(100000L, SwipeSeek.targetMs(90000L, 1000f, 1000, 100000L)); // hết video
        // chưa biết độ dài: chỉ chặn ở 0, tua tới không bị chặn
        assertEquals(230000L, SwipeSeek.targetMs(110000L, 1000f, 1000, 0L));
        assertEquals(0L, SwipeSeek.targetMs(5000L, -1000f, 1000, 0L));
    }

    @Test
    public void zeroWidthChangesNothing() {
        assertEquals(42000L, SwipeSeek.targetMs(42000L, 500f, 0, 100000L));
    }

    @Test
    public void horizontalStartNeedsSlopAndHorizontalBias() {
        assertTrue(SwipeSeek.isHorizontalStart(30f, 5f, 16f));
        assertTrue(SwipeSeek.isHorizontalStart(-30f, 5f, 16f));
        assertFalse(SwipeSeek.isHorizontalStart(10f, 0f, 16f)); // chưa quá ngưỡng chạm
        assertFalse(SwipeSeek.isHorizontalStart(30f, 40f, 16f)); // lệch dọc nhiều hơn
        assertFalse(SwipeSeek.isHorizontalStart(30f, -30f, 16f)); // bằng nhau thì không tính là ngang
    }

    @Test
    public void hintShowsTargetAndSignedChange() {
        assertEquals("12:34 (+0:35)", SwipeSeek.hint(12 * 60000L + 34000L - 35000L, 12 * 60000L + 34000L));
        assertEquals("11:59 (-0:20)", SwipeSeek.hint(12 * 60000L + 19000L, 11 * 60000L + 59000L));
        assertEquals("1:02:03 (+1:00)", SwipeSeek.hint(3723000L - 60000L, 3723000L));
        assertEquals("3:00 (+0:00)", SwipeSeek.hint(180000L, 180000L));
    }

    @Test
    public void clockMatchesPlayerFormat() {
        assertEquals("0:00", SwipeSeek.clock(0));
        assertEquals("0:09", SwipeSeek.clock(9999));
        assertEquals("1:05", SwipeSeek.clock(65000));
        assertEquals("1:00:00", SwipeSeek.clock(3600000));
        assertEquals("0:00", SwipeSeek.clock(-5000));
    }
}
