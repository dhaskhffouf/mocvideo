package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AutoNextSwitchTest {
    @Test
    public void mixEndsAreExact() {
        assertEquals(AutoNextSwitch.OFF_TRACK, AutoNextSwitch.mix(AutoNextSwitch.OFF_TRACK, AutoNextSwitch.ON_TRACK, 0f));
        assertEquals(AutoNextSwitch.ON_TRACK, AutoNextSwitch.mix(AutoNextSwitch.OFF_TRACK, AutoNextSwitch.ON_TRACK, 1f));
        assertEquals(AutoNextSwitch.OFF_ARROW, AutoNextSwitch.mix(AutoNextSwitch.OFF_ARROW, AutoNextSwitch.ON_ARROW, -0.5f));
        assertEquals(AutoNextSwitch.ON_ARROW, AutoNextSwitch.mix(AutoNextSwitch.OFF_ARROW, AutoNextSwitch.ON_ARROW, 2f));
    }

    @Test
    public void mixMiddleIsPerChannelAverage() {
        // đen đục -> trắng đục: ở giữa là xám 0x80 (làm tròn lên), alpha giữ nguyên
        assertEquals(0xFF808080, AutoNextSwitch.mix(0xFF000000, 0xFFFFFFFF, 0.5f));
        // từng kênh độc lập, kể cả kênh alpha: 0 -> 255 ở 1/4 là 64 (0x40); kênh đỏ và lục giữ nguyên 0
        assertEquals(0x40000040, AutoNextSwitch.mix(0x00000000, 0xFF0000FF, 0.25f));
    }

    @Test
    public void mixKeepsChannelsInRange() {
        int[] colors = {0x00000000, 0xFFFFFFFF, 0x99000000, 0xF22F6FE0, 0xFF7A8090};
        for (int a : colors) {
            for (int b : colors) {
                for (float t = 0f; t <= 1.0001f; t += 0.1f) {
                    int c = AutoNextSwitch.mix(a, b, t);
                    for (int shift = 24; shift >= 0; shift -= 8) {
                        int lo = Math.min((a >>> shift) & 0xFF, (b >>> shift) & 0xFF);
                        int hi = Math.max((a >>> shift) & 0xFF, (b >>> shift) & 0xFF);
                        int v = (c >>> shift) & 0xFF;
                        assertEquals("kênh " + shift + " nằm giữa hai đầu", true, v >= lo && v <= hi);
                    }
                }
            }
        }
    }
}
