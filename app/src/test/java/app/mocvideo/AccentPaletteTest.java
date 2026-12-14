package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AccentPaletteTest {
    @Test
    public void defaultIsPurple() {
        assertEquals("Tím", AccentPalette.NAMES[AccentPalette.DEFAULT]);
        assertEquals(AccentPalette.COLORS[0], AccentPalette.color(AccentPalette.DEFAULT));
    }

    @Test
    public void namesAndColorsMatch() {
        assertEquals(AccentPalette.COLORS.length, AccentPalette.NAMES.length);
        assertEquals(5, AccentPalette.COLORS.length);
    }

    @Test
    public void outOfRangeFallsBackToDefault() {
        assertEquals(AccentPalette.DEFAULT, AccentPalette.clamp(-1));
        assertEquals(AccentPalette.DEFAULT, AccentPalette.clamp(5));
        assertEquals(AccentPalette.DEFAULT, AccentPalette.clamp(999));
        assertEquals(3, AccentPalette.clamp(3));
    }

    @Test
    public void allColorsAreOpaqueAndDistinct() {
        for (int i = 0; i < AccentPalette.COLORS.length; i++) {
            assertEquals(0xff000000, AccentPalette.COLORS[i] & 0xff000000);
            for (int j = i + 1; j < AccentPalette.COLORS.length; j++) {
                assertNotEquals(AccentPalette.COLORS[i], AccentPalette.COLORS[j]);
            }
        }
    }

    @Test
    public void colorsAreBrightEnoughOnDarkGlass() {
        for (int c : AccentPalette.COLORS) {
            double l = 0.2126 * ((c >> 16) & 255) + 0.7152 * ((c >> 8) & 255) + 0.0722 * (c & 255);
            assertTrue("màu quá tối: " + Integer.toHexString(c), l > 90);
        }
    }
}
