package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SkyFrameTest {
    @Test
    public void startsEmptyAndTakesFirstValidSize() {
        SkyFrame f = new SkyFrame();
        assertEquals(0, f.width());
        assertEquals(0, f.height());
        assertTrue(f.update(1080, 2000));
        assertEquals(1080, f.width());
        assertEquals(2000, f.height());
    }

    @Test
    public void invalidSizesAreIgnored() {
        SkyFrame f = new SkyFrame();
        assertFalse(f.update(0, 0));
        assertFalse(f.update(1080, 0));
        assertFalse(f.update(0, 2000));
        assertFalse(f.update(-1, 2000));
        assertFalse(f.update(1080, -5));
        assertEquals(0, f.width());
        assertTrue(f.update(1080, 2000));
        assertFalse(f.update(0, 0));
        assertEquals(1080, f.width());
        assertEquals(2000, f.height());
    }

    @Test
    public void sameSizeIsNotAChange() {
        SkyFrame f = new SkyFrame();
        f.update(1080, 2000);
        assertFalse(f.update(1080, 2000));
    }

    @Test
    public void keyboardShrinkKeepsTheFrameAndHideKeepsItToo() {
        SkyFrame f = new SkyFrame();
        f.update(1080, 2000);
        assertFalse(f.update(1080, 1200));  // bàn phím hiện: cao 1200
        assertEquals(2000, f.height());
        assertFalse(f.update(1080, 1990));
        assertEquals(2000, f.height());
        assertFalse(f.update(1080, 2000));  // bàn phím ẩn
        assertEquals(2000, f.height());
    }

    @Test
    public void tallerAtSameWidthGrowsTheFrame() {
        SkyFrame f = new SkyFrame();
        f.update(1080, 1900);
        assertTrue(f.update(1080, 2000));   // ví dụ thanh hệ thống ẩn đi
        assertEquals(2000, f.height());
    }

    @Test
    public void widthChangeResetsToTheNewSize() {
        SkyFrame f = new SkyFrame();
        f.update(1080, 2000);
        assertTrue(f.update(2000, 1000));   // xoay ngang, thấp hơn nhưng bề rộng đổi nên lấy luôn
        assertEquals(2000, f.width());
        assertEquals(1000, f.height());
        assertTrue(f.update(1080, 600));    // xoay lại, lúc đó bàn phím đang hiện: lấy kích thước mới làm chuẩn
        assertEquals(1080, f.width());
        assertEquals(600, f.height());
        assertTrue(f.update(1080, 2000));   // bàn phím ẩn: cao lên
        assertEquals(2000, f.height());
    }
}
