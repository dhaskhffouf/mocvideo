package app.mocvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TapGestureTest {
    private static final int W = 1000;

    private TapGesture gesture() {
        return new TapGesture(300, 750, 0.4f);
    }

    @Test
    public void sidesAreFortyPercentEach() {
        TapGesture g = gesture();
        assertEquals(-1, g.sideOf(0, W));
        assertEquals(-1, g.sideOf(399, W));
        assertEquals(0, g.sideOf(400, W));
        assertEquals(0, g.sideOf(600, W));
        assertEquals(1, g.sideOf(601, W));
        assertEquals(1, g.sideOf(999, W));
        assertEquals(0, g.sideOf(100, 0));
    }

    @Test
    public void centerTapActsAtOnce() {
        assertEquals(TapGesture.CENTER, gesture().tap(500, W, 0));
    }

    @Test
    public void singleTapOnSideWaits() {
        assertEquals(TapGesture.WAIT, gesture().tap(900, W, 0));
    }

    @Test
    public void doubleTapSeeksOnItsSide() {
        TapGesture g = gesture();
        assertEquals(TapGesture.WAIT, g.tap(900, W, 0));
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(880, W, 200));
        assertEquals(1, g.chainCount());

        TapGesture h = gesture();
        h.tap(100, W, 0);
        assertEquals(TapGesture.SEEK_BACK, h.tap(120, W, 250));
    }

    @Test
    public void slowSecondTapIsJustAnotherSingleTap() {
        TapGesture g = gesture();
        assertEquals(TapGesture.WAIT, g.tap(900, W, 0));
        assertEquals(TapGesture.WAIT, g.tap(900, W, 700));
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(900, W, 900)); // nhưng đủ nhanh sau lần chạm 700 thì là bấm đúp
    }

    @Test
    public void tapsOnOppositeSidesAreNotADoubleTap() {
        TapGesture g = gesture();
        assertEquals(TapGesture.WAIT, g.tap(100, W, 0));
        assertEquals(TapGesture.WAIT, g.tap(900, W, 100));
    }

    @Test
    public void centerTapBreaksTheDoubleTap() {
        TapGesture g = gesture();
        g.tap(900, W, 0);
        assertEquals(TapGesture.CENTER, g.tap(500, W, 100));
        assertEquals(TapGesture.WAIT, g.tap(900, W, 200));
    }

    @Test
    public void tapsRightAfterASeekKeepSeekingAndCount() {
        TapGesture g = gesture();
        g.tap(900, W, 0);
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(900, W, 100));
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(900, W, 600));   // 500ms sau lần tua trước, chưa hết 750ms
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(900, W, 1300));  // 700ms sau lần trước
        assertEquals(3, g.chainCount());
    }

    @Test
    public void chainExpiresThenNeedsADoubleTapAgain() {
        TapGesture g = gesture();
        g.tap(900, W, 0);
        g.tap(900, W, 100); // tua
        assertEquals(TapGesture.WAIT, g.tap(900, W, 1000)); // quá 750ms sau lần tua: chạm đầu của lần mới
        assertEquals(TapGesture.SEEK_FORWARD, g.tap(900, W, 1100));
        assertEquals(1, g.chainCount());
    }

    @Test
    public void switchingSideDuringChainStartsOver() {
        TapGesture g = gesture();
        g.tap(900, W, 0);
        g.tap(900, W, 100);
        assertEquals(TapGesture.WAIT, g.tap(100, W, 200));
        assertEquals(TapGesture.SEEK_BACK, g.tap(100, W, 300));
        assertEquals(1, g.chainCount());
    }

    @Test
    public void endChainAndResetClearState() {
        TapGesture g = gesture();
        g.tap(900, W, 0);
        g.tap(900, W, 100);
        g.endChain();
        assertEquals(0, g.chainCount());
        assertEquals(TapGesture.WAIT, g.tap(900, W, 200));
        g.reset();
        assertEquals(TapGesture.WAIT, g.tap(900, W, 250));
    }
}
