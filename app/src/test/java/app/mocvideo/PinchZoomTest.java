package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PinchZoomTest {

    @Test
    public void smallMovementDoesNothing() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        assertEquals(PinchZoom.NONE, pinch.onScale(1.03f));
        assertEquals(PinchZoom.NONE, pinch.onScale(1.03f));
    }

    @Test
    public void spreadingFingersZoomsInOnceAcrossManySteps() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        int fired = 0;
        for (int i = 0; i < 20; i++) {
            if (pinch.onScale(1.04f) == PinchZoom.ZOOM_IN) fired++;
        }
        assertEquals(1, fired);
    }

    @Test
    public void pinchingFingersTogetherZoomsOut() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        int result = PinchZoom.NONE;
        for (int i = 0; i < 10 && result == PinchZoom.NONE; i++) result = pinch.onScale(0.96f);
        assertEquals(PinchZoom.ZOOM_OUT, result);
    }

    @Test
    public void afterFiringTheSameGestureStaysQuietEvenIfFingersReverse() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        assertEquals(PinchZoom.ZOOM_IN, pinch.onScale(1.3f));
        assertEquals(PinchZoom.NONE, pinch.onScale(0.5f));
        assertEquals(PinchZoom.NONE, pinch.onScale(0.5f));
    }

    @Test
    public void beginStartsAFreshGesture() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        assertEquals(PinchZoom.ZOOM_IN, pinch.onScale(1.3f));
        pinch.begin();
        assertEquals(PinchZoom.ZOOM_OUT, pinch.onScale(0.7f));
    }

    @Test
    public void jitterBackAndForthDoesNotAddUp() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        for (int i = 0; i < 50; i++) {
            assertEquals(PinchZoom.NONE, pinch.onScale(1.05f));
            assertEquals(PinchZoom.NONE, pinch.onScale(1f / 1.05f));
        }
    }

    @Test
    public void invalidFactorsAreIgnored() {
        PinchZoom pinch = new PinchZoom();
        pinch.begin();
        assertEquals(PinchZoom.NONE, pinch.onScale(0f));
        assertEquals(PinchZoom.NONE, pinch.onScale(-2f));
        assertEquals(PinchZoom.NONE, pinch.onScale(Float.NaN));
        assertEquals(PinchZoom.ZOOM_IN, pinch.onScale(1.2f));
    }

    @Test
    public void customThresholdsAreUsed() {
        PinchZoom pinch = new PinchZoom(2f, 0.5f);
        pinch.begin();
        assertEquals(PinchZoom.NONE, pinch.onScale(1.5f));
        assertEquals(PinchZoom.ZOOM_IN, pinch.onScale(1.4f));
    }
}
