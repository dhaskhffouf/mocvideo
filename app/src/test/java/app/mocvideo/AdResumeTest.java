package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AdResumeTest {

    @Test
    public void timingConstants() {
        assertEquals(8000L, AdResume.WINDOW_MS);
        assertEquals(1200L, AdResume.RETRY_MS);
        assertEquals(4, AdResume.MAX_TRIES);
    }

    @Test
    public void neverSawAnAdNeverResumes() {
        AdResume a = new AdResume();
        assertFalse(a.shouldResume(1000, true, false));
        assertFalse(a.shouldResume(99_000, true, false));
    }

    @Test
    public void resumesWhenVideoStaysPausedAfterAd() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertTrue(a.shouldResume(1500, true, false));
    }

    @Test
    public void doesNotResumeIfVideoAlreadyPlaying() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertFalse(a.shouldResume(1500, false, false));
        // đã xong việc chờ: dừng lại sau đó thì không tự phát nữa
        assertFalse(a.shouldResume(3000, true, false));
    }

    @Test
    public void respectsUserPause() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertFalse(a.shouldResume(1500, true, true));
        assertFalse(a.shouldResume(3000, true, false)); // hết chờ, không đòi lại
    }

    @Test
    public void userPauseWinsEvenOnFirstCheck() {
        AdResume a = new AdResume();
        a.adSeen(0);
        assertFalse(a.shouldResume(0, true, true));
    }

    @Test
    public void retriesAreSpacedOut() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertTrue(a.shouldResume(1500, true, false));
        assertFalse(a.shouldResume(1600, true, false));
        assertFalse(a.shouldResume(2699, true, false));
        assertTrue(a.shouldResume(2700, true, false));
    }

    @Test
    public void stopsAfterMaxTries() {
        AdResume a = new AdResume();
        a.adSeen(0);
        long t = 100;
        for (int i = 0; i < AdResume.MAX_TRIES; i++) {
            assertTrue("lần " + i, a.shouldResume(t, true, false));
            t += AdResume.RETRY_MS;
        }
        assertFalse(a.shouldResume(t, true, false));
        assertFalse(a.shouldResume(t + 5000, true, false));
    }

    @Test
    public void stopsWhenWindowExpires() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertFalse(a.shouldResume(1000 + AdResume.WINDOW_MS + 1, true, false));
        // và không sống lại
        assertFalse(a.shouldResume(1000 + AdResume.WINDOW_MS + 2000, true, false));
    }

    @Test
    public void windowEdgeIsInclusive() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertTrue(a.shouldResume(1000 + AdResume.WINDOW_MS, true, false));
    }

    @Test
    public void newAdRestartsTheWaitAndTheTryCounter() {
        AdResume a = new AdResume();
        a.adSeen(0);
        for (int i = 0; i < AdResume.MAX_TRIES; i++) {
            assertTrue(a.shouldResume(100 + i * AdResume.RETRY_MS, true, false));
        }
        a.adSeen(20_000); // quảng cáo tiếp theo trong cùng đợt
        assertTrue(a.shouldResume(20_500, true, false));
    }

    @Test
    public void adSeenAgainResetsRetrySpacing() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        assertTrue(a.shouldResume(1500, true, false));
        a.adSeen(1600);
        assertTrue(a.shouldResume(1700, true, false)); // không bị chặn bởi lần thử trước
    }

    @Test
    public void resetCancelsWaiting() {
        AdResume a = new AdResume();
        a.adSeen(1000);
        a.reset();
        assertFalse(a.shouldResume(1500, true, false));
    }

    @Test
    public void resetAlsoClearsTriesForNextAd() {
        AdResume a = new AdResume();
        a.adSeen(0);
        for (int i = 0; i < AdResume.MAX_TRIES; i++) a.shouldResume(100 + i * AdResume.RETRY_MS, true, false);
        a.reset();
        a.adSeen(50_000);
        assertTrue(a.shouldResume(50_100, true, false));
    }

    @Test
    public void clockGoingBackwardsDoesNotExpireTheWindow() {
        AdResume a = new AdResume();
        a.adSeen(10_000);
        assertTrue(a.shouldResume(5_000, true, false));
    }
}
