package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IdleStopTest {

    private static final long SEC = 1000L;
    private static final long MIN = 60_000L;

    /** Giả lập vòng kiểm tra: mỗi 5 giây gọi tick một lần, như app thật. */
    private static final class Sim {
        final IdleStop idle;
        long now = 1_000_000L;
        long elapsedAtEvent;

        Sim(int minutes) {
            idle = new IdleStop(minutes);
            idle.tick(now, false); // lần gọi đầu tiên lúc mở app
        }

        /** Chạy tối đa {@code seconds} giây; dừng ngay khi có sự kiện và trả sự kiện đó. */
        int run(long seconds, boolean playing) {
            long left = seconds;
            while (left > 0) {
                long step = Math.min(5, left);
                now += step * SEC;
                left -= step;
                int ev = idle.tick(now, playing);
                if (ev != IdleStop.NONE) {
                    elapsedAtEvent = seconds - left;
                    return ev;
                }
            }
            return IdleStop.NONE;
        }
    }

    /** Phát liền tới khi có sự kiện (tối đa 6 giờ). */
    private static int playUntilEvent(Sim s) {
        return s.run(6 * 3600, true);
    }

    @Test
    public void warnsAfterNinetyMinutesOfContinuousPlay() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        // tick đầu tiên của đoạn phát chưa được cộng vì trước đó video chưa phát
        assertEquals(90 * 60 + 5, s.elapsedAtEvent);
        assertTrue(s.idle.warning());
    }

    @Test
    public void nothingBeforeTheLimit() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.NONE, s.run(89 * 60, true));
        assertFalse(s.idle.warning());
    }

    @Test
    public void warningThenStopAfterOneMinute() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(60, s.idle.secondsLeft());
        assertEquals(IdleStop.NONE, s.run(55, true));
        assertEquals(5, s.idle.secondsLeft());
        assertEquals(IdleStop.STOP, s.run(10, true));
        assertEquals(5, s.elapsedAtEvent); // dừng đúng lúc đủ 60 giây kể từ khi báo
        assertFalse(s.idle.warning());
    }

    @Test
    public void afterStopCountingStartsFromZero() {
        Sim s = new Sim(30);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(IdleStop.STOP, playUntilEvent(s));
        assertEquals(0, s.idle.playedMs());
        assertEquals(IdleStop.NONE, s.run(20 * 60, true));
    }

    @Test
    public void onlyPlayingTimeCounts() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.NONE, s.run(40 * 60, true));
        assertEquals(IdleStop.NONE, s.run(5 * 3600, false)); // dừng 5 giờ không cộng gì
        assertEquals(IdleStop.NONE, s.run(40 * 60, true));
        assertEquals(IdleStop.WARN, s.run(15 * 60, true));
    }

    @Test
    public void shortInterruptionsDoNotResetTheCount() {
        Sim s = new Sim(90);
        long playedSec = 0;
        for (int i = 0; i < 8; i++) { // tám tập, giữa các tập dừng 10 giây
            assertEquals(IdleStop.NONE, s.run(10 * 60, true));
            playedSec += 10 * 60;
            assertEquals(IdleStop.NONE, s.run(10, false));
        }
        assertTrue(playedSec < 90 * 60);
        assertEquals(IdleStop.WARN, s.run(15 * 60, true)); // cộng dồn: đủ 90 phút ở tập thứ 9
    }

    @Test
    public void touchResetsTheCount() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.NONE, s.run(80 * 60, true));
        assertFalse(s.idle.touch());
        assertEquals(0, s.idle.playedMs());
        assertEquals(IdleStop.NONE, s.run(80 * 60, true));
        assertEquals(IdleStop.WARN, s.run(15 * 60, true));
    }

    @Test
    public void touchDuringWarningCancelsIt() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(IdleStop.NONE, s.run(20, true));
        assertTrue(s.idle.touch());
        assertFalse(s.idle.warning());
        assertEquals(0, s.idle.secondsLeft());
        assertEquals(IdleStop.NONE, s.run(10 * 60, true)); // không còn dừng
        assertEquals(1f, s.idle.volumeFactor(), 0f);
    }

    @Test
    public void touchReportsWhetherItCancelledAWarning() {
        Sim s = new Sim(30);
        assertFalse(s.idle.touch());
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertTrue(s.idle.touch());
        assertFalse(s.idle.touch());
    }

    @Test
    public void shortPauseDuringWarningOnlyPausesTheCountdown() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(IdleStop.NONE, s.run(30, true));
        assertEquals(IdleStop.NONE, s.run(10, false)); // dừng 10 giây (đệm, cuộc gọi ngắn)
        assertTrue(s.idle.warning());
        assertEquals(IdleStop.NONE, s.run(25, true)); // đã đếm 30 + 20 giây: tick đầu sau khi phát lại không tính
        assertEquals(10, s.idle.secondsLeft());
        assertEquals(IdleStop.STOP, s.run(20, true));
        assertEquals(10, s.elapsedAtEvent);
    }

    @Test
    public void longPauseDuringWarningCancelsAndWarnsAgainOnResume() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(IdleStop.CANCEL, s.run(60, false));
        assertEquals(15, s.elapsedAtEvent); // dừng đủ 15 giây thì thôi báo
        assertFalse(s.idle.warning());
        assertTrue(s.idle.playedMs() >= 90 * MIN); // giờ đã cộng dồn vẫn giữ
        assertEquals(IdleStop.WARN, s.run(30, true)); // phát lại là báo lại ngay
        assertEquals(60, s.idle.secondsLeft());
    }

    @Test
    public void disabledNeverWarns() {
        Sim s = new Sim(0);
        assertFalse(s.idle.enabled());
        assertEquals(IdleStop.NONE, s.run(10 * 3600, true));
        assertEquals(0, s.idle.playedMs());
    }

    @Test
    public void negativeMinutesMeansDisabled() {
        assertFalse(new IdleStop(-5).enabled());
        assertTrue(new IdleStop(1).enabled());
    }

    @Test
    public void changingMinutesStartsOver() {
        Sim s = new Sim(90);
        assertEquals(IdleStop.NONE, s.run(60 * 60, true));
        s.idle.setMinutes(30);
        assertEquals(0, s.idle.playedMs());
        assertEquals(IdleStop.NONE, s.run(25 * 60, true));
        assertEquals(IdleStop.WARN, s.run(10 * 60, true));
    }

    @Test
    public void turningOffDuringWarningClearsIt() {
        Sim s = new Sim(30);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        s.idle.setMinutes(0);
        assertFalse(s.idle.warning());
        assertEquals(IdleStop.NONE, s.run(10 * 60, true));
    }

    @Test
    public void minutesAreClampedToTheLimits() {
        IdleStop huge = new IdleStop(5000);
        huge.tick(1_000_000L, true);
        // 600 phút = 36 000 giây; chạy 599 phút thì chưa báo
        long now = 1_000_000L;
        int ev = IdleStop.NONE;
        for (long t = 0; t < 599 * 60 && ev == IdleStop.NONE; t += 5) {
            now += 5 * SEC;
            ev = huge.tick(now, true);
        }
        assertEquals(IdleStop.NONE, ev);
        assertEquals(1, IdleStop.clampMinutes(0));
        assertEquals(600, IdleStop.clampMinutes(5000));
        assertEquals(90, IdleStop.clampMinutes(90));
    }

    @Test
    public void bigGapBetweenTicksCountsAtMostOneStep() {
        IdleStop idle = new IdleStop(90);
        long now = 1_000_000L;
        idle.tick(now, true);
        now += 10 * MIN; // app bị treo 10 phút giữa hai lần kiểm tra
        idle.tick(now, true);
        assertEquals(30 * SEC, idle.playedMs());
        assertEquals(30 * SEC, IdleStop.MAX_STEP_MS);
    }

    @Test
    public void clockGoingBackwardsCountsNothing() {
        IdleStop idle = new IdleStop(90);
        long now = 1_000_000L;
        idle.tick(now, true);
        idle.tick(now + 5 * SEC, true);
        idle.tick(now - 100 * SEC, true);
        assertEquals(5 * SEC, idle.playedMs());
    }

    @Test
    public void firstTickAfterStartingToPlayCountsNothing() {
        IdleStop idle = new IdleStop(90);
        long now = 1_000_000L;
        idle.tick(now, false);
        idle.tick(now + 5 * SEC, true);
        assertEquals(0, idle.playedMs());
        idle.tick(now + 10 * SEC, true);
        assertEquals(5 * SEC, idle.playedMs());
    }

    @Test
    public void volumeStaysFullThenFadesToZeroInTheLastHalfMinute() {
        Sim s = new Sim(30);
        assertEquals(1f, s.idle.volumeFactor(), 0f);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(1f, s.idle.volumeFactor(), 0f);
        assertEquals(IdleStop.NONE, s.run(30, true)); // còn 30 giây: bắt đầu nhỏ dần
        assertEquals(1f, s.idle.volumeFactor(), 0.01f);
        assertEquals(IdleStop.NONE, s.run(15, true)); // còn 15 giây
        assertEquals(0.5f, s.idle.volumeFactor(), 0.01f);
        assertEquals(IdleStop.NONE, s.run(10, true)); // còn 5 giây
        assertEquals(5f / 30f, s.idle.volumeFactor(), 0.01f);
    }

    @Test
    public void volumeNeverIncreasesDuringTheFade() {
        Sim s = new Sim(30);
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        float previous = 1f;
        for (int i = 0; i < 11; i++) {
            s.run(5, true);
            float now = s.idle.volumeFactor();
            assertTrue(now <= previous + 1e-6f);
            assertTrue(now >= 0f && now <= 1f);
            previous = now;
        }
    }

    @Test
    public void secondsLeftRoundsUp() {
        Sim s = new Sim(30);
        assertEquals(0, s.idle.secondsLeft());
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(60, s.idle.secondsLeft());
        s.run(5, true);
        assertEquals(55, s.idle.secondsLeft());
        s.run(50, true);
        assertEquals(5, s.idle.secondsLeft());
    }

    @Test
    public void secondsLeftRoundsUpBetweenWholeSeconds() {
        IdleStop idle = new IdleStop(1);
        long now = 1_000_000L;
        idle.tick(now, true);
        idle.tick(now += 30 * SEC, true);
        assertEquals(IdleStop.WARN, idle.tick(now += 30 * SEC, true));
        assertEquals(60, idle.secondsLeft());
        idle.tick(now += 500, true); // còn 59,5 giây
        assertEquals(60, idle.secondsLeft());
        idle.tick(now += 500, true); // còn 59 giây
        assertEquals(59, idle.secondsLeft());
        idle.tick(now += 1, true); // còn 58,999 giây
        assertEquals(59, idle.secondsLeft());
        idle.tick(now += 600, true); // còn 58,399 giây: làm tròn lên chứ không phải làm tròn gần nhất
        assertEquals(59, idle.secondsLeft());
    }

    @Test
    public void tickDelayIsShortOnlyWhileWarning() {
        Sim s = new Sim(30);
        assertEquals(5000, s.idle.delayMs());
        assertEquals(IdleStop.WARN, playUntilEvent(s));
        assertEquals(1000, s.idle.delayMs());
        s.run(35, true);
        assertEquals(500, s.idle.delayMs());
    }

    @Test
    public void parseMinutesAcceptsOnlyWholeNumbersInRange() {
        assertEquals(90, IdleStop.parseMinutes("90"));
        assertEquals(45, IdleStop.parseMinutes("  45 "));
        assertEquals(1, IdleStop.parseMinutes("1"));
        assertEquals(600, IdleStop.parseMinutes("600"));
        assertEquals(-1, IdleStop.parseMinutes("0"));
        assertEquals(-1, IdleStop.parseMinutes("601"));
        assertEquals(-1, IdleStop.parseMinutes("-5"));
        assertEquals(-1, IdleStop.parseMinutes("1.5"));
        assertEquals(-1, IdleStop.parseMinutes("abc"));
        assertEquals(-1, IdleStop.parseMinutes("9 0"));
        assertEquals(-1, IdleStop.parseMinutes(""));
        assertEquals(-1, IdleStop.parseMinutes("   "));
        assertEquals(-1, IdleStop.parseMinutes(null));
        assertEquals(-1, IdleStop.parseMinutes("99999999999"));
        assertEquals(-1, IdleStop.parseMinutes("00600"));
    }

    @Test
    public void quickChoicesAreValidAndIncludeTheDefault() {
        boolean hasDefault = false;
        for (int m : IdleStop.CHOICES) {
            assertTrue(m >= IdleStop.MIN_MINUTES && m <= IdleStop.MAX_MINUTES);
            if (m == IdleStop.DEFAULT_MINUTES) hasDefault = true;
        }
        assertTrue(hasDefault);
        for (int i = 1; i < IdleStop.CHOICES.length; i++) {
            assertTrue(IdleStop.CHOICES[i] > IdleStop.CHOICES[i - 1]);
        }
    }

    @Test
    public void fadeIsShorterThanTheWarning() {
        assertTrue(IdleStop.FADE_MS < IdleStop.GRACE_MS);
        assertTrue(IdleStop.PAUSE_TOLERANCE_MS < IdleStop.GRACE_MS);
        assertTrue(IdleStop.MAX_STEP_MS > 5 * SEC);
    }
}
