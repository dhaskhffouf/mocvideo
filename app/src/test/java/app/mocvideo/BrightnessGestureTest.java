package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BrightnessGestureTest {
    private static final float EPS = 0.0001f;

    @Test
    public void swipeUpBrightensFromManualLevel() {
        assertEquals(0.7f, BrightnessGesture.resolve(0.5f, 0.3f, 0.2f), EPS);
    }

    @Test
    public void swipeDownDarkensButStaysManualAboveMinimum() {
        assertEquals(0.3f, BrightnessGesture.resolve(0.5f, 0.3f, -0.2f), EPS);
    }

    @Test
    public void clampsAtOneOnTop() {
        assertEquals(1f, BrightnessGesture.resolve(0.9f, 0.3f, 0.5f), EPS);
    }

    @Test
    public void justPastMinimumStillManualAtMinimum() {
        // xuống tới mức thấp nhất rồi vuốt thêm một ít: vẫn là mức thấp nhất, chưa sang Tự động
        float v = BrightnessGesture.resolve(0.2f, 0.3f, -0.25f);
        assertEquals(BrightnessGesture.MIN, v, EPS);
        assertFalse(BrightnessGesture.isAuto(v));
    }

    @Test
    public void farPastMinimumSwitchesToAuto() {
        float v = BrightnessGesture.resolve(0.2f, 0.3f, -0.40f);
        assertTrue(BrightnessGesture.isAuto(v));
        assertEquals(BrightnessGesture.AUTO, v, EPS);
    }

    @Test
    public void autoMarginBoundary() {
        // vuốt xuống tới -0.05 (chưa qua MIN - AUTO_MARGIN = -0.07) vẫn là mức thấp nhất; tới -0.10 thì Tự động
        assertEquals(BrightnessGesture.MIN, BrightnessGesture.resolve(0.5f, 0.3f, -0.55f), EPS);
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(0.5f, 0.3f, -0.60f)));
    }

    @Test
    public void autoStaysAutoWhileSwipingDownOrBarelyMoving() {
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, -0.3f)));
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, 0f)));
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, BrightnessGesture.LEAVE_AUTO - 0.001f)));
    }

    @Test
    public void autoLeavesFromSystemLevelWhenSwipingUp() {
        float v = BrightnessGesture.resolve(-1f, 0.6f, 0.1f);
        assertEquals(0.7f, v, EPS);
        assertFalse(BrightnessGesture.isAuto(v));
    }

    @Test
    public void leavingAutoNeverStartsBelowMinimum() {
        assertEquals(0.01f + 0.05f, BrightnessGesture.resolve(-1f, 0f, 0.05f), EPS);
    }

    @Test
    public void hudTextShowsAutoOrPercent() {
        assertEquals("Độ sáng: Tự động", BrightnessGesture.hudText(BrightnessGesture.AUTO));
        assertEquals("Độ sáng: 70%", BrightnessGesture.hudText(0.7f));
        assertEquals("Độ sáng: 1%", BrightnessGesture.hudText(BrightnessGesture.MIN));
    }

    @Test
    public void systemLevelScalesByDeviceMaximum() {
        assertEquals(0.5f, BrightnessGesture.systemLevel(128, 0, 256), EPS);
        assertEquals(0.5f, BrightnessGesture.systemLevel(1024, 0, 2048), EPS);
        assertEquals(1f, BrightnessGesture.systemLevel(4095, 0, 4095), EPS);
    }

    @Test
    public void systemLevelFallsBackWhenUnknown() {
        assertEquals(0.5f, BrightnessGesture.systemLevel(-1, 0, 255), EPS);
        assertEquals(0.5f, BrightnessGesture.systemLevel(100, 0, 0), EPS);
    }

    @Test
    public void systemLevelClampsOutOfRange() {
        assertEquals(1f, BrightnessGesture.systemLevel(3000, 0, 255), EPS);
        assertEquals(BrightnessGesture.MIN, BrightnessGesture.systemLevel(0, 0, 255), EPS);
    }
}
