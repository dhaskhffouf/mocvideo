package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OpenTimerTest {
    @Test
    public void secondsFormatRoundsHalfUpWithCommaDecimal() {
        assertEquals("0,0 s", OpenTimer.seconds(0));
        assertEquals("0,0 s", OpenTimer.seconds(49));
        assertEquals("0,1 s", OpenTimer.seconds(50));
        assertEquals("6,2 s", OpenTimer.seconds(6249));
        assertEquals("6,3 s", OpenTimer.seconds(6250));
        assertEquals("10,0 s", OpenTimer.seconds(9950));
        assertEquals("0,0 s", OpenTimer.seconds(-500));
        assertEquals("125,4 s", OpenTimer.seconds(125400));
    }

    @Test
    public void inactiveTimerDoesNothing() {
        OpenTimer t = new OpenTimer();
        assertFalse(t.active());
        assertFalse(t.mark(OpenTimer.PAGE_START, 1000));
        t.adSeen(1000);
        assertNull(t.finish(2000));
        assertNull(t.abandon(2000));
        assertNull(t.timeoutReport(99999, 1000));
    }

    @Test
    public void finishReportsMarksInFixedOrderAndNoAd() {
        OpenTimer t = new OpenTimer();
        t.begin(10000, true, "khởi động sẵn: đã xong 12,0 s trước");
        assertTrue(t.active());
        // ghi lộn thứ tự thì báo vẫn theo thứ tự cố định
        assertTrue(t.mark(OpenTimer.READY, 14000));
        assertTrue(t.mark(OpenTimer.PAGE_START, 10400));
        assertTrue(t.mark(OpenTimer.VIDEO_TAG, 13600));
        assertTrue(t.mark(OpenTimer.PAGE_DONE, 13100));
        assertEquals("Mở YouTube: phát sau 4,3 s (video YouTube đầu tiên từ lúc mở app)"
                        + " | mốc: trang bắt đầu tải 0,4 s, trang tải xong 3,1 s, thấy khung video 3,6 s, video sẵn sàng 4,0 s"
                        + " | quảng cáo: không thấy | khởi động sẵn: đã xong 12,0 s trước",
                t.finish(14300));
        assertFalse(t.active());
        assertNull(t.finish(15000));
    }

    @Test
    public void markOnlyRecordsTheFirstTime() {
        OpenTimer t = new OpenTimer();
        t.begin(0, false, "");
        assertTrue(t.mark(OpenTimer.PAGE_START, 400));
        assertFalse(t.mark(OpenTimer.PAGE_START, 900));
        assertEquals("Mở YouTube: phát sau 1,0 s (không phải video đầu tiên)"
                        + " | mốc: trang bắt đầu tải 0,4 s | quảng cáo: không thấy",
                t.finish(1000));
    }

    @Test
    public void adWindowIsReportedFromFirstToLastSighting() {
        OpenTimer t = new OpenTimer();
        t.begin(0, false, "");
        t.adSeen(3000);
        t.adSeen(4000);
        t.adSeen(6500);
        String s = t.finish(7000);
        assertTrue(s, s.contains("quảng cáo: có, thấy từ 3,0 s đến 6,5 s"));
        assertFalse(s.contains("chưa tới"));
    }

    @Test
    public void abandonListsMissingSteps() {
        OpenTimer t = new OpenTimer();
        t.begin(5000, true, "");
        t.mark(OpenTimer.PAGE_START, 5500);
        assertEquals("Mở YouTube bỏ dở sau 2,0 s mà chưa phát (video đầu tiên từ lúc mở app)"
                        + " | mốc: trang bắt đầu tải 0,5 s"
                        + " | chưa tới: trang tải xong, thấy khung video, video sẵn sàng"
                        + " | quảng cáo: không thấy",
                t.abandon(7000));
        assertFalse(t.active());
    }

    @Test
    public void noMarksAtAllSaysSo() {
        OpenTimer t = new OpenTimer();
        t.begin(0, true, "");
        String s = t.abandon(1000);
        assertTrue(s, s.contains("mốc: chưa có"));
        assertTrue(s, s.contains("chưa tới: trang bắt đầu tải, trang tải xong, thấy khung video, video sẵn sàng"));
    }

    @Test
    public void timeoutReportsOncePerOpenAndKeepsMeasuring() {
        OpenTimer t = new OpenTimer();
        t.begin(0, false, "");
        assertNull(t.timeoutReport(19999, 20000));
        String s = t.timeoutReport(20000, 20000);
        assertTrue(s, s.startsWith("Mở YouTube: quá 20,0 s vẫn chưa phát"));
        assertNull(t.timeoutReport(30000, 20000));
        assertTrue(t.active());
        assertTrue(t.finish(31000).startsWith("Mở YouTube: phát sau 31,0 s"));
        // lần mở mới thì báo lại được
        t.begin(40000, false, "");
        assertNull(t.timeoutReport(50000, 20000));
        assertTrue(t.timeoutReport(60000, 20000) != null);
    }

    @Test
    public void beginResetsEverything() {
        OpenTimer t = new OpenTimer();
        t.begin(0, true, "ghi chú cũ");
        t.mark(OpenTimer.PAGE_START, 100);
        t.adSeen(200);
        t.timeoutReport(30000, 1000);
        t.begin(100000, false, "");
        String s = t.finish(101000);
        assertEquals("Mở YouTube: phát sau 1,0 s (không phải video đầu tiên)"
                + " | mốc: chưa có | quảng cáo: không thấy", s);
    }

    @Test
    public void cancelStopsWithoutReport() {
        OpenTimer t = new OpenTimer();
        t.begin(0, true, "");
        t.cancel();
        assertFalse(t.active());
        assertNull(t.finish(1000));
        assertNull(t.abandon(1000));
        assertNull(t.timeoutReport(99999, 10));
    }

    @Test
    public void marksBeforeBeginTimeNeverGoNegative() {
        OpenTimer t = new OpenTimer();
        t.begin(5000, true, null);
        t.mark(OpenTimer.PAGE_START, 4000);
        assertEquals("Mở YouTube: phát sau 0,0 s (video YouTube đầu tiên từ lúc mở app)"
                + " | mốc: trang bắt đầu tải 0,0 s | quảng cáo: không thấy", t.finish(5000));
    }
}
