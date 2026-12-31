package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BackgroundPolicyTest {
    @Test
    public void onlyYoutubeWithSettingKeepsPlaying() {
        assertTrue(BackgroundPolicy.canKeepPlaying(true, true));
        assertFalse(BackgroundPolicy.canKeepPlaying(true, false));
        assertFalse(BackgroundPolicy.canKeepPlaying(false, true));
        assertFalse(BackgroundPolicy.canKeepPlaying(false, false));
    }

    @Test
    public void leavingPausesBufferingVideoToo() {
        assertTrue(BackgroundPolicy.mustPauseOnLeave(true, true));
        assertTrue(BackgroundPolicy.mustPauseOnLeave(false, true)); // đang đệm, đã định phát
        assertFalse(BackgroundPolicy.mustPauseOnLeave(false, false));
    }

    @Test
    public void readyInBackgroundDoesNotAutoPlayFacebook() {
        assertTrue(BackgroundPolicy.autoPlayOnReady(true, true, false));
        assertFalse(BackgroundPolicy.autoPlayOnReady(true, false, false));
        assertTrue(BackgroundPolicy.autoPlayOnReady(true, false, true));
        assertFalse(BackgroundPolicy.autoPlayOnReady(false, true, true));
    }

    @Test
    public void autoNextInBackgroundOnlyWhenVideoMayRunThere() {
        assertTrue(BackgroundPolicy.mayAutoNext(true, false));
        assertFalse(BackgroundPolicy.mayAutoNext(false, false));
        assertTrue(BackgroundPolicy.mayAutoNext(false, true));
    }
}
