package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.TimeZone;

public class UsageMeterTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long MIN = 60_000L;
    private static final long MB = 1024L * 1024L;
    /** 12:30 UTC ngày 22/12/2026 */
    private static final long WALL = 1_797_942_600_000L;

    private static UsageMeter.Sample s(long atMin, long rxMb, long txMb, int net, int pct, long uah, int state,
                                       boolean playing) {
        UsageMeter.Sample x = new UsageMeter.Sample();
        x.atMs = atMin * MIN;
        x.rxBytes = rxMb * MB;
        x.txBytes = txMb * MB;
        x.net = net;
        x.pct = pct;
        x.chargeUah = uah;
        x.state = state;
        x.playing = playing;
        return x;
    }

    @Test
    public void stateOfCombinesVisibilityAndScreen() {
        assertEquals(UsageMeter.ST_SHOWN, UsageMeter.stateOf(true, true));
        assertEquals(UsageMeter.ST_BG_ON, UsageMeter.stateOf(false, true));
        assertEquals(UsageMeter.ST_BG_OFF, UsageMeter.stateOf(false, false));
        assertEquals(UsageMeter.ST_BG_OFF, UsageMeter.stateOf(true, false));
    }

    @Test
    public void attributesIntervalToPreviousStateAndNetwork() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 100, 10, UsageMeter.NET_MOBILE, 62, 3_000_000, UsageMeter.ST_SHOWN, true));
        // 3 phút hiện trên 4G, rồi tắt màn hình
        m.sample(s(3, 130, 11, UsageMeter.NET_MOBILE, 62, 2_990_000, UsageMeter.ST_BG_OFF, true));
        // 28 phút nền tắt màn trên 4G
        m.sample(s(31, 150, 12, UsageMeter.NET_MOBILE, 58, 2_800_000, UsageMeter.ST_BG_OFF, true));
        String r = m.stop(UTC, null);
        assertTrue(r, r.startsWith("ĐO 12:30→13:01 (31 phút)"));
        assertTrue(r, r.contains("Pin: 62%→58% (\u22124%, \u2212200 mAh)"));
        assertTrue(r, r.contains("Hiện 3 phút | Nền màn sáng 0 giây | Nền tắt màn 28 phút | Đang phát 31 phút"));
        assertTrue(r, r.contains("Data nhận: Wi-Fi 0 MB | 4G 50,0 MB"));
        assertTrue(r, r.contains("Data gửi: Wi-Fi 0 MB | 4G 2,0 MB"));
        // 20 MB trong 28 phút = 42,9 MB/giờ
        assertTrue(r, r.contains("- Nền tắt màn, 4G, 28 phút: nhận 42,9 MB/giờ"));
        // 190 mAh trong 28 phút = 407,1 mAh/giờ
        assertTrue(r, r.contains("pin \u2212407,1 mAh/giờ"));
        // 3 phút chưa đủ 5 phút nên không có dòng riêng cho "Đang hiện"
        assertFalse(r, r.contains("- Đang hiện"));
    }

    @Test
    public void splitsWifiAndMobile() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_WIFI, 80, -1, UsageMeter.ST_SHOWN, true));
        m.sample(s(10, 20, 1, UsageMeter.NET_MOBILE, 79, -1, UsageMeter.ST_SHOWN, true));
        m.sample(s(20, 120, 3, UsageMeter.NET_MOBILE, 77, -1, UsageMeter.ST_SHOWN, true));
        String r = m.stop(UTC, null);
        assertTrue(r, r.contains("Data nhận: Wi-Fi 20,0 MB | 4G 100 MB"));
        assertTrue(r, r.contains("- Đang hiện, Wi-Fi, 10 phút: nhận 120 MB/giờ"));
        assertTrue(r, r.contains("- Đang hiện, 4G, 10 phút: nhận 600 MB/giờ"));
        // không có số mAh thì dùng % mỗi giờ, ghi rõ là thô
        assertTrue(r, r.contains("%/giờ (thô)"));
        assertFalse(r, r.contains("mAh"));
    }

    @Test
    public void chargingIntervalsAreNotCountedForBattery() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_WIFI, 50, 2_000_000, UsageMeter.ST_BG_OFF, false));
        UsageMeter.Sample b = s(10, 0, 0, UsageMeter.NET_WIFI, 53, 2_150_000, UsageMeter.ST_BG_OFF, false);
        b.charging = true;
        m.sample(b);
        m.sample(s(20, 0, 0, UsageMeter.NET_WIFI, 52, 2_100_000, UsageMeter.ST_BG_OFF, false));
        String r = m.stop(UTC, null);
        assertTrue(r, r.contains("có sạc giữa chừng"));
        // đoạn 10→20 có mẫu trước đang sạc nên bỏ qua; pin tụt 0
        assertTrue(r, r.contains("(\u22120%"));
    }

    @Test
    public void counterResetIsTreatedAsZero() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 500, 5, UsageMeter.NET_MOBILE, 60, -1, UsageMeter.ST_SHOWN, true));
        m.sample(s(5, 10, 6, UsageMeter.NET_MOBILE, 60, -1, UsageMeter.ST_SHOWN, true));
        m.sample(s(10, 40, 7, UsageMeter.NET_MOBILE, 60, -1, UsageMeter.ST_SHOWN, true));
        String r = m.stop(UTC, null);
        assertTrue(r, r.contains("4G 30,0 MB"));
    }

    @Test
    public void unknownPercentIsReported() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_WIFI, -1, -1, UsageMeter.ST_SHOWN, false));
        m.sample(s(2, 1, 0, UsageMeter.NET_WIFI, -1, -1, UsageMeter.ST_SHOWN, false));
        String r = m.stop(UTC, "app đóng");
        assertTrue(r, r.contains("không đọc được pin"));
        assertTrue(r, r.contains("- app đóng"));
        assertTrue(r, r.contains("Chưa đủ 5 phút"));
    }

    @Test
    public void liveReportSaysRunningAndStopEndsIt() {
        UsageMeter m = new UsageMeter();
        assertFalse(m.isRunning());
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_WIFI, 70, -1, UsageMeter.ST_SHOWN, false));
        assertTrue(m.isRunning());
        m.sample(s(4, 0, 0, UsageMeter.NET_WIFI, 70, -1, UsageMeter.ST_SHOWN, false));
        assertTrue(m.report(UTC).startsWith("ĐANG ĐO từ 12:30 (4 phút)"));
        m.stop(UTC, null);
        assertFalse(m.isRunning());
        // sau khi dừng, mẫu mới bị bỏ qua
        m.sample(s(50, 999, 0, UsageMeter.NET_WIFI, 10, -1, UsageMeter.ST_SHOWN, false));
        assertTrue(m.report(UTC).contains("(4 phút)"));
    }

    @Test
    public void milestoneEveryTenMinutes() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_WIFI, 70, -1, UsageMeter.ST_SHOWN, false));
        assertFalse(m.milestoneDue(9 * MIN));
        assertTrue(m.milestoneDue(10 * MIN));
        m.milestoneDone(10 * MIN);
        assertFalse(m.milestoneDue(19 * MIN));
        assertTrue(m.milestoneDue(20 * MIN));
    }

    @Test
    public void compactLineIsOneLine() {
        UsageMeter m = new UsageMeter();
        m.start(WALL, s(0, 0, 0, UsageMeter.NET_MOBILE, 70, -1, UsageMeter.ST_BG_OFF, true));
        m.sample(s(10, 8, 0, UsageMeter.NET_MOBILE, 69, -1, UsageMeter.ST_BG_OFF, true));
        String line = m.compactLine();
        assertFalse(line, line.contains("\n"));
        assertTrue(line, line.startsWith("Mốc 10 phút: 70%→69%"));
        assertTrue(line, line.contains("4G 8,0 MB"));
        assertTrue(line, line.contains("nền tắt màn 10 phút"));
    }

    @Test
    public void formatting() {
        assertEquals("45 giây", UsageMeter.dur(45_000));
        assertEquals("28 phút", UsageMeter.dur(28 * MIN));
        assertEquals("1 giờ 05 phút", UsageMeter.dur(65 * MIN));
        assertEquals("0 MB", UsageMeter.mb(0));
        assertEquals("<0,1 MB", UsageMeter.mb(10_000));
        assertEquals("21,4 MB", UsageMeter.mb((long) (21.4 * MB)));
        assertEquals("1151 MB", UsageMeter.mb((long) (1150.93 * MB)));
    }
}
