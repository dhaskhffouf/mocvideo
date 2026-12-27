package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FullscreenOrientationTest {
    @Test
    public void landscapeVideoRotatesLandscape() {
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(1920, 1080));
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(1280, 720));
    }

    @Test
    public void portraitVideoStaysPortrait() {
        assertEquals(FullscreenOrientation.PORTRAIT, FullscreenOrientation.forVideo(1080, 1920));
        assertEquals(FullscreenOrientation.PORTRAIT, FullscreenOrientation.forVideo(720, 1280));
        assertEquals(FullscreenOrientation.PORTRAIT, FullscreenOrientation.forVideo(576, 1024));
    }

    @Test
    public void squareAndNearSquareStayLandscape() {
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(1080, 1080));
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(1000, 1040)); // cao hơn 4%
    }

    @Test
    public void clearlyTallerThanSquareIsPortrait() {
        assertEquals(FullscreenOrientation.PORTRAIT, FullscreenOrientation.forVideo(1080, 1350)); // 4:5
    }

    @Test
    public void unknownSizeFallsBackToLandscape() {
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(0, 0));
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(0, 1080));
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(1080, 0));
        assertEquals(FullscreenOrientation.LANDSCAPE, FullscreenOrientation.forVideo(-1, -1));
    }
}
