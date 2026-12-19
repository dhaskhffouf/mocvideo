package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.TimeZone;

public class AdTimelineTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long WALL = 1700000000000L; // 22:13:20 UTC

    @Test
    public void noAdMeansNoLines() {
        AdTimeline t = new AdTimeline();
        assertNull(t.playing(1000, UTC));
        assertNull(t.stalled(100000, "dừng", UTC));
        assertNull(t.abandon(1000, UTC));
        t.adGone(500);
        t.resumeTried(600);
        assertFalse(t.active());
        assertNull(t.playing(1000, UTC));
    }

    @Test
    public void adThenPlayingWithoutResumeReportsTimes() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adSeen(1500, WALL + 500, false);
        assertTrue(t.active());
        t.adGone(4100);
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:20, quảng cáo hiện 3,1 s"
                        + " | app không phải bấm phát lại"
                        + " | video chạy lại sau 1,2 s kể từ lúc hết quảng cáo | TỔNG video đứng 4,3 s",
                t.playing(5300, UTC));
        assertFalse(t.active());
        assertNull(t.playing(6000, UTC));
    }

    @Test
    public void resumeTriesAreCountedWithFirstDelay() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adGone(4100);
        t.resumeTried(4600);
        t.resumeTried(5800);
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:20, quảng cáo hiện 3,1 s"
                        + " | app bấm phát lại 2 lần (lần đầu sau 0,5 s kể từ lúc hết quảng cáo)"
                        + " | video chạy lại sau 2,9 s kể từ lúc hết quảng cáo | TỔNG video đứng 6,0 s",
                t.playing(7000, UTC));
    }

    @Test
    public void adAtOpenIsLabelledAndClockFollowsTimeZone() {
        AdTimeline t = new AdTimeline();
        t.adSeen(0, WALL, true);
        t.adGone(2000);
        String line = t.playing(2500, TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        assertTrue(line, line.startsWith("Quảng cáo đầu video: thấy lúc 05:13:20, quảng cáo hiện 2,0 s"));
    }

    @Test
    public void backToBackAdsAreOneEpisode() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adGone(3000);
        t.adSeen(3500, WALL + 2500, false);
        t.adGone(6000);
        String line = t.playing(6500, UTC);
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:20, 2 quảng cáo liền nhau, quảng cáo hiện 5,0 s"
                + " | app không phải bấm phát lại"
                + " | video chạy lại sau 0,5 s kể từ lúc hết quảng cáo | TỔNG video đứng 5,5 s", line);
    }

    @Test
    public void secondGoneBeforeNewAdDoesNotMoveTheEnd() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adGone(2000);
        t.adGone(2500); // thăm dò tiếp theo vẫn không có quảng cáo
        String line = t.playing(3000, UTC);
        assertTrue(line, line.contains("quảng cáo hiện 1,0 s"));
        assertTrue(line, line.contains("video chạy lại sau 1,0 s"));
    }

    @Test
    public void stallReportedOnceThenRecoveryNoted() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adGone(4000);
        t.resumeTried(4500);
        assertNull(t.stalled(4000 + AdTimeline.STALL_MS - 1, "đang tải", UTC));
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:20, quảng cáo hiện 3,0 s"
                        + " | CHƯA chạy lại sau 15,0 s (đang tải, readyState 1)"
                        + " | app bấm phát lại 1 lần (lần đầu sau 0,5 s kể từ lúc hết quảng cáo)",
                t.stalled(4000 + AdTimeline.STALL_MS, "đang tải, readyState 1", UTC));
        assertNull(t.stalled(30000, "đang tải", UTC));
        String late = t.playing(40000, UTC);
        assertTrue(late, late.contains("video chạy lại sau 36,0 s kể từ lúc hết quảng cáo (rồi cũng chạy lại)"));
        assertTrue(late, late.endsWith("TỔNG video đứng 39,0 s"));
    }

    @Test
    public void stalledDoesNothingWhileAdStillShowing() {
        AdTimeline t = new AdTimeline();
        t.adSeen(0, WALL, false);
        assertNull(t.stalled(60000, "dừng", UTC));
    }

    @Test
    public void abandonWhileAdOrWaitingProducesLineAndStops() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:20, quảng cáo hiện 2,0 s | chưa hết thì đã đóng hoặc đổi video",
                t.abandon(3000, UTC));
        assertFalse(t.active());
        assertNull(t.abandon(4000, UTC));

        t.adSeen(10000, WALL + 9000, false);
        t.adGone(12000);
        t.resumeTried(12400);
        assertEquals("Quảng cáo giữa video: thấy lúc 22:13:29, quảng cáo hiện 2,0 s"
                        + " | hết quảng cáo 3,0 s trước, video chưa chạy lại thì đã đóng hoặc đổi video"
                        + " | app bấm phát lại 1 lần (lần đầu sau 0,4 s kể từ lúc hết quảng cáo)",
                t.abandon(15000, UTC));
        assertFalse(t.active());
    }

    @Test
    public void resetIsSilentAndNewEpisodeStartsFresh() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false);
        t.adGone(2000);
        t.resumeTried(2100);
        t.reset();
        assertFalse(t.active());
        assertNull(t.playing(3000, UTC));
        t.adSeen(5000, WALL + 4000, false);
        t.adGone(6000);
        String line = t.playing(6200, UTC);
        assertTrue(line, line.startsWith("Quảng cáo giữa video: thấy lúc 22:13:24, quảng cáo hiện 1,0 s | app không phải bấm phát lại"));
    }

    @Test
    public void adLengthsAreListedInOrderAndRepeatsAreMerged() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false, 15000);
        t.adSeen(1500, WALL + 500, false, 15000);   // cùng quảng cáo, thăm dò lần sau
        t.adSeen(2000, WALL + 1000, false, 15100);  // lệch dưới nửa giây: vẫn là cùng quảng cáo
        t.adGone(16000);
        t.adSeen(16500, WALL + 15500, false, 5000); // quảng cáo thứ hai
        t.adGone(21500);
        String line = t.playing(22000, UTC);
        assertTrue(line, line.contains("2 quảng cáo liền nhau, quảng cáo hiện 20,5 s (video quảng cáo dài 15,0 s + 5,0 s)"));
    }

    @Test
    public void unknownAdLengthIsOmittedAndNewEpisodeStartsList() {
        AdTimeline t = new AdTimeline();
        t.adSeen(1000, WALL, false, 0);
        t.adGone(2000);
        assertFalse(t.playing(2500, UTC).contains("video quảng cáo dài"));
        t.adSeen(5000, WALL + 4000, false, 20000);
        t.adGone(7000);
        String line = t.playing(7500, UTC);
        assertTrue(line, line.contains("(video quảng cáo dài 20,0 s)"));
        assertFalse(line, line.contains("+"));
    }
}
