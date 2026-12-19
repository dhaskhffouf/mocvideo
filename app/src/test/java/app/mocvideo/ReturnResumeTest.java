package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReturnResumeTest {

    @Test
    public void timingConstants() {
        assertEquals(8000L, ReturnResume.WINDOW_MS);
        assertEquals(1500L, ReturnResume.RETRY_MS);
        assertEquals(2, ReturnResume.MAX_TRIES);
    }

    @Test
    public void notArmedNeverResumes() {
        ReturnResume r = new ReturnResume();
        assertFalse(r.armed());
        assertFalse(r.shouldResume(1000, true, false, false));
    }

    @Test
    public void resumesWhenVideoStopsRightAfterReturning() {
        ReturnResume r = new ReturnResume();
        r.arm(10_000);
        assertFalse(r.shouldResume(10_200, false, false, false)); // đang chạy: chưa làm gì
        assertTrue(r.shouldResume(13_500, true, false, false));   // dừng sau 3,5 s như log 10:49
        assertEquals(1, r.tries());
    }

    @Test
    public void tracksHowLongTheVideoHasBeenStopped() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertEquals(0L, r.pausedForMs(500));
        assertTrue(r.shouldResume(2000, true, false, false));
        assertEquals(1500L, r.pausedForMs(3500));
    }

    @Test
    public void userPauseDisarms() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertFalse(r.shouldResume(1000, true, true, false));
        assertFalse(r.armed());
        assertFalse(r.shouldResume(1200, true, false, false)); // đã thôi canh chừng
    }

    @Test
    public void endOfVideoDisarms() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertFalse(r.shouldResume(1000, true, false, true));
        assertFalse(r.armed());
    }

    @Test
    public void tooLateAfterReturnDoesNothing() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertFalse(r.shouldResume(ReturnResume.WINDOW_MS + 1, true, false, false));
        assertFalse(r.armed());
    }

    @Test
    public void exactlyAtWindowEdgeStillCounts() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertTrue(r.shouldResume(ReturnResume.WINDOW_MS, true, false, false));
    }

    @Test
    public void retriesAreSpacedAndLimited() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertTrue(r.shouldResume(1000, true, false, false));
        assertFalse(r.shouldResume(1500, true, false, false));  // quá sớm
        assertTrue(r.shouldResume(2600, true, false, false));   // lần 2
        assertFalse(r.shouldResume(4200, true, false, false));  // hết lượt
        assertFalse(r.armed());
        assertEquals(2, r.tries());
    }

    @Test
    public void playingAgainResetsTheStoppedClock() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertTrue(r.shouldResume(1000, true, false, false));
        assertFalse(r.shouldResume(2000, false, false, false)); // chạy lại được
        assertEquals(0L, r.pausedForMs(2100));
        assertTrue(r.shouldResume(4000, true, false, false));   // dừng lần nữa: còn một lượt
    }

    @Test
    public void rearmStartsOver() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        assertTrue(r.shouldResume(1000, true, false, false));
        r.arm(20_000);
        assertEquals(0, r.tries());
        assertTrue(r.shouldResume(21_000, true, false, false));
    }

    @Test
    public void resetStopsWatching() {
        ReturnResume r = new ReturnResume();
        r.arm(0);
        r.reset();
        assertFalse(r.armed());
        assertFalse(r.shouldResume(500, true, false, false));
    }

    @Test
    public void sinceArmedCountsFromReturn() {
        ReturnResume r = new ReturnResume();
        assertEquals(0L, r.sinceArmedMs(5000));
        r.arm(10_000);
        assertEquals(3500L, r.sinceArmedMs(13_500));
        r.reset();
        assertEquals(0L, r.sinceArmedMs(14_000));
    }
}
