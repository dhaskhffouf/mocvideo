package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ThumbLoaderTest {

    @Test
    public void smallImagesAreNotShrunk() {
        assertEquals(1, ThumbLoader.sampleSizeFor(320, ThumbLoader.TARGET_WIDTH));
        assertEquals(1, ThumbLoader.sampleSizeFor(480, ThumbLoader.TARGET_WIDTH));
        assertEquals(1, ThumbLoader.sampleSizeFor(799, 400));
    }

    @Test
    public void bigImagesKeepAtLeastTheTargetWidth() {
        assertEquals(2, ThumbLoader.sampleSizeFor(800, 400));
        assertEquals(2, ThumbLoader.sampleSizeFor(1280, 400));   // 1280/2 = 640 >= 400, 1280/4 = 320 < 400
        assertEquals(4, ThumbLoader.sampleSizeFor(1600, 400));
        assertEquals(8, ThumbLoader.sampleSizeFor(4000, 400));
    }

    @Test
    public void neverReturnsLessThanOne() {
        assertEquals(1, ThumbLoader.sampleSizeFor(0, 400));
        assertEquals(1, ThumbLoader.sampleSizeFor(1, 400));
    }
}
