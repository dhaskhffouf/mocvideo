package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class TabSwipeTest {
    private static final float D = 3f; // mật độ điểm ảnh giả định

    @Test
    public void swipeLeftGoesToNextAndRightToPrevious() {
        assertEquals(1, TabSwipe.direction(-400f, 20f, -2000f, D));
        assertEquals(-1, TabSwipe.direction(400f, -20f, 2000f, D));
    }

    @Test
    public void shortOrSlowSwipeIsIgnored() {
        assertEquals(0, TabSwipe.direction(-100f, 0f, -2000f, D)); // chưa đủ 72dp = 216px
        assertEquals(0, TabSwipe.direction(-400f, 0f, -300f, D)); // chậm hơn 400dp/s = 1200px/s
    }

    @Test
    public void mostlyVerticalIsIgnored() {
        assertEquals(0, TabSwipe.direction(-300f, 250f, -2000f, D));
        assertEquals(0, TabSwipe.direction(-300f, 160f, -2000f, D)); // chưa gấp đôi
        assertEquals(1, TabSwipe.direction(-300f, 120f, -2000f, D));
    }

    @Test
    public void reversedFlingIsIgnored() {
        assertEquals(0, TabSwipe.direction(-400f, 0f, 2000f, D));
    }

    @Test
    public void targetDoesNotWrapAround() {
        assertEquals("yt", TabSwipe.target("fb", 1));
        assertEquals("fb", TabSwipe.target("yt", -1));
        assertNull(TabSwipe.target("fb", -1));
        assertNull(TabSwipe.target("yt", 1));
        assertNull(TabSwipe.target("fb", 0));
        assertNull(TabSwipe.target("web", 1));
        assertNull(TabSwipe.target(null, 1));
    }
}
