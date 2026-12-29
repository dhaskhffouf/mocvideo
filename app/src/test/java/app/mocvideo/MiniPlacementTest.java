package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MiniPlacementTest {

    @Test
    public void clampKeepsFrameInsideWithMargin() {
        assertEquals(12f, MiniPlacement.clampX(-50f, 200f, 1000f, 12f), 0.001f);
        assertEquals(788f, MiniPlacement.clampX(5000f, 200f, 1000f, 12f), 0.001f);
        assertEquals(300f, MiniPlacement.clampX(300f, 200f, 1000f, 12f), 0.001f);
        assertEquals(8f, MiniPlacement.clampY(-5f, 100f, 2000f, 8f, 12f), 0.001f);
        assertEquals(1888f, MiniPlacement.clampY(9999f, 100f, 2000f, 8f, 12f), 0.001f);
    }

    @Test
    public void frameWiderThanContainerIsCentered() {
        assertEquals(-20f, MiniPlacement.clampX(0f, 240f, 200f, 0f), 0.001f);
    }

    @Test
    public void snapsToNearerSide() {
        assertFalse(MiniPlacement.snapRight(100f, 200f, 1000f)); // tâm 200 < 500
        assertTrue(MiniPlacement.snapRight(500f, 200f, 1000f)); // tâm 600 > 500
        assertFalse(MiniPlacement.snapRight(400f, 200f, 1000f)); // tâm đúng giữa: về trái
        assertEquals(12f, MiniPlacement.snappedX(false, 200f, 1000f, 12f), 0.001f);
        assertEquals(788f, MiniPlacement.snappedX(true, 200f, 1000f, 12f), 0.001f);
    }

    @Test
    public void fractionRoundTrips() {
        float h = 150f, ph = 2000f, top = 8f, bottom = 12f;
        for (float y : new float[]{8f, 300f, 1000f, 1838f}) {
            float f = MiniPlacement.fractionOfY(y, h, ph, top, bottom);
            assertEquals(y, MiniPlacement.yFromFraction(f, h, ph, top, bottom), 0.01f);
        }
        assertEquals(0f, MiniPlacement.fractionOfY(-100f, h, ph, top, bottom), 0.001f);
        assertEquals(1f, MiniPlacement.fractionOfY(5000f, h, ph, top, bottom), 0.001f);
    }

    @Test
    public void fractionKeepsRelativeHeightWhenScreenRotates() {
        float f = MiniPlacement.fractionOfY(1000f, 150f, 2000f, 8f, 12f);
        float y = MiniPlacement.yFromFraction(f, 150f, 900f, 8f, 12f);
        assertTrue(y >= 8f && y <= 900f - 150f - 12f);
    }

    @Test
    public void dragNeedsRealMovement() {
        assertFalse(MiniPlacement.isDrag(3f, 3f, 10f));
        assertTrue(MiniPlacement.isDrag(10f, 8f, 10f));
        assertFalse(MiniPlacement.isDrag(0f, 0f, 0f));
    }
}
