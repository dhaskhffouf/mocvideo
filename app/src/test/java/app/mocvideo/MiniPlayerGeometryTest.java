package app.mocvideo;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MiniPlayerGeometryTest {
    private static final float DP = 3f;

    @Test
    public void landscapeVideoIs200Wide() {
        assertArrayEquals(new int[]{200, 113}, MiniPlayerGeometry.sizeDp(1920, 1080));
        assertArrayEquals(new int[]{200, 150}, MiniPlayerGeometry.sizeDp(640, 480));
    }

    @Test
    public void unknownSizeIsSixteenByNine() {
        assertArrayEquals(new int[]{200, 113}, MiniPlayerGeometry.sizeDp(0, 0));
        assertArrayEquals(new int[]{200, 113}, MiniPlayerGeometry.sizeDp(-1, 720));
    }

    @Test
    public void portraitVideoIs200Tall() {
        assertArrayEquals(new int[]{113, 200}, MiniPlayerGeometry.sizeDp(1080, 1920));
    }

    @Test
    public void veryNarrowAndVeryFlatAreClamped() {
        assertEquals(MiniPlayerGeometry.MIN_SIDE_DP, MiniPlayerGeometry.sizeDp(100, 1000)[0]);
        assertEquals(200, MiniPlayerGeometry.sizeDp(100, 1000)[1]);
        assertEquals(MiniPlayerGeometry.MIN_HEIGHT_DP, MiniPlayerGeometry.sizeDp(1000, 100)[1]);
        assertEquals(200, MiniPlayerGeometry.sizeDp(1000, 100)[0]);
    }

    @Test
    public void squareVideoIsSquare() {
        assertArrayEquals(new int[]{200, 200}, MiniPlayerGeometry.sizeDp(500, 500));
    }

    @Test
    public void middleZoneIsThirtyToSeventyPercent() {
        assertFalse(MiniPlayerGeometry.isMiddleZone(299, 1000));
        assertTrue(MiniPlayerGeometry.isMiddleZone(300, 1000));
        assertTrue(MiniPlayerGeometry.isMiddleZone(700, 1000));
        assertFalse(MiniPlayerGeometry.isMiddleZone(701, 1000));
    }

    @Test
    public void swipeDownInPortraitMinimizes() {
        assertEquals(MiniPlayerGeometry.MINIMIZE,
                MiniPlayerGeometry.swipeAction(false, false, 500, 1000, -100, DP));
    }

    @Test
    public void swipeUpInPortraitGoesFullscreen() {
        assertEquals(MiniPlayerGeometry.FULLSCREEN,
                MiniPlayerGeometry.swipeAction(false, false, 500, 1000, 100, DP));
    }

    @Test
    public void swipeDownInFullscreenOnlyLeavesFullscreen() {
        assertEquals(MiniPlayerGeometry.EXIT_FULLSCREEN,
                MiniPlayerGeometry.swipeAction(true, false, 500, 1000, -100, DP));
        assertEquals(MiniPlayerGeometry.NONE,
                MiniPlayerGeometry.swipeAction(true, false, 500, 1000, 100, DP));
    }

    @Test
    public void shortSwipeDoesNothing() {
        assertEquals(MiniPlayerGeometry.NONE, MiniPlayerGeometry.swipeAction(false, false, 500, 1000, -89, DP));
        assertEquals(MiniPlayerGeometry.MINIMIZE, MiniPlayerGeometry.swipeAction(false, false, 500, 1000, -91, DP));
    }

    @Test
    public void portraitSwipeWorksAnywhere() {
        assertEquals(MiniPlayerGeometry.MINIMIZE, MiniPlayerGeometry.swipeAction(false, false, 100, 1000, -300, DP));
        assertEquals(MiniPlayerGeometry.MINIMIZE, MiniPlayerGeometry.swipeAction(false, false, 900, 1000, -300, DP));
        assertEquals(MiniPlayerGeometry.FULLSCREEN, MiniPlayerGeometry.swipeAction(false, false, 100, 1000, 300, DP));
        assertEquals(MiniPlayerGeometry.FULLSCREEN, MiniPlayerGeometry.swipeAction(false, false, 900, 1000, 300, DP));
    }

    @Test
    public void fullscreenSidesAreBrightnessAndVolumeNotActions() {
        assertEquals(MiniPlayerGeometry.NONE, MiniPlayerGeometry.swipeAction(true, false, 100, 1000, -300, DP));
        assertEquals(MiniPlayerGeometry.NONE, MiniPlayerGeometry.swipeAction(true, false, 900, 1000, -300, DP));
        assertEquals(MiniPlayerGeometry.NONE, MiniPlayerGeometry.swipeAction(true, false, 100, 1000, 300, DP));
        assertEquals(MiniPlayerGeometry.EXIT_FULLSCREEN, MiniPlayerGeometry.swipeAction(true, false, 500, 1000, -300, DP));
    }

    @Test
    public void nothingWhileAlreadyMini() {
        assertEquals(MiniPlayerGeometry.NONE, MiniPlayerGeometry.swipeAction(false, true, 500, 1000, -300, DP));
    }

    @Test
    public void dragProgressIsClamped() {
        assertEquals(0f, MiniPlayerGeometry.dragProgress(-50, 600), 0.0001f);
        assertEquals(0f, MiniPlayerGeometry.dragProgress(0, 600), 0.0001f);
        assertEquals(0.5f, MiniPlayerGeometry.dragProgress(300, 600), 0.0001f);
        assertEquals(1f, MiniPlayerGeometry.dragProgress(900, 600), 0.0001f);
        assertEquals(0f, MiniPlayerGeometry.dragProgress(100, 0), 0.0001f);
    }

    @Test
    public void releaseFarEnoughCommits() {
        float range = 600 * DP;
        assertTrue(MiniPlayerGeometry.shouldCommit(range * 0.34f, range, 0, DP));
        assertTrue(MiniPlayerGeometry.shouldCommit(range, range, 0, DP));
        assertFalse(MiniPlayerGeometry.shouldCommit(range * 0.3f, range, 0, DP));
    }

    @Test
    public void quickFlickCommitsEvenWhenShort() {
        float range = 600 * DP;
        float fast = MiniPlayerGeometry.FLICK_DP_PER_S * DP;
        assertTrue(MiniPlayerGeometry.shouldCommit(MiniPlayerGeometry.SWIPE_DP * DP, range, fast, DP));
        assertFalse(MiniPlayerGeometry.shouldCommit(MiniPlayerGeometry.SWIPE_DP * DP - 1, range, fast, DP));
        assertFalse(MiniPlayerGeometry.shouldCommit(MiniPlayerGeometry.SWIPE_DP * DP, range, fast - 1, DP));
        assertTrue(MiniPlayerGeometry.shouldCommit(range, range, 0, DP));
    }

    @Test
    public void stageTransformEndsOnMiniRect() {
        float[] start = MiniPlayerGeometry.stageTransform(0f, 0, 100, 1000, 560, 780, 1500, 200, 113);
        assertArrayEquals(new float[]{1f, 1f, 0f, 0f}, start, 0.0001f);
        float[] end = MiniPlayerGeometry.stageTransform(1f, 0, 100, 1000, 560, 780, 1500, 200, 113);
        assertEquals(0.2f, end[0], 0.0001f);
        assertEquals(113f / 560f, end[1], 0.0001f);
        assertEquals(780f, end[2], 0.0001f);
        assertEquals(1400f, end[3], 0.0001f);
        float[] mid = MiniPlayerGeometry.stageTransform(0.5f, 0, 100, 1000, 560, 780, 1500, 200, 113);
        assertEquals(0.6f, mid[0], 0.0001f);
        assertEquals(390f, mid[2], 0.0001f);
    }

    @Test
    public void stageTransformClampsProgressAndBadSize() {
        float[] over = MiniPlayerGeometry.stageTransform(3f, 0, 0, 1000, 500, 800, 1000, 200, 100);
        assertEquals(0.2f, over[0], 0.0001f);
        assertArrayEquals(new float[]{1f, 1f, 0f, 0f}, MiniPlayerGeometry.stageTransform(1f, 0, 0, 0, 500, 800, 1000, 200, 100), 0.0001f);
    }

    @Test
    public void dragRangeMatchesDistanceToMiniTop() {
        assertEquals(1400f, MiniPlayerGeometry.dragRange(100, 1500, DP), 0.0001f);
        assertEquals(MiniPlayerGeometry.MIN_RANGE_DP * DP, MiniPlayerGeometry.dragRange(100, 200, DP), 0.0001f);
    }

    @Test
    public void stageTopFollowsFingerOneToOne() {
        float stageTop = 120f;
        float miniTop = 1500f;
        float range = MiniPlayerGeometry.dragRange(stageTop, miniTop, DP);
        float down = 350f;
        float p = MiniPlayerGeometry.dragProgress(down, range);
        float[] t = MiniPlayerGeometry.stageTransform(p, 0, stageTop, 1000, 560, 780, miniTop, 200, 113);
        assertEquals(down, t[3], 0.01f);
    }
}
