package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BrightnessGestureTest {
    private static final float EPS = 0.0001f;

    @Test
    public void swipeUpBrightensFromManualLevel() {
        assertEquals(0.7f, BrightnessGesture.resolve(0.5f, 0.3f, 0.2f, false), EPS);
    }

    @Test
    public void swipeDownDarkensButStaysManualAboveMinimum() {
        assertEquals(0.3f, BrightnessGesture.resolve(0.5f, 0.3f, -0.2f, false), EPS);
    }

    @Test
    public void clampsAtOneOnTop() {
        assertEquals(1f, BrightnessGesture.resolve(0.9f, 0.3f, 0.5f, false), EPS);
    }

    @Test
    public void swipeFromHighLevelStopsAtMinimumNeverAuto() {
        // vuốt từ 20% xuống rất xa (cả vuốt nhanh nhảy một phát): chỉ dừng ở mức thấp nhất, không sang Tự động
        float v = BrightnessGesture.resolve(0.2f, 0.3f, -0.60f, false);
        assertEquals(BrightnessGesture.MIN, v, EPS);
        assertFalse(BrightnessGesture.isAuto(v));
    }

    @Test
    public void swipeFrom100DownToOneEverywhereIsManual() {
        for (int pct = 100; pct >= 1; pct--) {
            float percent = (pct - 100) / 100f;
            float v = BrightnessGesture.resolve(1f, 0.3f, percent, false);
            assertFalse("pct " + pct, BrightnessGesture.isAuto(v));
            assertEquals(pct / 100f, v, EPS);
        }
        // và dù kéo hết quãng, không sang Tự động
        assertFalse(BrightnessGesture.isAuto(BrightnessGesture.resolve(1f, 0.3f, -1.5f, false)));
    }

    @Test
    public void swipeStartingAtMinimumGoesAutoAfterMargin() {
        float start = BrightnessGesture.MIN;
        assertEquals(BrightnessGesture.MIN, BrightnessGesture.resolve(start, 0.3f, -0.05f, false), EPS);
        assertFalse(BrightnessGesture.isAuto(BrightnessGesture.resolve(start, 0.3f, -0.07f, false)));
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(start, 0.3f, -0.10f, false)));
    }

    @Test
    public void swipeStartingJustAboveMinimumStillNotAuto() {
        assertFalse(BrightnessGesture.isAuto(BrightnessGesture.resolve(0.05f, 0.3f, -0.50f, false)));
    }

    @Test
    public void swipeUpFromMinimumNeverAuto() {
        assertEquals(0.31f, BrightnessGesture.resolve(BrightnessGesture.MIN, 0.3f, 0.30f, false), EPS);
    }

    @Test
    public void autoStaysAutoWhenBarelyMovingEitherWay() {
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, 0f, false)));
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, BrightnessGesture.LEAVE_AUTO - 0.001f, false)));
        assertTrue(BrightnessGesture.isAuto(BrightnessGesture.resolve(-1f, 0.6f, -(BrightnessGesture.LEAVE_AUTO - 0.001f), false)));
    }

    @Test
    public void autoLeavesFromSystemLevelWhenSwipingUp() {
        float v = BrightnessGesture.resolve(-1f, 0.6f, 0.1f, false);
        assertEquals(0.7f, v, EPS);
        assertFalse(BrightnessGesture.isAuto(v));
    }

    @Test
    public void autoSwipeDownGoesDarkerFromSystemLevel() {
        // đang Tự động ở mức máy 60%, vuốt xuống 30%: chỉnh tay xuống 30%, không đứng yên ở Tự động
        float v = BrightnessGesture.resolve(-1f, 0.6f, -0.3f, false);
        assertEquals(0.3f, v, EPS);
        assertFalse(BrightnessGesture.isAuto(v));
    }

    @Test
    public void autoSwipeDownFarStopsAtMinimumNotAuto() {
        float v = BrightnessGesture.resolve(-1f, 0.28f, -1.5f, false);
        assertEquals(BrightnessGesture.MIN, v, EPS);
    }

    @Test
    public void afterLeavingAutoNeverReturnsEvenAtStartPoint() {
        // lỗi cũ: bắt đầu từ Tự động (máy 28%), vuốt lên rồi vuốt xuống lại đúng mốc 28% thì bị trả về Tự động
        float up = BrightnessGesture.resolve(-1f, 0.28f, 0.5f, false);
        assertEquals(0.78f, up, EPS);
        float back = BrightnessGesture.resolve(-1f, 0.28f, 0f, true);
        assertFalse(BrightnessGesture.isAuto(back));
        assertEquals(0.28f, back, EPS);
        float below = BrightnessGesture.resolve(-1f, 0.28f, -0.1f, true);
        assertEquals(0.18f, below, EPS);
    }

    @Test
    public void leavingAutoNeverStartsBelowMinimum() {
        assertEquals(0.01f + 0.05f, BrightnessGesture.resolve(-1f, 0f, 0.05f, false), EPS);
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
