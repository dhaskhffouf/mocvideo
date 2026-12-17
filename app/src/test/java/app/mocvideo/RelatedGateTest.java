package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RelatedGateTest {

    @Test
    public void scanOnlyAfterVideoReadyAndDelay() {
        RelatedGate gate = new RelatedGate();
        gate.arm(1);
        assertFalse("chưa có video chạy thì chưa được quét", gate.due(1));
        assertEquals(RelatedGate.DELAY_AFTER_READY_MS, gate.videoReady(1));
        assertTrue(gate.due(1));
    }

    @Test
    public void delayIsBetweenFiveAndTenSeconds() {
        assertTrue(RelatedGate.DELAY_AFTER_READY_MS >= 5000);
        assertTrue(RelatedGate.DELAY_AFTER_READY_MS <= 10000);
    }

    @Test
    public void scanRunsExactlyOnce() {
        RelatedGate gate = new RelatedGate();
        gate.arm(1);
        assertEquals(RelatedGate.DELAY_AFTER_READY_MS, gate.videoReady(1));
        assertEquals("video đệm lại rồi sẵn sàng lần nữa thì không hẹn giờ thêm", -1, gate.videoReady(1));
        assertTrue(gate.due(1));
        assertFalse("đã quét rồi thì không quét lại", gate.due(1));
        assertEquals(-1, gate.videoReady(1));
        assertFalse(gate.videoFailed(1));
    }

    @Test
    public void staleVideoIsIgnored() {
        RelatedGate gate = new RelatedGate();
        gate.arm(1);
        gate.arm(2); // đã mở video khác
        assertEquals("video cũ báo sẵn sàng muộn", -1, gate.videoReady(1));
        assertFalse(gate.videoFailed(1));
        assertEquals(RelatedGate.DELAY_AFTER_READY_MS, gate.videoReady(2));
        assertFalse("hẹn giờ của video cũ", gate.due(1));
        assertTrue(gate.due(2));
    }

    @Test
    public void newVideoDuringDelayCancelsOldTimer() {
        RelatedGate gate = new RelatedGate();
        gate.arm(1);
        gate.videoReady(1);
        gate.arm(2);
        assertFalse("hẹn giờ của video 1 chạy sau khi đã mở video 2", gate.due(1));
        assertFalse("video 2 chưa chạy thì chưa được quét", gate.due(2));
    }

    @Test
    public void failedVideoScansImmediatelyOnce() {
        RelatedGate gate = new RelatedGate();
        gate.arm(5);
        assertTrue(gate.videoFailed(5));
        assertFalse(gate.videoFailed(5));
        assertFalse(gate.due(5));
        assertEquals(-1, gate.videoReady(5));
    }

    @Test
    public void failureWhileWaitingForDelayScansNowAndTimerDoesNothing() {
        RelatedGate gate = new RelatedGate();
        gate.arm(3);
        gate.videoReady(3);
        assertTrue(gate.videoFailed(3));
        assertFalse("hẹn giờ chạy sau đó không quét lần hai", gate.due(3));
    }

    @Test
    public void cancelStopsEverything() {
        RelatedGate gate = new RelatedGate();
        gate.arm(1);
        gate.cancel();
        assertEquals(-1, gate.videoReady(1));
        assertFalse(gate.videoFailed(1));
        assertFalse(gate.due(1));
        assertFalse(gate.isWaiting(1));
    }

    @Test
    public void neverArmedDoesNothing() {
        RelatedGate gate = new RelatedGate();
        assertEquals(-1, gate.videoReady(0));
        assertFalse(gate.videoFailed(0));
        assertFalse(gate.due(0));
        assertFalse(gate.isWaiting(0));
    }

    @Test
    public void isWaitingOnlyForArmedVideoUntilScanStarts() {
        RelatedGate gate = new RelatedGate();
        gate.arm(4);
        assertTrue(gate.isWaiting(4));
        assertFalse(gate.isWaiting(3));
        gate.videoReady(4);
        assertTrue(gate.isWaiting(4));
        gate.due(4);
        assertFalse(gate.isWaiting(4));
    }
}
