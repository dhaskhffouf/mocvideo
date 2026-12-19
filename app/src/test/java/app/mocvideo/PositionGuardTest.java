package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PositionGuardTest {
    private static final long DUR = 900000;

    /** Đang xem bình thường tới 5:00 rồi quảng cáo hiện. */
    private static PositionGuard watched() {
        PositionGuard g = new PositionGuard();
        for (int i = 0; i < 10; i++) g.observe(i * 500L, 295000 + i * 500L, DUR, false);
        g.adSeen(DUR);
        return g;
    }

    @Test
    public void noAdNeverActs() {
        PositionGuard g = new PositionGuard();
        assertEquals(PositionGuard.NONE, g.observe(0, 40000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(500, 1000, DUR, false)); // lùi mà không có quảng cáo: không can thiệp
        assertEquals(-1, g.beforeAd());
    }

    @Test
    public void remembersPositionBeforeAd() {
        PositionGuard g = watched();
        assertEquals(299500, g.beforeAd());
    }

    @Test
    public void dropAfterAdTriggersSeekToRememberedPosition() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.SEEK, g.observe(10000, 40000, DUR, false));
        assertEquals(299500, g.target());
        assertEquals(1, g.tries());
    }

    @Test
    public void healthyPositionAfterAdDoesNothing() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.NONE, g.observe(10000, 299800, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(10500, 300300, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(11000, 295000, DUR, false)); // lùi dưới 10 giây thì bỏ qua
    }

    @Test
    public void followsProgressWhileWatchingDuringWindow() {
        PositionGuard g = watched();
        g.observe(10000, 300000, DUR, false);
        g.observe(20000, 310000, DUR, false);
        // 25 giây sau quảng cáo trang tua nhầm về 0:40: tua về chỗ vừa xem tới, không phải chỗ trước quảng cáo
        assertEquals(PositionGuard.SEEK, g.observe(25000, 40000, DUR, false));
        assertEquals(310000, g.target());
    }

    @Test
    public void retriesOnlyAfterDelayThenGivesUpOnce() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.SEEK, g.observe(10000, 40000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(10500, 40500, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(10000 + PositionGuard.RETRY_MS - 1, 41000, DUR, false));
        assertEquals(PositionGuard.SEEK, g.observe(10000 + PositionGuard.RETRY_MS, 42000, DUR, false));
        assertEquals(2, g.tries());
        assertEquals(PositionGuard.NONE, g.observe(13000, 43000, DUR, false));
        assertEquals(PositionGuard.GAVE_UP, g.observe(10000 + 2 * PositionGuard.RETRY_MS, 44000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(16000, 45000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(17000, 46000, DUR, false));
    }

    @Test
    public void successfulSeekStopsWatching() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.SEEK, g.observe(10000, 40000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(12500, 299600, DUR, false));
        // đã xong việc: người dùng chủ ý xem lại từ đầu bằng cách khác thì không bị ép
        assertEquals(PositionGuard.NONE, g.observe(13000, 1000, DUR, false));
    }

    @Test
    public void userSeekStopsWatching() {
        PositionGuard g = watched();
        g.userSeek();
        assertEquals(PositionGuard.NONE, g.observe(10000, 40000, DUR, false));
    }

    @Test
    public void loopAndNearEndAreLeftAlone() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.NONE, g.observe(10000, 1000, DUR, true));

        PositionGuard h = new PositionGuard();
        h.observe(0, DUR - 5000, DUR, false);
        h.adSeen(DUR);
        assertEquals(PositionGuard.NONE, h.observe(10000, 500, DUR, false)); // sát cuối video, lùi về đầu là bình thường
    }

    @Test
    public void windowExpires() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.NONE, g.observe(10000, 299900, DUR, false)); // bắt đầu tính cửa sổ từ đây
        assertEquals(PositionGuard.NONE, g.observe(10000 + PositionGuard.WINDOW_MS + 1, 40000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(50000, 20000, DUR, false));
    }

    @Test
    public void adWithUnknownPositionBeforeIsIgnored() {
        PositionGuard g = new PositionGuard();
        g.adSeen(0); // quảng cáo đầu video, chưa biết vị trí video chính
        assertEquals(-1, g.beforeAd());
        assertEquals(PositionGuard.NONE, g.observe(5000, 40000, DUR, false));
        assertEquals(PositionGuard.NONE, g.observe(5500, 1000, DUR, false));
    }

    @Test
    public void backToBackAdsKeepFirstPositionAndRestartWindow() {
        PositionGuard g = watched();
        g.observe(10000, 299900, DUR, false); // giữa hai quảng cáo
        g.adSeen(DUR);
        assertEquals(299500, g.beforeAd());
        assertEquals(PositionGuard.SEEK, g.observe(60000, 40000, DUR, false));
    }

    @Test
    public void unknownCurrentPositionIsSkipped() {
        PositionGuard g = watched();
        assertEquals(PositionGuard.NONE, g.observe(10000, 0, DUR, false));
        assertEquals(PositionGuard.SEEK, g.observe(10500, 40000, DUR, false));
    }

    @Test
    public void adVideoStillInPlayerIsNotMistakenForDrop() {
        PositionGuard g = watched();
        // vài lần thăm dò đầu sau khi cờ quảng cáo tắt, phần tử video vẫn là video quảng cáo dài 15 giây
        assertEquals(PositionGuard.NONE, g.observe(10000, 14000, 15000, false));
        assertEquals(PositionGuard.NONE, g.observe(10500, 15000, 15000, false));
        // video chính trở lại nhưng bị tua nhầm về 0:40
        assertEquals(PositionGuard.SEEK, g.observe(11000, 40000, DUR, false));
        assertEquals(299500, g.target());
    }

    @Test
    public void resetForgetsEverything() {
        PositionGuard g = watched();
        g.reset();
        assertEquals(-1, g.beforeAd());
        assertEquals(PositionGuard.NONE, g.observe(10000, 40000, DUR, false));
    }
}
