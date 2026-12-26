package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BlueLightTest {
    @Test
    public void clampKeepsLevelInRange() {
        assertEquals(0, BlueLight.clamp(-5));
        assertEquals(40, BlueLight.clamp(40));
        assertEquals(100, BlueLight.clamp(250));
    }

    @Test
    public void inactiveWhenOffOrZero() {
        assertFalse(BlueLight.isActive(false, 60));
        assertFalse(BlueLight.isActive(true, 0));
        assertFalse(BlueLight.isActive(true, -3));
        assertTrue(BlueLight.isActive(true, 1));
    }

    @Test
    public void zeroLevelIsFullyTransparent() {
        assertEquals(0, BlueLight.overlayColor(0) >>> 24);
    }

    @Test
    public void maxLevelUsesMaxAlpha() {
        int alpha = BlueLight.overlayColor(100) >>> 24;
        assertEquals(Math.round(BlueLight.MAX_ALPHA * 255f), alpha);
        assertEquals(BlueLight.COLOR_RGB, BlueLight.overlayColor(100) & 0xFFFFFF);
    }

    @Test
    public void alphaGrowsWithLevel() {
        int a20 = BlueLight.overlayColor(20) >>> 24;
        int a50 = BlueLight.overlayColor(50) >>> 24;
        int a80 = BlueLight.overlayColor(80) >>> 24;
        assertTrue(a20 < a50);
        assertTrue(a50 < a80);
    }

    @Test
    public void colorOutOfRangeIsClamped() {
        assertEquals(BlueLight.overlayColor(100), BlueLight.overlayColor(999));
        assertEquals(BlueLight.overlayColor(0), BlueLight.overlayColor(-10));
    }

    @Test
    public void labelsByStrength() {
        assertEquals("Tắt", BlueLight.label(0));
        assertEquals("Nhẹ", BlueLight.label(25));
        assertEquals("Vừa", BlueLight.label(BlueLight.DEFAULT_LEVEL));
        assertEquals("Mạnh", BlueLight.label(90));
    }
}
