package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SkyStarsTest {
    @Test
    public void countFollowsAreaAndIsClamped() {
        assertEquals(SkyStars.MIN_COUNT, SkyStars.countFor(0, 0));
        assertEquals(SkyStars.MIN_COUNT, SkyStars.countFor(-5, 1800));
        assertEquals(SkyStars.MIN_COUNT, SkyStars.countFor(1080, -1));
        assertEquals(SkyStars.MIN_COUNT, SkyStars.countFor(100, 100));
        // màn điện thoại phổ biến: 1080 x 1800 = 1.944.000 / 5100 = 381
        assertEquals(381, SkyStars.countFor(1080, 1800));
        // đúng biên dưới và trên
        assertEquals(SkyStars.MIN_COUNT,
                SkyStars.countFor(SkyStars.MIN_COUNT * SkyStars.PIXELS_PER_STAR, 1));
        assertEquals(SkyStars.MIN_COUNT + 1,
                SkyStars.countFor((SkyStars.MIN_COUNT + 1) * SkyStars.PIXELS_PER_STAR, 1));
        assertEquals(SkyStars.MAX_COUNT,
                SkyStars.countFor(SkyStars.MAX_COUNT * SkyStars.PIXELS_PER_STAR, 1));
        assertEquals(SkyStars.MAX_COUNT, SkyStars.countFor(5000, 5000));
        // diện tích rất lớn không bị tràn số
        assertEquals(SkyStars.MAX_COUNT, SkyStars.countFor(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    public void generatesRequestedCountWithinRanges() {
        SkyStars.Star[] stars = SkyStars.generate(500, 5);
        assertEquals(500, stars.length);
        for (SkyStars.Star s : stars) {
            assertTrue(s.x >= 0f && s.x < 1f);
            assertTrue(s.y >= 0f && s.y < 1f);
            assertTrue(s.radius >= 1 && s.radius <= 3);
            assertTrue(s.brightness >= SkyStars.MIN_BRIGHTNESS && s.brightness <= SkyStars.MAX_BRIGHTNESS);
        }
    }

    @Test
    public void zeroOrNegativeCountGivesEmpty() {
        assertEquals(0, SkyStars.generate(0, 1).length);
        assertEquals(0, SkyStars.generate(-3, 1).length);
    }

    @Test
    public void sameSeedSameSkyAndPrefixIsStable() {
        SkyStars.Star[] a = SkyStars.generate(300, 7);
        SkyStars.Star[] b = SkyStars.generate(300, 7);
        for (int i = 0; i < a.length; i++) assertSame(a[i], b[i]);
        // lấy ít hơn thì ra đúng những ngôi sao đầu tiên của danh sách dài
        SkyStars.Star[] shorter = SkyStars.generate(100, 7);
        for (int i = 0; i < shorter.length; i++) assertSame(a[i], shorter[i]);
    }

    @Test
    public void differentSeedsGiveDifferentSkies() {
        SkyStars.Star[] a = SkyStars.generate(50, 1);
        SkyStars.Star[] b = SkyStars.generate(50, 2);
        int same = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i].x == b[i].x && a[i].y == b[i].y) same++;
        }
        assertTrue(same < 5);
    }

    @Test
    public void sizesFollowTheMix() {
        SkyStars.Star[] stars = SkyStars.generate(6000, 11);
        int[] n = new int[4];
        for (SkyStars.Star s : stars) n[s.radius]++;
        // một nửa nhỏ, một phần ba vừa, một phần sáu lớn (cho phép lệch vài phần trăm)
        assertEquals(0.5, n[1] / 6000.0, 0.04);
        assertEquals(1.0 / 3, n[2] / 6000.0, 0.04);
        assertEquals(1.0 / 6, n[3] / 6000.0, 0.04);
    }

    @Test
    public void starsSpreadOverTheWholeFrame() {
        SkyStars.Star[] stars = SkyStars.generate(600, 5);
        boolean topHalf = false, bottomHalf = false, left = false, right = false;
        for (SkyStars.Star s : stars) {
            if (s.y < 0.25f) topHalf = true;
            if (s.y > 0.75f) bottomHalf = true;
            if (s.x < 0.25f) left = true;
            if (s.x > 0.75f) right = true;
        }
        assertTrue(topHalf && bottomHalf && left && right);
    }

    @Test
    public void colorIsOpaqueAndBluish() {
        assertEquals(0xFF6E6E82, SkyStars.colorOf(110));      // 110, 110, 130
        assertEquals(0xFFFFFFFF, SkyStars.colorOf(255));      // xanh dương kẹp ở 255
        assertEquals(0xFFEBEBFF, SkyStars.colorOf(235));      // 235 + 20 = 255 đúng biên
        assertEquals(0xFFEAEAFE, SkyStars.colorOf(234));      // 234 + 20 = 254, chưa kẹp
        assertEquals(0xFF000014, SkyStars.colorOf(0));
        assertEquals(0xFF000014, SkyStars.colorOf(-9));       // ngoài khoảng thì kẹp
        assertEquals(0xFFFFFFFF, SkyStars.colorOf(999));
    }

    @Test
    public void radiusScalesWithWidthButNeverVanishes() {
        SkyStars.Star big = new SkyStars.Star(0.5f, 0.5f, 3, 200);
        SkyStars.Star small = new SkyStars.Star(0.5f, 0.5f, 1, 200);
        assertEquals(3f, SkyStars.radiusPx(big, 1280), 1e-4f);
        assertEquals(2.53125f, SkyStars.radiusPx(big, 1080), 1e-4f);
        assertEquals(6f, SkyStars.radiusPx(big, 2560), 1e-4f);
        // sao nhỏ trên màn hẹp: kẹp ở bán kính nhỏ nhất
        assertEquals(SkyStars.MIN_RADIUS_PX, SkyStars.radiusPx(small, 480), 1e-6f);
        // đúng ngưỡng: 1 * 1152 / 1280 = 0,9
        assertEquals(0.9f, SkyStars.radiusPx(small, 1152), 1e-4f);
        assertEquals(0.9f, SkyStars.radiusPx(small, 0), 1e-6f);
    }

    private static void assertSame(SkyStars.Star a, SkyStars.Star b) {
        assertEquals(a.x, b.x, 0f);
        assertEquals(a.y, b.y, 0f);
        assertEquals(a.radius, b.radius);
        assertEquals(a.brightness, b.brightness);
    }
}
